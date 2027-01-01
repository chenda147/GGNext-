package com.littlecodesauce.ggnext.hs

import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import android.os.Debug
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.littlecodesauce.ggnext.lua.LuaScriptEngine
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.TimeUnit

/**
 * 卡密 / 云脚本入口与运行时防护。
 *
 * 启动顺序：
 * 1. 校验 APK 签名（必须为 hsahc 证书，保证与游戏共享 UID 的签名一致）；
 * 2. 反调试 / 反 Frida / 反 Xposed 检测；
 * 3. 准备设备 ID（优先沿用 /sdcard/.hsahc_dev，避免触发设备上限）；
 * 4. 还原内置混淆 loader 并交给 GGNext 原生 Lua 5.5.1 引擎执行。
 *
 * loader 自身完成：卡密 -> RSA-OAEP -> /api/v1/activate ->
 * HKDF/ChaCha20 -> /api/v1/script 拉取密文 -> HMAC/SHA-256 校验 -> load 执行。
 */
internal object HsGate {

    private const val CERT_SHA256 =
        "0dca759cee9a60d9bf4d6b4f29e178f426a9fcd542cda638567bc05f4b4d9b71"
    private const val DEVICE_ID_NAME = ".hsahc_dev"

    fun start(context: Context): Boolean {
        val key = HsSession.state.value.cardKey
        return startWithKey(context, key)
    }

    fun autoStart(context: Context): Boolean {
        val st = HsSession.state.value
        if (!st.loggedIn || st.cardKey.isBlank()) return false
        return startWithKey(context, st.cardKey)
    }

    fun startWithKey(context: Context, key: String): Boolean {
        if (LuaScriptEngine.isRunning()) {
            HsSession.setError("脚本引擎正忙，请稍后重试")
            return false
        }
        val cleanKey = key.trim()
        if (cleanKey.length < 24) {
            HsSession.setError("请输入完整卡密")
            return false
        }
        if (!verifySignature(context)) {
            deny(context, "签名校验失败")
            return false
        }
        if (isHooked()) {
            deny(context, "检测到调试环境")
            return false
        }

        val devId = ensureDeviceId(context)
        if (devId.isNullOrBlank()) {
            HsSession.setError("设备标识初始化失败")
            return false
        }

        val filesDir = context.filesDir.absolutePath
        val metaPath = File(context.filesDir, ".hsahc_meta.json").absolutePath
        val errorPath = File(context.filesDir, ".hsahc_error.json").absolutePath
        runCatching { File(errorPath).writeText("") }

        HsSession.setVerifying(true)
        val source = buildString {
            append("HS_CARD_KEY = ").append(luaLongString(cleanKey)).append('\n')
            append("HS_META_FILE = ").append(luaLongString(metaPath)).append('\n')
            append("HS_ERROR_FILE = ").append(luaLongString(errorPath)).append('\n')
            append("SHELL_FILES_DIR = ").append(luaLongString(filesDir)).append('\n')
            append(HsLoaderData.decode())
        }

        val ok = LuaScriptEngine.runScriptSource(source, "hs_loader.lua")
        if (!ok) {
            HsSession.setError("脚本引擎启动失败")
            HsSession.setVerifying(false)
        }
        return ok
    }

    /** 供网络请求等关键路径二次校验运行环境。 */
    fun isCompromised(context: Context?): Boolean {
        if (context == null) return true
        return !verifySignature(context) || isHooked()
    }

    private fun verifySignature(context: Context): Boolean {
        return runCatching {
            val pm = context.packageManager
            val pkg = context.packageName
            val sigs: Array<Signature> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES)
                val signing = info.signingInfo
                when {
                    signing == null -> emptyArray()
                    signing.hasMultipleSigners() -> signing.apkContentsSigners
                    else -> signing.signingCertificateHistory
                }
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES).signatures ?: emptyArray()
            }
            sigs.any { sha256Hex(it.toByteArray()).equals(CERT_SHA256, ignoreCase = true) }
        }.getOrDefault(false)
    }

    private fun isHooked(): Boolean {
        // HMA/LSPosed 这类模块会在宿主进程里留下模块名；只在模块确实注入宿主时才拦截。
        if (Debug.isDebuggerConnected() || Debug.waitingForDebugger()) return true

        val status = readSmallFile("/proc/self/status")
        if (status.isEmpty()) return false
        val tracer = Regex("TracerPid:\\s*(\\d+)").find(status)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        if (tracer != 0) return true

        val maps = readSmallFile("/proc/self/maps").lowercase()
        if (maps.isEmpty()) return false

        // 仅检测运行期真正注入的 hook/gadget 映射；普通模块管理器、代理工具自身不算注入当前进程。
        if (maps.isNotEmpty() && HOOK_MARKERS.any { marker ->
                maps.contains("$marker.so") || maps.contains("/$marker") || maps.contains("_$marker")
            }
        ) return true

        return false
    }

    private fun ensureDeviceId(context: Context): String? {
        val local = File(context.filesDir, DEVICE_ID_NAME)
        val candidates = listOf(
            local,
            File("/sdcard/$DEVICE_ID_NAME"),
            File("/data/local/tmp/$DEVICE_ID_NAME")
        )
        for (file in candidates) {
            val id = normalizeDeviceId(runCatching { file.readText() }.getOrNull())
            if (id != null) {
                writeDeviceId(local, id)
                return id
            }
        }

        // Android 11+ 分区存储下直接读 /sdcard 可能被拦截，使用 root 读取已有设备标识
        for (path in listOf("/sdcard/$DEVICE_ID_NAME", "/data/local/tmp/$DEVICE_ID_NAME")) {
            val id = normalizeDeviceId(readViaSu(path))
            if (id != null) {
                writeDeviceId(local, id)
                return id
            }
        }

        val random = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val generated = random.joinToString("") { "%02x".format(it) }
        writeDeviceId(local, generated)
        return generated
    }

    private fun writeDeviceId(file: File, id: String) {
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(id)
        }
    }

    private fun normalizeDeviceId(raw: String?): String? {
        val value = raw?.trim()?.take(32)?.lowercase() ?: return null
        if (value.length < 16) return null
        if (!value.all { it in '0'..'9' || it in 'a'..'f' }) return null
        return value
    }

    private fun readViaSu(path: String): String? {
        return runCatching {
            val process = ProcessBuilder("su", "-c", "cat $path").redirectErrorStream(true).start()
            if (!process.waitFor(3, TimeUnit.SECONDS)) {
                process.destroy()
                return null
            }
            process.inputStream.bufferedReader().use { it.readText() }
        }.getOrNull()
    }

    private fun readSmallFile(path: String): String {
        return runCatching {
            val file = File(path)
            if (!file.isFile) return ""
            val limit = 512 * 1024
            file.inputStream().use { input ->
                val buffer = ByteArray(minOf(file.length().toInt().coerceAtLeast(0), limit).coerceAtLeast(4096))
                val out = StringBuilder()
                var total = 0
                while (total < limit) {
                    val n = input.read(buffer)
                    if (n <= 0) break
                    val take = minOf(n, limit - total)
                    out.append(String(buffer, 0, take, Charsets.UTF_8))
                    total += take
                }
                out.toString()
            }
        }.getOrDefault("")
    }

    private fun luaLongString(value: String): String {
        var eq = "=="
        while (value.contains("]$eq]")) eq += "="
        return "[$eq[$value]$eq]"
    }

    private fun sha256Hex(data: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }

    private fun deny(context: Context, message: String) {
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(context.applicationContext, message, Toast.LENGTH_LONG).show()
            Handler(Looper.getMainLooper()).postDelayed({
                android.os.Process.killProcess(android.os.Process.myPid())
            }, 1200)
        }
    }

    private val HOOK_MARKERS = listOf(
        "frida", "gum-js-loop", "gadget", "linjector", "libsubstrate", "xposed",
        "substrate", "dobby", "libhd", "libpk", "lspatch", "edxposed", "lsposed",
        "riru", "zygisk", "magisk", "frida-agent", "frida-gadget"
    )
}
