package com.littlecodesauce.ggnext.ui.hs

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.littlecodesauce.ggnext.core.Session
import com.littlecodesauce.ggnext.core.Ui
import com.littlecodesauce.ggnext.hs.HsSession
import com.littlecodesauce.ggnext.hs.HsState
import com.littlecodesauce.ggnext.lua.LuaFloatingOverlayControls
import com.littlecodesauce.ggnext.lua.LuaOverlayHost
import com.littlecodesauce.ggnext.lua.LuaScriptEngine
import com.littlecodesauce.ggnext.ui.components.GgBadge
import com.littlecodesauce.ggnext.ui.components.GgInputBox
import com.littlecodesauce.ggnext.ui.components.GgSurfaceCard
import com.littlecodesauce.ggnext.ui.components.GgTextField
import com.littlecodesauce.ggnext.ui.components.Hairline
import com.littlecodesauce.ggnext.ui.components.RoseButton
import com.littlecodesauce.ggnext.ui.components.fsp
import com.littlecodesauce.ggnext.ui.theme.GgBorder
import com.littlecodesauce.ggnext.ui.theme.GgShapes
import com.littlecodesauce.ggnext.ui.theme.GgSpacing
import com.littlecodesauce.ggnext.ui.theme.Rose
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

private fun formatExpiry(ms: Long): String {
    if (ms <= 0L) return "未同步"
    return runCatching {
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA).format(Date(ms))
    }.getOrDefault("未同步")
}

private fun remainDays(ms: Long): String {
    if (ms <= 0L) return ""
    val diff = ms - System.currentTimeMillis()
    if (diff <= 0L) return "已过期"
    val days = max(1L, diff / 86_400_000L)
    return "剩余 $days 天"
}

private fun planLabel(plan: String): String = when (plan.lowercase()) {
    "standard" -> "标准版"
    "pro" -> "专业版"
    "vip" -> "VIP"
    "" -> "标准版"
    else -> plan
}

private fun runsLabel(runs: Int): String = if (runs < 0) "不限" else runs.toString()

/**
 * 启动即登录：只保留卡密输入与到期时间，不再展示 GG 的多页配置。
 */
@Composable
fun HsLoginScreen(
    hs: HsState,
    onLogin: (String) -> Unit,
    onRetry: () -> Unit
) {
    var input by remember { mutableStateOf("") }
    var submitted by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF0B0B12),
                        Rose.Surface,
                        Rose.Surface
                    )
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(horizontal = 22.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "HSAHC",
                color = Rose.Primary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 3.sp
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "幻兽爱合成",
                color = Rose.Text,
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "输入卡密，直接进入脚本功能",
                color = Rose.TextSecond,
                fontSize = 14.sp
            )
            Spacer(Modifier.height(28.dp))

            GgSurfaceCard(
                shape = RoundedCornerShape(24.dp),
                backgroundColor = Rose.Card,
                borderColor = Rose.Divider,
                contentPadding = PaddingValues(20.dp)
            ) {
                Text(
                    text = "卡密登录",
                    color = Rose.Text,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "一次输入自动记住，下次打开直接进入",
                    color = Rose.TextDim,
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(16.dp))

                GgInputBox(
                    height = 54.dp,
                    shape = RoundedCornerShape(14.dp),
                    backgroundColor = Rose.CardHigh,
                    borderColor = if (hs.error.isNotBlank()) Rose.Red.copy(alpha = 0.65f) else Rose.Divider,
                    borderWidth = if (hs.error.isNotBlank()) GgBorder.Default else GgBorder.Thin
                ) {
                    GgTextField(
                        value = TextFieldValue(input),
                        onValueChange = {
                            input = it.text.uppercase(Locale.ROOT)
                            submitted = false
                        },
                        placeholder = "HSHC-XXXX-XXXX-XXXX-XXXX-XXXX",
                        suppressSystemKeyboard = false,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (hs.error.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = hs.error,
                        color = Rose.Red,
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp
                    )
                }

                Spacer(Modifier.height(16.dp))
                RoseButton(
                    label = if (hs.verifying) "正在验证卡密…" else "进入脚本",
                    filled = true,
                    enabled = !hs.verifying && input.trim().length >= 24,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    onClick = {
                        submitted = true
                        onLogin(input.trim())
                    }
                )

                if (hs.cardKey.isNotBlank() && hs.error.isNotBlank() && !hs.verifying) {
                    Spacer(Modifier.height(8.dp))
                    RoseButton(
                        label = "重试上次卡密",
                        enabled = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                        onClick = onRetry
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
            Text(
                text = "到期时间由云端同步 · 卡密仅保存在本机",
                color = Rose.TextDim,
                fontSize = 11.5.sp,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
        }
    }
}

/**
 * 登录后的极简首页：只展示脚本状态、到期时间与三个操作。
 */
@Composable
fun HsHomeScreen(
    hs: HsState,
    onOpenPanel: () -> Unit,
    onRestart: () -> Unit,
    onChangeKey: () -> Unit
) {
    val lua by LuaScriptEngine.state.collectAsStateWithLifecycle()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF0B0B12),
                        Rose.Surface,
                        Rose.Surface
                    )
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(horizontal = 20.dp, vertical = 18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "HSAHC",
                        color = Rose.Primary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.5.sp
                    )
                    Text(
                        text = "幻兽爱合成",
                        color = Rose.Text,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                GgBadge(text = "已登录", textColor = Rose.Green, translate = false)
            }

            Spacer(Modifier.height(20.dp))

            GgSurfaceCard(
                shape = RoundedCornerShape(24.dp),
                backgroundColor = Rose.Card,
                borderColor = Rose.Divider,
                contentPadding = PaddingValues(20.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(if (lua.running) Rose.Green else Rose.Yellow)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = if (lua.running) "脚本运行中" else "脚本已就绪",
                            color = Rose.Text,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (lua.running) "点击悬浮球展开脚本功能" else "点击下方按钮启动脚本",
                            color = Rose.TextSecond,
                            fontSize = 12.5.sp
                        )
                    }
                }

                if (hs.error.isNotBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = hs.error,
                        color = Rose.Red,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                }

                Spacer(Modifier.height(18.dp))
                Hairline()
                Spacer(Modifier.height(14.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    InfoTile(
                        label = "到期时间",
                        value = formatExpiry(hs.expireAtMs),
                        modifier = Modifier.weight(1.35f)
                    )
                    InfoTile(
                        label = "套餐",
                        value = planLabel(hs.plan),
                        modifier = Modifier.weight(0.75f)
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    InfoTile(
                        label = "剩余",
                        value = remainDays(hs.expireAtMs).ifBlank { "—" },
                        modifier = Modifier.weight(1f)
                    )
                    InfoTile(
                        label = "可用次数",
                        value = runsLabel(hs.runsLeft),
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(Modifier.height(18.dp))
                RoseButton(
                    label = if (lua.running) "打开脚本功能" else "启动脚本",
                    filled = true,
                    enabled = !hs.verifying,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    onClick = {
                        if (lua.running) {
                            onOpenPanel()
                        } else {
                            onRestart()
                        }
                    }
                )

                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    RoseButton(
                        label = "重新加载",
                        enabled = !hs.verifying,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
                        onClick = onRestart
                    )
                    RoseButton(
                        label = "更换卡密",
                        enabled = !hs.verifying,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
                        onClick = onChangeKey
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            GgSurfaceCard(
                shape = RoundedCornerShape(20.dp),
                backgroundColor = Rose.Card,
                borderColor = Rose.Divider,
                contentPadding = PaddingValues(16.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = "运行日志",
                    color = Rose.TextSecond,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(8.dp))
                if (hs.logs.isEmpty()) {
                    Text(
                        text = "暂无日志",
                        color = Rose.TextDim,
                        fontSize = 12.sp
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        hs.logs.takeLast(30).forEach { line ->
                            Text(
                                text = line,
                                color = Rose.TextSecond,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Text(
                text = "卡密已记住，下次打开自动登录",
                color = Rose.TextDim,
                fontSize = 11.5.sp,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
        }
    }
}

@Composable
private fun InfoTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Rose.CardHigh.copy(alpha = 0.72f))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(
            text = label,
            color = Rose.TextDim,
            fontSize = 10.5.sp
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = value,
            color = Rose.Text,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * 悬浮球展开后的脚本功能页：只保留状态、日志、启动/停止、最小化/最大化。
 * 云端脚本的 gg.choice / gg.prompt / gg.alert 仍由 LuaOverlayHost 渲染在顶层。
 */
@Composable
fun ScriptPanelScreen(
    ui: Ui,
    compact: Boolean,
    onMinimize: () -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onRestart: () -> Unit,
    onChangeKey: () -> Unit
) {
    val hs by HsSession.state.collectAsStateWithLifecycle()
    val lua by LuaScriptEngine.state.collectAsStateWithLifecycle()
    val maximized = ui.scriptPanelMaximized

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (maximized) Color.Black.copy(alpha = 0.28f) else Color.Transparent),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .then(
                    when {
                        maximized -> Modifier.fillMaxSize()
                        compact -> Modifier
                            .fillMaxSize()
                            .padding(8.dp)
                        else -> Modifier
                            .fillMaxWidth(0.94f)
                            .fillMaxHeight(0.90f)
                    }
                )
                .clip(RoundedCornerShape(if (maximized) 0.dp else 24.dp))
                .background(Rose.Surface)
                .border(
                    width = GgBorder.Default,
                    color = if (maximized) Rose.Divider else Rose.Primary.copy(alpha = 0.28f),
                    shape = RoundedCornerShape(if (maximized) 0.dp else 24.dp)
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "脚本功能",
                        color = Rose.Text,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "到期 ${formatExpiry(hs.expireAtMs)} · ${planLabel(hs.plan)}",
                        color = Rose.TextSecond,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                RoseButton(
                    label = "最小化",
                    modifier = Modifier.height(36.dp),
                    onClick = onMinimize
                )
                Spacer(Modifier.width(6.dp))
                RoseButton(
                    label = if (maximized) "还原" else "最大化",
                    filled = maximized,
                    modifier = Modifier.height(36.dp),
                    onClick = { Session.toggleScriptPanelMaximized() }
                )
            }
            Hairline()

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(if (lua.running) Rose.Green else Rose.Yellow)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (lua.running) "运行中" else "未运行",
                        color = Rose.Text,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    if (lua.running) {
                        RoseButton(
                            label = "停止脚本",
                            filled = true,
                            modifier = Modifier.height(38.dp),
                            onClick = onStop
                        )
                    } else {
                        RoseButton(
                            label = "启动脚本",
                            filled = true,
                            enabled = !hs.verifying,
                            modifier = Modifier.height(38.dp),
                            onClick = onStart
                        )
                    }
                }

                if (hs.error.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = hs.error,
                        color = Rose.Red,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                }

                Spacer(Modifier.height(12.dp))
                GgSurfaceCard(
                    shape = RoundedCornerShape(14.dp),
                    backgroundColor = Rose.Card,
                    borderColor = Rose.Divider,
                    contentPadding = PaddingValues(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        InfoTile(
                            label = "到期时间",
                            value = formatExpiry(hs.expireAtMs),
                            modifier = Modifier.weight(1.3f)
                        )
                        InfoTile(
                            label = "剩余",
                            value = remainDays(hs.expireAtMs).ifBlank { "—" },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Text(
                    text = "运行日志",
                    color = Rose.TextSecond,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(6.dp))
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (hs.logs.isEmpty()) {
                        Text(
                            text = "暂无日志",
                            color = Rose.TextDim,
                            fontSize = 12.sp
                        )
                    } else {
                        hs.logs.takeLast(80).forEach { line ->
                            Text(
                                text = line,
                                color = Rose.TextSecond,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RoseButton(
                        label = "重新加载",
                        enabled = !hs.verifying,
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp),
                        onClick = onRestart
                    )
                    RoseButton(
                        label = "更换卡密",
                        enabled = !hs.verifying,
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp),
                        onClick = onChangeKey
                    )
                }
            }
        }

        LuaOverlayHost()
        LuaFloatingOverlayControls(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(14.dp)
        )
    }
}
