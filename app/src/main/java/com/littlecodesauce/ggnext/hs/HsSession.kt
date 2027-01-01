package com.littlecodesauce.ggnext.hs

import android.content.Context
import android.content.SharedPreferences
import com.littlecodesauce.ggnext.lua.LuaScriptEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File

/**
 * 客户端登录态：记住卡密、到期时间、套餐信息。
 *
 * 卡密只在本地 SharedPreferences 保存；到期时间与剩余次数由云端激活响应写入，
 * loader 通过 .hsahc_meta.json 回传，HsSession 轮询后刷新界面。
 */
data class HsState(
    val cardKey: String = "",
    val expireAtMs: Long = 0L,
    val plan: String = "",
    val runsLeft: Int = -1,
    val verifying: Boolean = false,
    val loggedIn: Boolean = false,
    val error: String = "",
    val scriptRunning: Boolean = false,
    val logs: List<String> = emptyList(),
    val activationTick: Long = 0L
)

object HsSession {

    private const val PREFS_NAME = "hs_auth"
    private const val KEY_CARD = "card_key"
    private const val KEY_EXP = "exp"
    private const val KEY_PLAN = "plan"
    private const val KEY_RUNS = "runs_left"

    private var prefs: SharedPreferences? = null
    private val _state = MutableStateFlow(HsState())
    val state: StateFlow<HsState> = _state.asStateFlow()

    private var watcher: Job? = null
    private var lastMeta = ""
    private var lastError = ""
    private var lastLuaRunning = false

    fun init(context: Context) {
        if (prefs != null) return
        val app = context.applicationContext
        val p = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = p
        val key = p.getString(KEY_CARD, "").orEmpty()
        val exp = p.getLong(KEY_EXP, 0L)
        val plan = p.getString(KEY_PLAN, "").orEmpty()
        val runs = p.getInt(KEY_RUNS, -1)
        val now = System.currentTimeMillis()
        val valid = key.isNotBlank() && exp > now
        val expired = key.isNotBlank() && exp > 0L && exp <= now
        _state.value = HsState(
            cardKey = key,
            expireAtMs = exp,
            plan = plan,
            runsLeft = runs,
            loggedIn = valid,
            error = if (expired) "卡密已过期，请重新输入" else ""
        )
    }

    fun rememberKey(key: String) {
        val clean = key.trim()
        prefs?.edit()?.putString(KEY_CARD, clean)?.apply()
        _state.update {
            it.copy(
                cardKey = clean,
                verifying = true,
                loggedIn = false,
                error = ""
            )
        }
    }

    fun saveActivation(expireAtMs: Long, plan: String, runsLeft: Int) {
        val now = System.currentTimeMillis()
        prefs?.edit()
            ?.putLong(KEY_EXP, expireAtMs)
            ?.putString(KEY_PLAN, plan)
            ?.putInt(KEY_RUNS, runsLeft)
            ?.apply()
        _state.update {
            it.copy(
                expireAtMs = expireAtMs,
                plan = plan,
                runsLeft = runsLeft,
                loggedIn = expireAtMs > now,
                verifying = false,
                error = if (expireAtMs > now) "" else "卡密已过期，请重新输入",
                activationTick = now
            )
        }
    }

    fun clearLogin() {
        prefs?.edit()
            ?.remove(KEY_CARD)
            ?.remove(KEY_EXP)
            ?.remove(KEY_PLAN)
            ?.remove(KEY_RUNS)
            ?.apply()
        _state.value = HsState()
        lastMeta = ""
        lastError = ""
    }

    fun setVerifying(value: Boolean) {
        _state.update { it.copy(verifying = value) }
    }

    fun setError(message: String) {
        _state.update { it.copy(error = message, verifying = false) }
    }

    fun startWatcher(context: Context) {
        if (watcher?.isActive == true) return
        val app = context.applicationContext
        watcher = CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            while (isActive) {
                syncFiles(app)
                syncLua()
                delay(350)
            }
        }
    }

    private fun syncFiles(context: Context) {
        val metaFile = File(context.filesDir, ".hsahc_meta.json")
        if (metaFile.isFile) {
            val raw = runCatching { metaFile.readText() }.getOrNull().orEmpty()
            if (raw.isNotBlank() && raw != lastMeta) {
                lastMeta = raw
                runCatching {
                    val obj = JSONObject(raw)
                    val exp = obj.optLong("exp", 0L)
                    val plan = obj.optString("plan", "")
                    val runs = obj.optInt("runsLeft", -1)
                    if (exp > 0L) saveActivation(exp, plan, runs)
                }
            }
        }

        val errFile = File(context.filesDir, ".hsahc_error.json")
        if (errFile.isFile) {
            val raw = runCatching { errFile.readText() }.getOrNull().orEmpty()
            if (raw.isNotBlank() && raw != lastError) {
                lastError = raw
                runCatching {
                    val obj = JSONObject(raw)
                    val msg = obj.optString("message", "").ifBlank {
                        obj.optString("code", "操作失败")
                    }
                    _state.update { it.copy(error = msg, verifying = false) }
                }
            }
        }
    }

    private fun syncLua() {
        val lua = LuaScriptEngine.state.value
        val running = lua.running
        val logs = lua.logs.takeLast(40)
        _state.update { it.copy(scriptRunning = running, logs = logs) }
        if (lastLuaRunning && !running) {
            _state.update { it.copy(verifying = false) }
        }
        lastLuaRunning = running
    }
}
