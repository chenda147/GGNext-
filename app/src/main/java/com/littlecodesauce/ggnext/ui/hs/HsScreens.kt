package com.littlecodesauce.ggnext.ui.hs

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.littlecodesauce.ggnext.core.Session
import com.littlecodesauce.ggnext.core.Sheet
import com.littlecodesauce.ggnext.core.Ui
import com.littlecodesauce.ggnext.hs.HsGate
import com.littlecodesauce.ggnext.hs.HsSession
import com.littlecodesauce.ggnext.hs.HsState
import com.littlecodesauce.ggnext.lua.LuaOverlayHost
import com.littlecodesauce.ggnext.lua.LuaScriptEngine
import com.littlecodesauce.ggnext.service.PanelDrag
import com.littlecodesauce.ggnext.ui.components.GgBadge
import com.littlecodesauce.ggnext.ui.components.GgIconActionButton
import com.littlecodesauce.ggnext.ui.components.GgInputBox
import com.littlecodesauce.ggnext.ui.components.GgSurfaceCard
import com.littlecodesauce.ggnext.ui.components.GgTextField
import com.littlecodesauce.ggnext.ui.components.Hairline
import com.littlecodesauce.ggnext.ui.components.RoseButton
import com.littlecodesauce.ggnext.ui.components.ggGlassSurface
import com.littlecodesauce.ggnext.ui.sheet.SheetHost
import com.littlecodesauce.ggnext.ui.theme.GgBorder
import com.littlecodesauce.ggnext.ui.theme.GgShapes
import com.littlecodesauce.ggnext.ui.theme.Rose
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun formatExpiry(ms: Long): String {
    if (ms <= 0L) return "未同步"
    return runCatching {
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA).format(Date(ms))
    }.getOrDefault("未同步")
}

/**
 * 启动即登录：只保留卡密输入与到期时间。
 * 输入后直接触发 loader，激活成功立即进入脚本自己的界面。
 */
@Composable
fun HsLoginScreen(
    hs: HsState,
    onLogin: (String) -> Unit,
    onRetry: () -> Unit
) {
    var input by remember { mutableStateOf("") }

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
                text = "输入卡密，直接启动脚本",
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
                    text = "一次输入自动记住，下次打开直接启动",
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
                        onValueChange = { input = it.text.uppercase(Locale.ROOT) },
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
                    onClick = { onLogin(input.trim()) }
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
 * 脚本自己的界面：内容区直接渲染云端脚本的 gg.choice / gg.prompt / gg.alert，
 * 顶部只保留绑定进程、最小化、最大化/还原，不再插入额外的首页或配置页。
 */
@Composable
fun ScriptPanelScreen(
    ui: Ui,
    compact: Boolean,
    onMinimize: () -> Unit
) {
    val hs by HsSession.state.collectAsStateWithLifecycle()
    val lua by LuaScriptEngine.state.collectAsStateWithLifecycle()
    val maximized = ui.scriptPanelMaximized
    val targetLabel = ui.target?.label ?: "未绑定进程"
    val context = LocalContext.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (maximized) Color.Black.copy(alpha = 0.25f) else Color.Transparent),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .then(
                    when {
                        maximized -> Modifier.fillMaxSize()
                        compact -> Modifier
                            .fillMaxSize()
                            .padding(6.dp)
                        else -> Modifier
                            .fillMaxWidth(0.90f)
                            .fillMaxHeight(0.66f)
                    }
                )
                .clip(RoundedCornerShape(if (maximized) 0.dp else 22.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(Rose.Card, Rose.Surface)
                    )
                )
                .border(
                    width = GgBorder.Default,
                    color = if (maximized) Rose.Divider else Rose.Primary.copy(alpha = 0.28f),
                    shape = RoundedCornerShape(if (maximized) 0.dp else 22.dp)
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 9.dp, end = 3.dp, top = 5.dp, bottom = 1.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .pointerInput(maximized) {
                            if (!maximized) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    PanelDrag.dragBy(dragAmount.x, dragAmount.y)
                                }
                            }
                        },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DragIndicator,
                        contentDescription = "移动",
                        tint = Rose.TextDim,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "幻兽爱合成",
                            color = Rose.Text,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (lua.running) "脚本运行中 · 到期 ${formatExpiry(hs.expireAtMs)}" else "脚本未运行",
                            color = Rose.TextSecond,
                            fontSize = 9.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                GgIconActionButton(
                    icon = Icons.Rounded.Remove,
                    contentDescription = "最小化",
                    onClick = onMinimize,
                    tint = Rose.TextSecond,
                    boxSize = 28.dp,
                    iconSize = 15.dp
                )
                GgIconActionButton(
                    icon = Icons.Rounded.OpenInFull,
                    contentDescription = if (maximized) "还原" else "最大化",
                    onClick = { Session.toggleScriptPanelMaximized() },
                    tint = Rose.Primary,
                    boxSize = 32.dp,
                    iconSize = 17.dp
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 0.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .ggGlassSurface(
                        shape = GgShapes.Md,
                        baseColor = Rose.CardHigh,
                        borderColor = Rose.Divider,
                        borderWidth = GgBorder.Thin
                    )
                    .clickable {
                        Session.setScriptPanelMaximized(true)
                        Session.openSheet(Sheet.PROCESS)
                    }
                    .padding(horizontal = 7.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "进程",
                    color = Rose.TextDim,
                    fontSize = 9.sp
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = targetLabel,
                    color = if (ui.target != null) Rose.Text else Rose.TextSecond,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                GgBadge(
                    text = "绑定",
                    textColor = Rose.Primary,
                    fontSize = 9f,
                    horizontalPadding = 5.dp,
                    verticalPadding = 1.5.dp
                )
            }
            Hairline()

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (lua.activeDialog == null && lua.activeUiPanel == null) {
                    if (lua.running) {
                        Text(
                            text = "脚本运行中",
                            color = Rose.TextDim,
                            fontSize = 12.sp,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    } else {
                        RoseButton(
                            label = "启动脚本",
                            filled = true,
                            modifier = Modifier.align(Alignment.Center),
                            onClick = {
                                val key = HsSession.state.value.cardKey
                                if (key.isNotBlank()) HsGate.startWithKey(context, key)
                            }
                        )
                    }
                }
                LuaOverlayHost(
                    modifier = Modifier.fillMaxSize(),
                    compactChoice = true
                )
            }
        }

        SheetHost(ui)
    }
}
