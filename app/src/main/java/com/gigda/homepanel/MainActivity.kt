package com.gigda.homepanel

import android.content.Context
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val BG = Color(0xFF14181F)
private val PANEL = Color(0xFF1E242D)
private val TEXT = Color(0xFFE9EEF4)
private val MUTED = Color(0xFF9AA6B5)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme(colorScheme = darkColorScheme()) {
                    Surface(Modifier.fillMaxSize(), color = BG) { App() }
                }
            }
        }
        hideBars()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideBars()
    }

    private fun hideBars() {
        val c = WindowCompat.getInsetsController(window, window.decorView)
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        c.hide(WindowInsetsCompat.Type.systemBars())
    }
}

sealed class Screen {
    object Home : Screen()
    object Settings : Screen()
    data class Full(val cam: Cam) : Screen()
}

@Composable
fun App() {
    val ctx = LocalContext.current
    var config by remember { mutableStateOf(Store.load(ctx)) }
    var screen by remember {
        mutableStateOf<Screen>(
            if (config.localHost.isBlank() && config.remoteHost.isBlank() && config.sensiboKey.isBlank()) Screen.Settings else Screen.Home
        )
    }
    BackHandler(enabled = screen !is Screen.Home) { screen = Screen.Home }

    when (val s = screen) {
        is Screen.Home -> Dashboard(config, onSettings = { screen = Screen.Settings }, onOpen = { screen = Screen.Full(it) })
        is Screen.Settings -> SettingsScreen(config, onSave = {
            Store.save(ctx, it); config = it; screen = Screen.Home
        }, onCancel = { screen = Screen.Home })
        is Screen.Full -> Box(Modifier.fillMaxSize().background(Color.Black).clickable { screen = Screen.Home }) {
            CameraPlayer(s.cam.mainUrl, Modifier.fillMaxSize(), audio = true)
            Text(
                s.cam.name + "   (לחיצה לחזרה)", color = Color.White, fontSize = 18.sp,
                modifier = Modifier.align(Alignment.TopStart).background(Color(0x99000000)).padding(10.dp)
            )
        }
    }
}

@Composable
fun Dashboard(config: Config, onSettings: () -> Unit, onOpen: (Cam) -> Unit) {
    var resolved by remember { mutableStateOf<Resolved?>(null) }
    var refresh by remember { mutableStateOf(0) }
    var units by remember { mutableStateOf<List<AcUnit>>(emptyList()) }
    var acError by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<AcUnit?>(null) }

    LaunchedEffect(config, refresh) {
        resolved = null
        resolved = resolve(config)
    }

    LaunchedEffect(config.sensiboKey) {
        if (config.sensiboKey.isBlank()) return@LaunchedEffect
        while (true) {
            if (pending == null) {
                try {
                    units = Sensibo.list(config.sensiboKey)
                    acError = null
                } catch (e: Exception) {
                    acError = "אין חיבור לסנסיבו"
                }
            }
            delay(20000)
        }
    }

    // Debounced send: wait for taps to settle, then send once.
    LaunchedEffect(pending) {
        val p = pending ?: return@LaunchedEffect
        delay(800)
        try {
            Sensibo.set(config.sensiboKey, p)
            acError = null
        } catch (e: Exception) {
            acError = "שליחת הפקודה נכשלה"
        }
        pending = null
        try { units = Sensibo.list(config.sensiboKey) } catch (e: Exception) { }
    }

    val onChange: (AcUnit) -> Unit = { n ->
        units = units.map { if (it.id == n.id) n else it }
        pending = n
    }

    BoxWithConstraints(Modifier.fillMaxSize().padding(14.dp)) {
        val wide = maxWidth > maxHeight
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TopBar(units, resolved?.mode, onRefresh = { refresh++ }, onSettings = onSettings)
            if (wide) {
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CamPanel(resolved, onOpen, Modifier.weight(1.5f).fillMaxSize())
                    SidePanel(config, units, acError, onChange, Modifier.weight(1f).fillMaxSize())
                }
            } else {
                CamPanel(resolved, onOpen, Modifier.fillMaxWidth().weight(1f))
                SidePanel(config, units, acError, onChange, Modifier.fillMaxWidth().weight(1f))
            }
        }
    }
}

@Composable
fun TopBar(units: List<AcUnit>, mode: String?, onRefresh: () -> Unit, onSettings: () -> Unit) {
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val dateFmt = remember { SimpleDateFormat("EEEE, d בMMMM", Locale("he")) }

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(timeFmt.format(Date(now)), fontSize = 64.sp, fontWeight = FontWeight.Bold, color = TEXT)
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Text(dateFmt.format(Date(now)), fontSize = 22.sp, color = TEXT)
            val line = units.filter { it.temp != null }.joinToString("    ") {
                "${it.name} ${"%.1f".format(it.temp)}°" + (it.humidity?.let { h -> " · ${h.toInt()}%" } ?: "")
            }
            if (line.isNotEmpty()) Text(line, fontSize = 17.sp, color = MUTED)
        }
        mode?.let { Text(it, fontSize = 13.sp, color = MUTED) }
        Spacer(Modifier.width(8.dp))
        SmallBtn("↻", onRefresh)
        Spacer(Modifier.width(8.dp))
        SmallBtn("⚙", onSettings)
    }
}

@Composable
fun SmallBtn(text: String, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(PANEL).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(text, fontSize = 22.sp, color = MUTED) }
}

@Composable
fun CamPanel(resolved: Resolved?, onOpen: (Cam) -> Unit, modifier: Modifier) {
    Box(modifier.clip(RoundedCornerShape(24.dp)).background(PANEL).padding(8.dp)) {
        when {
            resolved == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("בודק חיבור למצלמות…", color = MUTED, fontSize = 18.sp) }
            resolved.cams.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("אין מצלמות. הכנס כתובת NVR בהגדרות (⚙).", color = MUTED, fontSize = 18.sp, textAlign = TextAlign.Center)
            }
            else -> LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(resolved.cams, key = { it.subUrl }) { cam ->
                    Box(Modifier.aspectRatio(16f / 9f).clip(RoundedCornerShape(14.dp)).clickable { onOpen(cam) }) {
                        CameraPlayer(cam.subUrl, Modifier.fillMaxSize(), audio = false)
                        Text(
                            cam.name, fontSize = 14.sp, color = Color.White,
                            modifier = Modifier.align(Alignment.TopStart).background(Color(0x99000000)).padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SidePanel(config: Config, units: List<AcUnit>, acError: String?, onChange: (AcUnit) -> Unit, modifier: Modifier) {
    val ctx = LocalContext.current
    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (config.sensiboKey.isBlank()) {
            Text("להפעלת שליטה במזגנים: הכנס מפתח סנסיבו בהגדרות (⚙).", color = MUTED, fontSize = 16.sp)
        }
        acError?.let { Text(it, color = Color(0xFFFFB4A9), fontSize = 16.sp) }
        units.forEach { AcCard(it, onChange) }

        config.tiles.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { t ->
                    Button(
                        onClick = { launchApp(ctx, t.pkg) },
                        shape = RoundedCornerShape(22.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFE0B2), contentColor = Color(0xFF3B2A12)),
                        modifier = Modifier.weight(1f).height(84.dp)
                    ) { Text(t.label, fontSize = 20.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

fun launchApp(ctx: Context, pkg: String) {
    val i = ctx.packageManager.getLaunchIntentForPackage(pkg)
    if (i != null) ctx.startActivity(i) else Toast.makeText(ctx, "האפליקציה לא נמצאה", Toast.LENGTH_SHORT).show()
}

private val MODES = listOf("cool" to "קירור", "heat" to "חימום", "fan" to "מאוורר", "dry" to "ייבוש", "auto" to "אוטו")

@Composable
fun AcCard(u: AcUnit, onChange: (AcUnit) -> Unit) {
    val bg = if (u.on) Color(0xFFBFE7F7) else Color(0xFF2B323C)
    val fg = if (u.on) Color(0xFF12303B) else Color(0xFFE6EAF0)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(bg).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(u.name, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = fg, modifier = Modifier.weight(1f))
            Button(
                onClick = { onChange(u.copy(on = !u.on)) },
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (u.on) Color(0xFF12303B) else Color(0xFFBFE7F7),
                    contentColor = if (u.on) Color(0xFFBFE7F7) else Color(0xFF12303B)
                ),
                modifier = Modifier.height(52.dp)
            ) { Text(if (u.on) "כבה" else "הפעל", fontSize = 18.sp, fontWeight = FontWeight.Bold) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
            RoundBtn("−", fg) { if (u.target > 16) onChange(u.copy(target = u.target - 1)) }
            Text("${u.target}°", fontSize = 48.sp, fontWeight = FontWeight.Bold, color = fg)
            RoundBtn("+", fg) { if (u.target < 30) onChange(u.copy(target = u.target + 1)) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MODES.forEach { (key, label) ->
                Chip(label, u.mode == key, fg, Modifier.weight(1f)) { onChange(u.copy(mode = key, on = true)) }
            }
        }
    }
}

@Composable
fun RoundBtn(text: String, fg: Color, onClick: () -> Unit) {
    Box(
        Modifier.size(64.dp).clip(CircleShape).border(2.dp, fg.copy(alpha = 0.5f), CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(text, fontSize = 32.sp, fontWeight = FontWeight.Bold, color = fg) }
}

@Composable
fun Chip(text: String, selected: Boolean, fg: Color, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier.clip(shape)
            .background(if (selected) fg.copy(alpha = 0.22f) else Color.Transparent)
            .border(1.5.dp, fg.copy(alpha = 0.5f), shape)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = fg, fontSize = 15.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
    }
}
