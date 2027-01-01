package com.littlecodesauce.ggnext

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.littlecodesauce.ggnext.core.Session
import com.littlecodesauce.ggnext.core.Ui
import com.littlecodesauce.ggnext.data.AppIconCache
import com.littlecodesauce.ggnext.hs.HsGate
import com.littlecodesauce.ggnext.hs.HsSession
import com.littlecodesauce.ggnext.lua.LuaScriptEngine
import com.littlecodesauce.ggnext.service.OverlayManager
import com.littlecodesauce.ggnext.service.OverlayState
import com.littlecodesauce.ggnext.ui.ToastBubble
import com.littlecodesauce.ggnext.ui.components.clickableLongPress
import com.littlecodesauce.ggnext.ui.components.ggGlassSurface
import com.littlecodesauce.ggnext.ui.hs.HsHomeScreen
import com.littlecodesauce.ggnext.ui.hs.HsLoginScreen
import com.littlecodesauce.ggnext.ui.hs.ScriptPanelScreen
import com.littlecodesauce.ggnext.ui.theme.DarkMode
import com.littlecodesauce.ggnext.ui.theme.GgNextTheme
import com.littlecodesauce.ggnext.ui.theme.Motion
import com.littlecodesauce.ggnext.ui.theme.Rose
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * 极简客户端主界面：
 * - 未登录：只显示卡密输入；
 * - 已登录：显示到期时间、脚本状态、启动/重新加载/更换卡密；
 * - 悬浮球展开：直接进入脚本功能页，可最小化到悬浮球或最大化到全屏。
 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
            window.isStatusBarContrastEnforced = false
        }
        Session.init(application)
        HsSession.init(application)

        lifecycleScope.launch {
            Session.ui.filter { it.settingsLoaded }.first()
            HsSession.startWatcher(applicationContext)
            if (HsSession.state.value.loggedIn && !LuaScriptEngine.isRunning()) {
                withContext(Dispatchers.IO) { HsGate.autoStart(applicationContext) }
            }
        }

        if (intent?.getBooleanExtra(EXTRA_PANEL, false) == true && HsSession.state.value.loggedIn) {
            Session.setFloatingBallVisible(true)
            Session.setPanelVisible(true)
        }

        setContent {
            GgNextTheme {
                val ui by Session.ui.collectAsStateWithLifecycle()
                val hs by HsSession.state.collectAsStateWithLifecycle()
                val lua by LuaScriptEngine.state.collectAsStateWithLifecycle()
                val toast by Session.toastState.collectAsStateWithLifecycle()
                val systemDark = isSystemInDarkTheme()
                val isDark = when (ui.darkMode) {
                    DarkMode.DARK -> true
                    DarkMode.LIGHT -> false
                    DarkMode.FOLLOW -> systemDark
                }

                LaunchedEffect(isDark) {
                    val barStyle = if (isDark) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    }
                    enableEdgeToEdge(
                        statusBarStyle = barStyle,
                        navigationBarStyle = barStyle
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        window.isNavigationBarContrastEnforced = false
                        window.isStatusBarContrastEnforced = false
                    }
                }

                LaunchedEffect(hs.loggedIn, hs.activationTick) {
                    if (hs.loggedIn) {
                        OverlayManager.start(applicationContext)
                    }
                }

                Box(Modifier.fillMaxSize()) {
                    if (!hs.loggedIn) {
                        HsLoginScreen(
                            hs = hs,
                            onLogin = { key -> loginWithKey(key) },
                            onRetry = {
                                val key = HsSession.state.value.cardKey
                                if (key.isNotBlank()) HsGate.startWithKey(applicationContext, key)
                            }
                        )
                    } else {
                        HsHomeScreen(
                            hs = hs,
                            onOpenPanel = {
                                Session.setPanelVisible(true)
                                if (!OverlayState.running) OverlayManager.start(applicationContext)
                            },
                            onRestart = { restartScript() },
                            onChangeKey = { changeCard() }
                        )
                    }

                    val showInActivityPanel =
                        ui.panelVisible && !OverlayState.panelAttachedToWindow && hs.loggedIn
                    AnimatedVisibility(
                        visible = showInActivityPanel,
                        enter = fadeIn(tween(180)) + scaleIn(tween(180), initialScale = 0.96f),
                        exit = fadeOut(tween(140)) + scaleOut(tween(140), targetScale = 0.97f),
                        modifier = Modifier.fillMaxSize().zIndex(10f)
                    ) {
                        ScriptPanelScreen(
                            ui = ui,
                            compact = false,
                            onMinimize = { Session.minimize() },
                            onStart = { startScript() },
                            onStop = { LuaScriptEngine.stopScript() },
                            onRestart = { restartScript() },
                            onChangeKey = { changeCard() }
                        )
                    }

                    toast?.let { msg ->
                        ToastBubble(msg) { Session.consumeToast() }
                    }

                    val showFallbackBall = hs.loggedIn &&
                        ui.floatingBallVisible &&
                        !ui.panelVisible &&
                        !OverlayState.ballAttachedToWindow &&
                        !OverlayState.running
                    if (showFallbackBall) {
                        InAppFloatingBall(
                            ui = ui,
                            onClick = { Session.setPanelVisible(true) },
                            onLongPress = { Session.toggleSpeedBar() }
                        )
                    }
                }
            }
        }
    }

    private fun loginWithKey(key: String) {
        HsSession.rememberKey(key)
        HsGate.startWithKey(applicationContext, key)
    }

    private fun startScript() {
        val hs = HsSession.state.value
        if (!hs.loggedIn || hs.cardKey.isBlank()) return
        if (!LuaScriptEngine.isRunning()) {
            HsGate.startWithKey(applicationContext, hs.cardKey)
        }
    }

    private fun restartScript() {
        val key = HsSession.state.value.cardKey
        if (key.isBlank()) return
        lifecycleScope.launch {
            LuaScriptEngine.stopScript()
            delay(700)
            if (!LuaScriptEngine.isRunning()) {
                HsGate.startWithKey(applicationContext, key)
            }
        }
    }

    private fun changeCard() {
        LuaScriptEngine.stopScript()
        OverlayManager.stop(applicationContext)
        Session.setPanelVisible(false)
        HsSession.clearLogin()
    }

    override fun onResume() {
        super.onResume()
        val st = Session.ui.value
        if (HsSession.state.value.loggedIn &&
            st.floatingBallVisible &&
            OverlayManager.canDraw(applicationContext) &&
            !OverlayState.running
        ) {
            OverlayManager.start(applicationContext)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_PANEL, false) && HsSession.state.value.loggedIn) {
            Session.setFloatingBallVisible(true)
            Session.setPanelVisible(true)
        }
    }

    companion object {
        const val EXTRA_PANEL = "open_panel"
    }
}

/**
 * 应用内悬浮球（同时支持短按打开面板、长按呼出原版 GG 变速调节栏 `<< [G] >>`）
 */
@Composable
private fun InAppFloatingBall(
    ui: Ui,
    onClick: () -> Unit,
    onLongPress: () -> Unit
) {
    var offsetX by remember { mutableFloatStateOf(36f) }
    var offsetY by remember { mutableFloatStateOf(420f) }
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (pressed) 0.9f else 1f, Motion.Fast, label = "ballScale")
    val sizeDp = (ui.settings["icons_size"]?.toIntOrNull() ?: 48).coerceIn(32, 80).dp

    Box(
        Modifier
            .fillMaxSize()
            .zIndex(50f)
    ) {
        Column(
            modifier = Modifier
                .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                .wrapContentSize(unbounded = true)
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        offsetX = (offsetX + dragAmount.x).coerceAtLeast(0f)
                        offsetY = (offsetY + dragAmount.y).coerceAtLeast(48f)
                    }
                },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (ui.speedBarExpanded) {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Rose.CardHigh.copy(alpha = 0.96f))
                            .border(1.dp, Rose.Primary.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                            .clickableLongPress(
                                onClick = { Session.stepSpeed(false) },
                                onLongPress = { Session.resetSpeed() }
                            )
                            .padding(horizontal = 11.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "<<",
                            color = Rose.Text,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }

                val ctx = LocalContext.current
                val targetProc = ui.target
                val targetBmp = remember(targetProc?.packageName, targetProc?.apkPath, targetProc?.uid, ui.metrics.showProcessIconOnBall) {
                    if (targetProc != null && ui.metrics.showProcessIconOnBall) {
                        AppIconCache.get(ctx, targetProc.packageName, targetProc.apkPath, targetProc.uid)
                    } else null
                }
                val ballBg = if (Rose.IsDark) Color(0xEE1E191D) else Color(0xEEFFFFFF)
                val ballTextColor = if (Rose.IsDark) Rose.Primary else Color(0xFF161014)
                Box(
                    Modifier
                        .size(sizeDp)
                        .scale(scale)
                        .ggGlassSurface(
                            shape = CircleShape,
                            baseColor = ballBg,
                            borderColor = Rose.Primary,
                            borderWidth = 2.dp,
                            respectBgOpacity = true,
                            bgOpacityScale = 0.94f,
                            accentColor = Rose.Primary,
                            highlightStrength = 1.25f
                        )
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onPress = {
                                    pressed = true
                                    tryAwaitRelease()
                                    pressed = false
                                },
                                onTap = { onClick() },
                                onLongPress = { onLongPress() }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (targetBmp != null) {
                        Image(
                            bitmap = targetBmp,
                            contentDescription = targetProc?.label,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(2.5.dp)
                                .clip(CircleShape)
                        )
                    } else {
                        Text(
                            text = "G",
                            color = ballTextColor,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (ui.speedBarExpanded) {
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Rose.CardHigh.copy(alpha = 0.96f))
                            .border(1.dp, Rose.Primary.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                            .clickableLongPress(
                                onClick = { Session.stepSpeed(true) },
                                onLongPress = { Session.setSpeedBarExpanded(false) }
                            )
                            .padding(horizontal = 11.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = ">>",
                            color = Rose.Text,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }

            if (ui.speedBarExpanded || ui.speedMultiplier != 1.0f) {
                Spacer(Modifier.height(3.dp))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Rose.CardHigh.copy(alpha = 0.96f))
                        .border(1.dp, Rose.Primary.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                        .clickableLongPress(
                            onClick = { Session.resetSpeed() },
                            onLongPress = { Session.setSpeedBarExpanded(false) }
                        )
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = ui.speedText,
                        color = if (ui.speedMultiplier != 1.0f) Rose.Primary else Rose.Text,
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
