package dev.nullrtp.launcher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.graphics.ImageBitmap
import kotlinx.coroutines.delay

private val Background = Color(0xFF080B09)
private val Surface = Color(0xFF111813)
private val Green = Color(0xFF39E69A)
private val Muted = Color(0xFF8A9B90)
private val White = Color(0xFFF2F7F3)

data class TvApp(
    val label: String,
    val packageName: String,
    val icon: ImageBitmap
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(8, 11, 9)
        window.navigationBarColor = android.graphics.Color.rgb(8, 11, 9)
        window.decorView.systemUiVisibility = 0

        setContent {
            MaterialTheme {
                LauncherScreen(
                    apps = loadApps(),
                    onLaunch = { packageName ->
                        packageManager.getLaunchIntentForPackage(packageName)?.let {
                            it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            runCatching { startActivity(it) }
                        }
                    },
                    onSettings = { openSystemSettings() },
                    onInputs = { openTvInputs() },
                    wifiConnected = isWifiConnected()
                )
            }
        }
    }

    private fun loadApps(): List<TvApp> {
        val pm = packageManager
        val leanback = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
        val standard = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = LinkedHashMap<String, android.content.pm.ResolveInfo>()

        pm.queryIntentActivities(leanback, 0).forEach {
            val pkg = it.activityInfo?.packageName ?: return@forEach
            if (pkg != packageName) resolved[pkg] = it
        }
        pm.queryIntentActivities(standard, 0).forEach {
            val pkg = it.activityInfo?.packageName ?: return@forEach
            if (pkg != packageName && !resolved.containsKey(pkg)) resolved[pkg] = it
        }

        return resolved.values.mapNotNull { info ->
            runCatching {
                val appInfo = info.activityInfo.applicationInfo
                TvApp(
                    label = pm.getApplicationLabel(appInfo).toString(),
                    packageName = info.activityInfo.packageName,
                    icon = drawableToBitmap(pm.getApplicationIcon(appInfo))
                )
            }.getOrNull()
        }.sortedBy { it.label.lowercase() }
    }

    private fun drawableToBitmap(drawable: Drawable): ImageBitmap {
        if (drawable is BitmapDrawable) return drawable.bitmap.asImageBitmap()
        val width = drawable.intrinsicWidth.coerceAtLeast(1).coerceAtMost(192)
        val height = drawable.intrinsicHeight.coerceAtLeast(1).coerceAtMost(192)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap.asImageBitmap()
    }

    private fun openSystemSettings() {
        val intent = Intent(Settings.ACTION_SETTINGS)
        runCatching { startActivity(intent) }
    }

    private fun openTvInputs() {
        val intent = Intent("android.settings.TV_INPUT")
        if (intent.resolveActivity(packageManager) == null) {
            intent.action = Settings.ACTION_SETTINGS
        }
        runCatching { startActivity(intent) }
    }

    private fun isWifiConnected(): Boolean {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }
}

@Composable
private fun LauncherScreen(
    apps: List<TvApp>,
    onLaunch: (String) -> Unit,
    onSettings: () -> Unit,
    onInputs: () -> Unit,
    wifiConnected: Boolean
) {
    var selectedName by remember { mutableStateOf("Выберите приложение") }
    val listState = rememberLazyListState()
    val firstAppFocus = remember { FocusRequester() }

    LaunchedEffect(apps.size) {
        if (apps.isNotEmpty()) {
            delay(250)
            runCatching { firstAppFocus.requestFocus() }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Background)
            .onKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.Back) {
                    true
                } else false
            }
    ) {
        // Subtle ambient accent; no blur or expensive shader effects.
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(2.dp)
                .background(Green.copy(alpha = 0.55f))
        )

        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 34.dp, end = 46.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TopAction(Icons.Rounded.Settings, "Настройки", onSettings)
            TopAction(Icons.Rounded.Tv, "Источники HDMI", onInputs)
            WifiStatus(wifiConnected)
        }

        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(horizontal = 54.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = selectedName.uppercase(),
                color = White,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 2.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(34.dp))

            if (apps.isEmpty()) {
                Text("Приложения не найдены", color = Muted, fontSize = 18.sp)
            } else {
                LazyRow(
                    state = listState,
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(22.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(apps, key = { it.packageName }) { app ->
                        AppTile(
                            app = app,
                            modifier = if (app == apps.first()) Modifier.focusRequester(firstAppFocus) else Modifier,
                            onFocused = { selectedName = app.label },
                            onClick = { onLaunch(app.packageName) }
                        )
                    }
                }
            }

            Spacer(Modifier.height(30.dp))
            Text(
                text = "NULL  /  ANDROID TV",
                color = Muted.copy(alpha = 0.65f),
                fontSize = 10.sp,
                letterSpacing = 3.sp
            )
        }

        Text(
            text = "NULL LAUNCHER",
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 46.dp, bottom = 30.dp),
            color = Muted.copy(alpha = 0.7f),
            fontSize = 11.sp,
            letterSpacing = 2.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun AppTile(
    app: TvApp,
    modifier: Modifier = Modifier,
    onFocused: () -> Unit,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.17f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 380f),
        label = "appFocusScale"
    )

    Column(
        modifier = modifier
            .width(112.dp)
            .scale(scale)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .onKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown &&
                    (event.key == Key.Enter || event.key == Key.DirectionCenter)
                ) {
                    onClick()
                    true
                } else false
            }
            .focusable()
            .background(
                color = if (focused) Surface else Color.Transparent,
                shape = RoundedCornerShape(22.dp)
            )
            .then(
                if (focused) Modifier.border(2.dp, Green, RoundedCornerShape(22.dp))
                else Modifier
            )
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Image(
            bitmap = app.icon,
            contentDescription = app.label,
            modifier = Modifier.size(78.dp)
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = app.label,
            color = if (focused) White else Muted,
            fontSize = 12.sp,
            fontWeight = if (focused) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TopAction(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.12f else 1f,
        animationSpec = spring(stiffness = 420f),
        label = "topActionScale"
    )
    Box(
        modifier = Modifier
            .size(48.dp)
            .scale(scale)
            .onFocusChanged { focused = it.isFocused }
            .onKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown &&
                    (event.key == Key.Enter || event.key == Key.DirectionCenter)
                ) {
                    onClick()
                    true
                } else false
            }
            .focusable()
            .background(if (focused) Surface else Color.Transparent, CircleShape)
            .then(if (focused) Modifier.border(1.5.dp, Green, CircleShape) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            tint = if (focused) Green else Muted,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun WifiStatus(connected: Boolean) {
    Row(
        modifier = Modifier
            .background(Surface.copy(alpha = 0.75f), RoundedCornerShape(50))
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = if (connected) Icons.Rounded.Wifi else Icons.Rounded.WifiOff,
            contentDescription = if (connected) "Wi-Fi подключён" else "Wi-Fi отключён",
            tint = if (connected) Green else Muted,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = if (connected) "ONLINE" else "OFFLINE",
            color = if (connected) Green else Muted,
            fontSize = 10.sp,
            letterSpacing = 1.2.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}
