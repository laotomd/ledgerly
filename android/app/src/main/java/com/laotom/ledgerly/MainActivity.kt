package com.laotom.ledgerly

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.content.Intent
import android.net.Uri as AndroidUri
import android.os.Bundle
import android.provider.Settings
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.compose.ui.platform.LocalView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.togetherWith
import androidx.compose.animation.Crossfade
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import kotlin.math.roundToInt
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.math.max

val Bg = Color(0xFFF4F1EA)
val CardBg = Color.White
val Ink = Color(0xFF262624)
val Muted = Color(0xFF7B7A73)
val Accent = Color(0xFFD97757)
val BorderC = Color(0xFFD6D3C7)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Edge-to-edge: splash orange fills behind status/navigation bars too.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        Api.init(this)
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Accent, onPrimary = Color.White, background = Bg,
                    surface = CardBg, onSurface = Ink, onBackground = Ink
                )
            ) { App() }
        }
    }
}

@Composable
fun App() {
    val ctx = LocalContext.current
    var me by remember { mutableStateOf<User?>(null) }
    var checking by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        val start = System.currentTimeMillis()
        me = try { Api.me() } catch (e: Exception) { null }
        val elapsed = System.currentTimeMillis() - start
        if (elapsed < 600) delay(600 - elapsed)
        checking = false
    }
    val view = LocalView.current
    SideEffect {
        val window = (view.context as ComponentActivity).window
        val controller = WindowCompat.getInsetsController(window, view)
        // Splash (orange): light icons. Main UI (beige): dark icons.
        controller.isAppearanceLightStatusBars = !checking
        controller.isAppearanceLightNavigationBars = !checking
    }
    Crossfade(targetState = checking, animationSpec = tween(450), label = "splash") { isChecking ->
        if (isChecking) {
            SplashScreen()
        } else {
            Box(Modifier.fillMaxSize().background(Bg)) {
                // Login <-> home: outgoing scales down + fades, incoming scales up + fades.
                // targetState carries the User itself (not a Boolean + me!!):
                // during the exit animation AnimatedContent keeps the outgoing
                // HomeScreen composed; if it read the outer `me` after logout
                // set it to null, me!! would NPE and crash. With the user as
                // targetState, the outgoing content keeps its captured user.
                AnimatedContent(
                    targetState = me,
                    contentKey = { it == null },
                    transitionSpec = {
                        (scaleIn(initialScale = 0.92f, animationSpec = tween(400)) +
                            fadeIn(animationSpec = tween(400))) togetherWith
                            (scaleOut(targetScale = 0.92f, animationSpec = tween(400)) +
                                fadeOut(animationSpec = tween(400)))
                    },
                    label = "auth"
                ) { user ->
                    if (user == null) AuthScreen { me = it }
                    else HomeScreen(user, onLogout = { me = null })
                }
            }
        }
    }
}

@Composable
fun SplashScreen() {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val scale by animateFloatAsState(if (shown) 1f else 0.88f, tween(500, easing = FastOutSlowInEasing), label = "splashScale")
    val alpha by animateFloatAsState(if (shown) 1f else 0f, tween(500), label = "splashAlpha")
    Column(
        Modifier.fillMaxSize().background(Accent),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Image(painterResource(R.drawable.ic_splash), contentDescription = "Ledgerly",
            modifier = Modifier.size(132.dp).scale(scale).alpha(alpha))
        Spacer(Modifier.height(14.dp))
        Text("Ledgerly", fontSize = 34.sp, fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.SemiBold, letterSpacing = 1.5.sp, color = Color.White,
            modifier = Modifier.alpha(alpha))
        Spacer(Modifier.height(12.dp))
        Box(Modifier.width(30.dp).height(1.dp)
            .background(Color.White.copy(alpha = 0.55f)).alpha(alpha))
        Spacer(Modifier.height(12.dp))
        Text("报销可视化", fontSize = 14.sp, fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Light, letterSpacing = 10.sp,
            color = Color.White.copy(alpha = 0.92f),
            modifier = Modifier.alpha(alpha).offset(x = 5.dp))
    }
}

// ---------------- 图片加载缓存 ----------------
object ImgCache {
    val map = mutableMapOf<String, Bitmap>()
}

@Composable
fun NetImage(path: String, modifier: Modifier, contentScale: ContentScale = ContentScale.Crop) {
    var bmp by remember(path) { mutableStateOf(ImgCache.map[path]) }
    LaunchedEffect(path) {
        if (bmp == null) {
            bmp = Api.image(path)?.also { ImgCache.map[path] = it }
        }
    }
    if (bmp != null) Image(bmp!!.asImageBitmap(), null, modifier, contentScale = contentScale)
    else Box(modifier.background(Color(0xFFEFEBE0)))
}

// ---------------- 主页 ----------------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(me: User, onLogout: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var records by remember { mutableStateOf<List<Record>>(emptyList()) }
    var users by remember { mutableStateOf<List<User>>(emptyList()) }
    var scopeSel by remember { mutableStateOf("me") }
    var month by remember { mutableStateOf("all") }
    var loading by remember { mutableStateOf(true) }
    var showAdd by remember { mutableStateOf(false) }
    var editRec by remember { mutableStateOf<Record?>(null) }
    var delRec by remember { mutableStateOf<Record?>(null) }
    var viewer by remember { mutableStateOf<Pair<Record, Int>?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var exportMenuOpen by remember { mutableStateOf(false) }
    var showPw by remember { mutableStateOf(false) }
    var showName by remember { mutableStateOf(false) }
    var myName by remember { mutableStateOf(me.displayName) }
    var cropBmp by remember { mutableStateOf<Bitmap?>(null) }
    var exporting by remember { mutableStateOf(false) }
    var updateInfo by remember { mutableStateOf<UpdateInfo?>(null) }
    var dlProgress by remember { mutableStateOf<Float?>(null) }
    val curVersion = remember {
        try {
            val pi = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
            @Suppress("DEPRECATION") (pi.longVersionCode.toInt() to (pi.versionName ?: ""))
        } catch (e: Exception) { 0 to "" }
    }
    fun checkUpdate(manual: Boolean) {
        scope.launch {
            try {
                val info = Api.appVersion()
                ctx.getSharedPreferences("update", android.content.Context.MODE_PRIVATE)
                    .edit().putLong("lastCheck", System.currentTimeMillis()).apply()
                if (info.versionCode > curVersion.first) updateInfo = info
                else if (manual) Toast.makeText(ctx, "已是最新版本", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                if (manual) Toast.makeText(ctx, "检查更新失败：${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }
    LaunchedEffect(Unit) {
        val last = ctx.getSharedPreferences("update", android.content.Context.MODE_PRIVATE)
            .getLong("lastCheck", 0)
        if (System.currentTimeMillis() - last > 6 * 3600 * 1000) checkUpdate(false)
    }
    var hasAvatar by remember { mutableStateOf(me.hasAvatar) }
    var avatarVer by remember { mutableStateOf(0L) }
    val avatarPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) scope.launch {
            try {
                cropBmp = withContext(Dispatchers.IO) { loadBitmap(ctx, uri)?.scaled(1600) }
                    ?: throw Exception("图片无法读取")
            } catch (e: Exception) {
                Toast.makeText(ctx, "图片无法读取：${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    suspend fun reload() {
        try {
            if (me.isAdmin && users.isEmpty()) users = Api.users()
            records = Api.records(scopeSel)
        } catch (e: Exception) {
            Toast.makeText(ctx, e.message ?: "加载失败", Toast.LENGTH_SHORT).show()
        }
        loading = false
    }
    LaunchedEffect(scopeSel) { loading = true; reload() }

    val months = remember(records) { records.map { it.date.take(7) }.distinct().sortedDescending() }
    val list = remember(records, month) {
        records.filter { month == "all" || it.date.startsWith(month) }.sortedBy { it.date }
    }
    val total = list.sumOf { it.amount }
    val byCat = remember(list) {
        list.groupBy { it.cat }.mapValues { e -> e.value.sumOf { it.amount } }
            .entries.sortedByDescending { it.value }
    }
    val scopeLabel = when (scopeSel) {
        "me" -> myName; "all" -> "全部员工"
        else -> users.firstOrNull { it.id.toString() == scopeSel }?.displayName ?: "员工"
    }
    val title = "报销汇总 · $scopeLabel · ${if (month == "all") "全部月份" else month}"
    val readOnly = scopeSel != "me"

    Scaffold(
        containerColor = Bg,
        floatingActionButton = {
            if (!readOnly) FloatingActionButton(
                onClick = { showAdd = true }, containerColor = Ink, contentColor = Color.White,
                shape = CircleShape, modifier = Modifier.size(58.dp)
            ) { Icon(Icons.Filled.Add, "添加记录", Modifier.size(30.dp)) }
        }
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad).padding(horizontal = 14.dp),
            contentPadding = PaddingValues(bottom = 110.dp)
        ) {
            item {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(painterResource(R.drawable.ic_logo), contentDescription = "Ledgerly",
                        modifier = Modifier.size(34.dp).clip(RoundedCornerShape(9.dp)))
                    Spacer(Modifier.width(10.dp))
                    Text("Ledgerly", fontSize = 21.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold, letterSpacing = 0.5.sp, color = Ink)
                    Spacer(Modifier.weight(1f))
                    Box {
                        Row(
                            Modifier.clip(RoundedCornerShape(999.dp))
                                .background(Color.White)
                                .border(1.dp, BorderC, RoundedCornerShape(999.dp))
                                .clickable { if (!exporting) exportMenuOpen = true }
                                .padding(horizontal = 13.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (exporting) CircularProgressIndicator(
                                Modifier.size(16.dp), color = Accent, strokeWidth = 2.dp)
                            else Icon(Icons.Filled.Download, "导出", tint = Ink,
                                modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(if (exporting) "导出中" else "导出", fontSize = 14.sp,
                                color = Ink, fontWeight = FontWeight.Medium)
                        }
                        DropdownMenu(
                            exportMenuOpen, onDismissRequest = { exportMenuOpen = false },
                            modifier = Modifier.width(208.dp)
                                .border(1.dp, BorderC.copy(alpha = 0.6f), RoundedCornerShape(16.dp)),
                            shape = RoundedCornerShape(16.dp),
                            containerColor = CardBg,
                            tonalElevation = 0.dp,
                            shadowElevation = 8.dp
                        ) {
                            Text("导出格式", fontSize = 12.sp, color = Muted,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
                            listOf(
                                "pdf" to "PDF 文档", "docx" to "Word 文档",
                                "xlsx" to "Excel 表格", "csv" to "CSV 表格",
                                "png" to "图片 PNG"
                            ).forEach { (fmt, label) ->
                                Row(
                                    Modifier.fillMaxWidth().clickable {
                                        exportMenuOpen = false
                                        exporting = true
                                        scope.launch {
                                            try { Exporter.export(ctx, fmt, title, list) }
                                            catch (e: Exception) {
                                                Toast.makeText(ctx, "导出失败：${e.message}",
                                                    Toast.LENGTH_SHORT).show()
                                            }
                                            exporting = false
                                        }
                                    }.padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Filled.Download, null,
                                        Modifier.size(17.dp), tint = Accent)
                                    Spacer(Modifier.width(10.dp))
                                    Text(label, fontSize = 15.sp, color = Ink)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Box {
                        Box(
                            Modifier.size(36.dp).clip(CircleShape).background(Accent)
                                .clickable { menuOpen = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(myName.take(1), color = Color.White, fontWeight = FontWeight.Bold)
                            if (hasAvatar) NetImage(
                                "/api/avatar/${me.id}?v=$avatarVer",
                                Modifier.matchParentSize().clip(CircleShape)
                            )
                        }
                        DropdownMenu(
                            menuOpen, onDismissRequest = { menuOpen = false },
                            modifier = Modifier
                                .width(252.dp)
                                .border(1.dp, BorderC.copy(alpha = 0.6f), RoundedCornerShape(16.dp)),
                            shape = RoundedCornerShape(16.dp),
                            containerColor = CardBg,
                            tonalElevation = 0.dp,
                            shadowElevation = 8.dp
                        ) {
                            Row(
                                Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    Modifier.size(40.dp).clip(CircleShape).background(Accent),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(myName.take(1), color = Color.White,
                                        fontWeight = FontWeight.Bold, fontSize = 17.sp)
                                    if (hasAvatar) NetImage(
                                        "/api/avatar/${me.id}?v=$avatarVer",
                                        Modifier.matchParentSize().clip(CircleShape)
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(myName, fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold, color = Ink)
                                    Text("@${me.username}", fontSize = 12.sp, color = Muted)
                                }
                            }
                            HorizontalDivider(color = BorderC.copy(alpha = 0.5f),
                                modifier = Modifier.padding(horizontal = 16.dp))
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    menuOpen = false
                                    avatarPicker.launch(PickVisualMediaRequest(
                                        ActivityResultContracts.PickVisualMedia.ImageOnly))
                                }.padding(horizontal = 16.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.AccountCircle, null, Modifier.size(18.dp), tint = Ink)
                                Spacer(Modifier.width(10.dp))
                                Text("更换头像", fontSize = 15.sp, color = Ink, maxLines = 1, softWrap = false)
                            }
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    menuOpen = false
                                    showName = true
                                }.padding(horizontal = 16.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.Edit, null, Modifier.size(18.dp), tint = Ink)
                                Spacer(Modifier.width(10.dp))
                                Text("用户名设置", fontSize = 15.sp, color = Ink, maxLines = 1, softWrap = false)
                            }
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    menuOpen = false
                                    showPw = true
                                }.padding(horizontal = 16.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.Lock, null, Modifier.size(18.dp), tint = Ink)
                                Spacer(Modifier.width(10.dp))
                                Text("修改密码", fontSize = 15.sp, color = Ink, maxLines = 1, softWrap = false)
                            }
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    menuOpen = false
                                    checkUpdate(true)
                                }.padding(horizontal = 16.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.Download, null, Modifier.size(18.dp), tint = Ink)
                                Spacer(Modifier.width(10.dp))
                                Text("系统版本", fontSize = 15.sp, color = Ink, maxLines = 1, softWrap = false)
                                Spacer(Modifier.width(6.dp))
                                Text("v${curVersion.second}", fontSize = 13.sp, color = Muted, maxLines = 1, softWrap = false)
                                Spacer(Modifier.weight(1f))
                                Text("检查更新 ›", fontSize = 13.sp, color = Accent, maxLines = 1, softWrap = false)
                            }
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    menuOpen = false
                                    scope.launch { Api.logout(); onLogout() }
                                }.padding(horizontal = 16.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.Logout, null, Modifier.size(18.dp), tint = Accent)
                                Spacer(Modifier.width(10.dp))
                                Text("退出登录", fontSize = 15.sp, color = Accent, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
                // 筛选行：月份 + (管理员)范围
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ChipSel("全部月份", month == "all") { month = "all" }
                    months.forEach { m -> ChipSel(m, month == m) { month = m } }
                }
                if (me.isAdmin) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ChipSel("我的报销", scopeSel == "me") { scopeSel = "me" }
                        ChipSel("全部员工", scopeSel == "all") { scopeSel = "all" }
                        users.filter { it.id != me.id }.forEach { u ->
                            ChipSel(u.displayName, scopeSel == u.id.toString()) { scopeSel = u.id.toString() }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                // 汇总卡
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = CardBg),
                    elevation = CardDefaults.cardElevation(1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(18.dp)) {
                        Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
                        Spacer(Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Kpi("总金额", fmtMoney(total), Accent, Modifier.weight(1f))
                            Kpi("笔数", "${list.size}", Ink, Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Kpi("单笔均值", fmtMoney(if (list.isEmpty()) 0.0 else total / list.size), Ink, Modifier.weight(1f))
                            Kpi("最大类别", byCat.firstOrNull()?.key ?: "-", Ink, Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(18.dp))
                        Text("类别占比", color = Muted, fontSize = 13.sp)
                        if (byCat.isEmpty() || total <= 0) {
                            Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                                Text("暂无数据", color = Muted)
                            }
                        } else {
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Doughnut(byCat.map { it.key to it.value }, total, Modifier.size(168.dp))
                                Spacer(Modifier.width(18.dp))
                                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                    byCat.forEach { (cat, v) ->
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(Modifier.size(9.dp).clip(CircleShape)
                                                .background(CAT_COLORS[cat] ?: Muted))
                                            Spacer(Modifier.width(7.dp))
                                            Text(cat, fontSize = 13.sp, color = Ink)
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                "${fmtMoney(v)} · ${String.format("%.0f%%", v / total * 100)}",
                                                fontSize = 12.sp, color = Muted
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("支出趋势", color = Muted, fontSize = 13.sp)
                        Spacer(Modifier.height(8.dp))
                        TrendBars(list, month)
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text("明细", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Ink)
                Spacer(Modifier.height(8.dp))
                if (loading) {
                    Box(Modifier.fillMaxWidth().padding(30.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Accent)
                    }
                } else if (list.isEmpty()) {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = CardBg),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("还没有报销记录", color = Ink, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(4.dp))
                            Text("点右下角 ＋ 上传截图或写一句描述", color = Muted, fontSize = 13.sp)
                        }
                    }
                }
            }
            items(list, key = { it.id }) { r ->
                AnimatedVisibility(true, enter = fadeIn(tween(250)) + slideInVertically(tween(250)) { it / 3 }) {
                    RecordCard(
                        r, readOnly, scopeSel == "all",
                        onThumb = { n -> viewer = r to n },
                        onEdit = { editRec = r },
                        onDelete = { delRec = r }
                    )
                }
                Spacer(Modifier.height(10.dp))
            }
            if (list.isNotEmpty()) item {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("合计 · ${list.size} 笔", fontWeight = FontWeight.Bold, color = Ink)
                    Text(fmtMoney(total), fontWeight = FontWeight.Bold, color = Accent, fontSize = 17.sp)
                }
            }
        }
    }

    if (showAdd) AddSheet(
        onDismiss = { showAdd = false },
        onDone = { showAdd = false; scope.launch { reload() } }
    )
    editRec?.let { r ->
        EditDialog(r, onDismiss = { editRec = null }) { updated ->
            editRec = null
            scope.launch {
                try { Api.updateRecord(updated); reload() }
                catch (e: Exception) { Toast.makeText(ctx, e.message, Toast.LENGTH_SHORT).show() }
            }
        }
    }
    delRec?.let { r ->
        AlertDialog(
            onDismissRequest = { delRec = null },
            containerColor = Color.White, shape = RoundedCornerShape(20.dp),
            title = { Text("删除这条记录？", fontWeight = FontWeight.Bold, color = Ink) },
            text = { Text("凭证图片也会一并删除，删了就找不回来了。", color = Muted) },
            confirmButton = {
                Button(
                    onClick = {
                        delRec = null
                        scope.launch {
                            try { Api.deleteRecord(r.id); reload() }
                            catch (e: Exception) { Toast.makeText(ctx, e.message, Toast.LENGTH_SHORT).show() }
                        }
                    },
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Accent)
                ) { Text("删除") }
            },
            dismissButton = {
                OutlinedButton(onClick = { delRec = null }, shape = RoundedCornerShape(999.dp)) {
                    Text("取消", color = Ink)
                }
            }
        )
    }
    if (showPw) ChangePasswordDialog(onDismiss = { showPw = false })
    if (showName) NameEditDialog(current = myName, onDismiss = { showName = false },
        onDone = { myName = it; showName = false })
    updateInfo?.let { info ->
        AlertDialog(
            onDismissRequest = { if (dlProgress == null && !info.mandatory) updateInfo = null },
            containerColor = CardBg, shape = RoundedCornerShape(20.dp),
            title = { Text("发现新版本 v${info.versionName}", fontWeight = FontWeight.Bold, color = Ink) },
            text = {
                Column {
                    if (info.notes.isNotEmpty()) Text(info.notes, color = Muted, fontSize = 14.sp)
                    dlProgress?.let { pr ->
                        Spacer(Modifier.height(14.dp))
                        LinearProgressIndicator(progress = { pr }, color = Accent,
                            trackColor = BorderC.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)))
                        Spacer(Modifier.height(6.dp))
                        Text("正在下载… ${(pr * 100).toInt()}%", color = Muted, fontSize = 13.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = dlProgress == null,
                    onClick = {
                        scope.launch {
                            try {
                                dlProgress = 0f
                                val dest = java.io.File(ctx.cacheDir, "update/Ledgerly.apk")
                                Api.downloadApk(info.apkUrl, dest) { dlProgress = it }
                                dlProgress = null; updateInfo = null
                                if (Build.VERSION.SDK_INT >= 26 && !ctx.packageManager.canRequestPackageInstalls()) {
                                    Toast.makeText(ctx, "请允许 Ledgerly 安装应用后，再点一次更新", Toast.LENGTH_LONG).show()
                                    ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                        AndroidUri.parse("package:" + ctx.packageName)))
                                } else {
                                    val uri = FileProvider.getUriForFile(ctx,
                                        "com.laotom.ledgerly.fileprovider", dest)
                                    ctx.startActivity(Intent(Intent.ACTION_VIEW).apply {
                                        setDataAndType(uri, "application/vnd.android.package-archive")
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                                    })
                                }
                            } catch (e: Exception) {
                                dlProgress = null
                                Toast.makeText(ctx, "更新失败：${e.message}", Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Accent),
                    shape = RoundedCornerShape(999.dp)
                ) { Text(if (dlProgress == null) "立即更新" else "下载中…") }
            },
            dismissButton = {
                if (!info.mandatory) OutlinedButton(
                    onClick = { updateInfo = null }, enabled = dlProgress == null,
                    shape = RoundedCornerShape(999.dp)
                ) { Text("稍后", color = Ink) }
            }
        )
    }
    cropBmp?.let { bmp ->
        AvatarCropDialog(
            bmp,
            onDismiss = { cropBmp = null },
            onConfirm = { jpeg ->
                cropBmp = null
                scope.launch {
                    try {
                        val updated = Api.uploadAvatar(jpeg)
                        hasAvatar = updated.hasAvatar
                        avatarVer = System.currentTimeMillis()
                        ImgCache.map.keys.removeAll { it.startsWith("/api/avatar/") }
                        Toast.makeText(ctx, "头像已更新", Toast.LENGTH_SHORT).show()
                    } catch (e: Exception) {
                        Toast.makeText(ctx, "头像上传失败：${e.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }
    viewer?.let { (r, n) -> ImageViewer(r, n) { viewer = null } }
}

@Composable
fun ChipSel(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(999.dp))
            .background(if (selected) Ink else Color.White)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(label, fontSize = 13.sp, color = if (selected) Color.White else Ink,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
    }
}

@Composable
fun Kpi(label: String, value: String, color: Color, modifier: Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).background(Color(0xFFF7F5EF)).padding(12.dp)
    ) {
        Text(label, fontSize = 12.sp, color = Muted)
        Spacer(Modifier.height(3.dp))
        Text(value, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = color,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun Doughnut(data: List<Pair<String, Double>>, total: Double, modifier: Modifier) {
    var anim by remember(data) { mutableStateOf(0f) }
    val progress by animateFloatAsState(anim, tween(700), label = "doughnut")
    LaunchedEffect(data) { anim = 1f }
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = size.minDimension * 0.17f
            val d = size.minDimension - stroke
            val topLeft = Offset((size.width - d) / 2, (size.height - d) / 2)
            var start = -90f
            for ((cat, v) in data) {
                val sweep = (v / total * 360).toFloat() * progress
                drawArc(
                    color = CAT_COLORS[cat] ?: Muted, startAngle = start + 1.2f,
                    sweepAngle = (sweep - 2.4f).coerceAtLeast(0.6f), useCenter = false,
                    topLeft = topLeft, size = Size(d, d), style = Stroke(width = stroke)
                )
                start += (v / total * 360).toFloat()
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(fmtMoney(total), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Ink)
            Text("总金额", fontSize = 11.sp, color = Muted)
        }
    }
}

@Composable
fun TrendBars(list: List<Record>, month: String) {
    val byKey = remember(list, month) {
        list.groupBy { if (month == "all") it.date.take(7) else it.date }
            .mapValues { e -> e.value.sumOf { it.amount } }.toSortedMap()
    }
    if (byKey.isEmpty()) {
        Box(Modifier.fillMaxWidth().height(70.dp), contentAlignment = Alignment.Center) {
            Text("暂无数据", color = Muted, fontSize = 13.sp)
        }
        return
    }
    val maxV = max(byKey.values.max(), 0.01)
    Row(
        Modifier.fillMaxWidth().height(130.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        byKey.entries.forEach { (k, v) ->
            Column(
                Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom
            ) {
                Text(trimNum(v), fontSize = 9.sp, color = Muted, maxLines = 1)
                Spacer(Modifier.height(3.dp))
                var anim by remember(k, v) { mutableStateOf(0f) }
                val h by animateFloatAsState(anim, tween(600), label = "bar")
                LaunchedEffect(k, v) { anim = 1f }
                Box(
                    Modifier.fillMaxWidth(0.72f)
                        .height((86 * (v / maxV) * h).dp.coerceAtLeast(3.dp))
                        .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                        .background(Accent)
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    if (month == "all") k.takeLast(2) + "月" else k.takeLast(2) + "日",
                    fontSize = 9.sp, color = Muted, maxLines = 1
                )
            }
        }
    }
}

@Composable
fun RecordCard(
    r: Record, readOnly: Boolean, showUser: Boolean,
    onThumb: (Int) -> Unit, onEdit: () -> Unit, onDelete: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = CardBg),
        elevation = CardDefaults.cardElevation(1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        (if (showUser && r.userName.isNotEmpty()) r.userName + " · " else "") + r.date,
                        fontSize = 13.sp, color = Muted
                    )
                    Spacer(Modifier.height(3.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(9.dp).clip(CircleShape).background(CAT_COLORS[r.cat] ?: Muted))
                        Spacer(Modifier.width(6.dp))
                        Text(r.cat, fontSize = 14.sp, color = Ink, fontWeight = FontWeight.Medium)
                        if (r.note.isNotEmpty()) {
                            Spacer(Modifier.width(8.dp))
                            Text(r.note, fontSize = 13.sp, color = Muted, maxLines = 2,
                                overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                Text(fmtMoney(r.amount), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink)
                if (!readOnly) {
                    IconButton(onClick = onEdit, Modifier.size(36.dp)) {
                        Icon(Icons.Filled.Edit, "编辑", tint = Muted, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onDelete, Modifier.size(36.dp)) {
                        Icon(Icons.Filled.Delete, "删除", tint = Muted, modifier = Modifier.size(18.dp))
                    }
                }
            }
            if (r.hasImage) {
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (n in 1..r.imgCount.coerceAtLeast(1)) {
                        NetImage(
                            "/api/records/${r.id}/thumb?n=$n",
                            Modifier.size(64.dp).clip(RoundedCornerShape(10.dp))
                                .clickable { onThumb(n) }
                        )
                    }
                }
            }
        }
    }
}

// ---------------- 添加记录 ----------------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddSheet(onDismiss: () -> Unit, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var desc by remember { mutableStateOf("") }
    var images by remember { mutableStateOf<List<Bitmap>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var ocrDone by remember { mutableStateOf(0) }      // 已识别张数
    var ocrCurrent by remember { mutableStateOf(-1) }  // 正在识别第几张
    var uploading by remember { mutableStateOf(false) }
    var progressTarget by remember { mutableStateOf(0f) }
    val progress by animateFloatAsState(
        targetValue = progressTarget,
        animationSpec = tween(if (uploading) 3500 else 450, easing = FastOutSlowInEasing),
        label = "addProgress"
    )
    val pulse = rememberInfiniteTransition(label = "pulse")
    val pulseAlpha by pulse.animateFloat(
        initialValue = 0.25f, targetValue = 0.65f,
        animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse), label = "pulseAlpha"
    )

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(4)
    ) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            val bmps = withContext(Dispatchers.IO) {
                uris.mapNotNull { loadBitmap(ctx, it) }
            }
            images = (images + bmps).take(4)
        }
    }
    var camUri by remember { mutableStateOf<Uri?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val u = camUri
        if (ok && u != null) scope.launch {
            val bmp = withContext(Dispatchers.IO) { loadBitmap(ctx, u) }
            if (bmp != null) images = (images + bmp).take(4)
        }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = Color.White, shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
            Text("添加记录", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
            Spacer(Modifier.height(6.dp))
            Text("同一批截图合并一行；发票认价税合计；导航截图按公里×1元",
                fontSize = 12.sp, color = Muted)
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                desc, { desc = it },
                placeholder = { Text("描述一下这笔花销，例如「昨天和客户吃饭 238元」") },
                modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
                shape = RoundedCornerShape(16.dp), enabled = !busy
            )
            if (images.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    images.forEachIndexed { i, bmp ->
                        val isCurrent = busy && i == ocrCurrent
                        val isDone = busy && i < ocrDone
                        Box {
                            Image(bmp.asImageBitmap(), null,
                                Modifier.size(72.dp).clip(RoundedCornerShape(12.dp))
                                    .then(if (isCurrent) Modifier.border(2.5.dp, Accent, RoundedCornerShape(12.dp)) else Modifier),
                                contentScale = ContentScale.Crop)
                            if (isCurrent) {
                                // 正在识别：呼吸遮罩 + 转圈
                                Box(
                                    Modifier.size(72.dp).clip(RoundedCornerShape(12.dp))
                                        .background(Color.White.copy(alpha = pulseAlpha)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(Modifier.size(22.dp),
                                        color = Accent, strokeWidth = 2.5.dp)
                                }
                            }
                            if (isDone) {
                                Box(
                                    Modifier.align(Alignment.BottomEnd).padding(4.dp)
                                        .size(20.dp).clip(CircleShape).background(Accent),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Filled.Check, "已识别", tint = Color.White,
                                        modifier = Modifier.size(13.dp))
                                }
                            }
                            if (!busy) Box(
                                Modifier.align(Alignment.TopEnd).size(22.dp).clip(CircleShape)
                                    .background(Ink).clickable {
                                        images = images.filterIndexed { j, _ -> j != i }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Filled.Close, "移除", tint = Color.White,
                                    modifier = Modifier.size(13.dp))
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = {
                        picker.launch(PickVisualMediaRequest(
                            ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    shape = RoundedCornerShape(999.dp), enabled = !busy
                ) {
                    Icon(Icons.Filled.PhotoLibrary, null, Modifier.size(17.dp), tint = Ink)
                    Spacer(Modifier.width(6.dp)); Text("上传截图", color = Ink)
                }
                OutlinedButton(
                    onClick = {
                        val dir = File(ctx.cacheDir, "camera").apply { mkdirs() }
                        val f = File(dir, "cam_${System.currentTimeMillis()}.jpg")
                        camUri = FileProvider.getUriForFile(
                            ctx, "com.laotom.ledgerly.fileprovider", f)
                        camera.launch(camUri!!)
                    },
                    shape = RoundedCornerShape(999.dp), enabled = !busy
                ) {
                    Icon(Icons.Filled.PhotoCamera, null, Modifier.size(17.dp), tint = Ink)
                    Spacer(Modifier.width(6.dp)); Text("拍照", color = Ink)
                }
            }
            AnimatedVisibility(visible = busy || status.isNotEmpty()) {
                Column {
                    Spacer(Modifier.height(12.dp))
                    if (busy) {
                        LinearProgressIndicator(
                            progress = { progress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(6.dp)
                                .clip(RoundedCornerShape(999.dp)),
                            color = Accent, trackColor = Bg
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    if (status.isNotEmpty())
                        Text(status, fontSize = 13.sp, color = Muted)
                }
            }
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = {
                    if (images.isEmpty() && desc.isBlank()) {
                        status = "请上传截图或填写描述"; return@Button
                    }
                    busy = true
                    ocrDone = 0; ocrCurrent = -1; uploading = false; progressTarget = 0.04f
                    scope.launch {
                        try {
                            val n = images.size
                            val steps = n + 1 // OCR 每张一步 + 上传一步
                            val texts = mutableListOf<String>()
                            images.forEachIndexed { i, bmp ->
                                ocrCurrent = i
                                status = "正在识别第 ${i + 1}/$n 张截图…"
                                progressTarget = (i + 0.6f) / steps
                                texts.add(try { ocrText(bmp) } catch (e: Exception) { "" })
                                ocrDone = i + 1
                                progressTarget = (i + 1f) / steps
                            }
                            ocrCurrent = -1
                            val p = parseBatch(desc.trim(), texts)
                            uploading = true
                            status = if (n > 0) "识别完成，正在上传…" else "正在保存…"
                            progressTarget = 0.96f // 上传期间缓慢爬升，不假装卡住
                            val payload = withContext(Dispatchers.Default) {
                                images.map { bmp ->
                                    bmp.scaled(1800).toJpeg(85) to bmp.scaled(500).toJpeg(60)
                                }
                            }
                            Api.addRecord(p.date, p.cat, p.amount, p.note, payload)
                            progressTarget = 1f
                            status = "完成 ✓"
                            delay(350)
                            Toast.makeText(ctx, "已添加，可在明细中修改", Toast.LENGTH_SHORT).show()
                            onDone()
                        } catch (e: Exception) {
                            status = "失败：${e.message}"
                            busy = false; uploading = false; ocrCurrent = -1
                        }
                    }
                },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Ink)
            ) {
                if (busy) {
                    CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    when {
                        !busy -> "识别并添加"
                        uploading -> "正在上传…"
                        ocrCurrent >= 0 -> "识别中 ${ocrCurrent + 1}/${images.size}…"
                        else -> "处理中…"
                    }, fontSize = 16.sp
                )
            }
        }
    }
}

fun loadBitmap(ctx: android.content.Context, uri: Uri): Bitmap? = try {
    if (Build.VERSION.SDK_INT >= 28) {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { d, _, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            d.isMutableRequired = false
        }
    } else {
        @Suppress("DEPRECATION")
        MediaStore.Images.Media.getBitmap(ctx.contentResolver, uri)
    }
} catch (e: Exception) {
    try {
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
    } catch (e2: Exception) { null }
}

suspend fun ocrText(bmp: Bitmap): String = suspendCancellableCoroutine { cont ->
    val recognizer = TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
    recognizer.process(InputImage.fromBitmap(bmp, 0))
        .addOnSuccessListener { result ->
            val raw = result.text
            // 与网页版一致：去掉中文之间的空格
            val cleaned = raw.replace(Regex("""(?<=[\u4e00-\u9fa5])\s+(?=[\u4e00-\u9fa5])"""), "")
            if (cont.isActive) cont.resume(cleaned)
        }
        .addOnFailureListener { e -> if (cont.isActive) cont.resume("") }
}

// ---------------- 编辑 ----------------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditDialog(r: Record, onDismiss: () -> Unit, onSave: (Record) -> Unit) {
    var date by remember { mutableStateOf(r.date) }
    var cat by remember { mutableStateOf(r.cat) }
    var amount by remember { mutableStateOf(trimNum(r.amount)) }
    var note by remember { mutableStateOf(r.note) }
    var showDate by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = Color.White,
        shape = RoundedCornerShape(20.dp),
        title = { Text("编辑记录", fontWeight = FontWeight.Bold, color = Ink) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = { showDate = true }, shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()) {
                    Text("日期：$date", color = Ink)
                }
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CAT_NAMES.forEach { c -> ChipSel(c, cat == c) { cat = c } }
                }
                OutlinedTextField(amount, { amount = it }, label = { Text("金额（元）") },
                    singleLine = true, shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth())
                OutlinedTextField(note, { note = it }, label = { Text("说明") },
                    shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(r.copy(date = date, cat = cat,
                        amount = amount.toDoubleOrNull() ?: 0.0, note = note))
                },
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Ink)
            ) { Text("保存") }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss, shape = RoundedCornerShape(999.dp)) {
                Text("取消", color = Ink)
            }
        }
    )
    if (showDate) {
        val init = try {
            java.time.LocalDate.parse(date).atStartOfDay(java.time.ZoneOffset.UTC)
                .toInstant().toEpochMilli()
        } catch (e: Exception) { System.currentTimeMillis() }
        val state = rememberDatePickerState(initialSelectedDateMillis = init)
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { ms ->
                        date = java.time.Instant.ofEpochMilli(ms)
                            .atZone(java.time.ZoneOffset.UTC).toLocalDate().toString()
                    }
                    showDate = false
                }) { Text("确定") }
            },
            dismissButton = {
                TextButton(onClick = { showDate = false }) { Text("取消") }
            }
        ) { DatePicker(state) }
    }
}

// ---------------- 图片查看 ----------------
@Composable
fun ImageViewer(r: Record, start: Int, onClose: () -> Unit) {
    val count = r.imgCount.coerceAtLeast(1)
    val pager = rememberPagerState(initialPage = (start - 1).coerceIn(0, count - 1)) { count }
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
                var scale by remember(page) { mutableStateOf(1f) }
                Box(
                    Modifier.fillMaxSize().pointerInput(page) {
                        detectTapGestures(onDoubleTap = { scale = if (scale > 1f) 1f else 2.2f })
                    },
                    contentAlignment = Alignment.Center
                ) {
                    NetImage(
                        "/api/records/${r.id}/image?n=${page + 1}",
                        Modifier.fillMaxSize().padding(vertical = 70.dp),
                        contentScale = if (scale > 1f) ContentScale.Crop else ContentScale.Fit
                    )
                }
            }
            Row(
                Modifier.align(Alignment.TopCenter).fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "凭证 ${pager.currentPage + 1} / $count",
                        color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp
                    )
                    Text(
                        "${r.date} · ${r.cat} · ${fmtMoney(r.amount)}" +
                            if (r.note.isNotEmpty()) " · ${r.note}" else "",
                        color = Color(0xFFCCCCCC), fontSize = 12.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Filled.Close, "关闭", tint = Color.White)
                }
            }
            if (count > 1) Row(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 26.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                repeat(count) { i ->
                    Box(
                        Modifier.size(if (i == pager.currentPage) 9.dp else 7.dp)
                            .clip(CircleShape)
                            .background(if (i == pager.currentPage) Accent else Color(0xFF666666))
                    )
                }
            }
        }
    }
}


// ---------------- 用户名设置 ----------------
@Composable
fun NameEditDialog(current: String, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(current) }
    var err by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = Color.White, shape = RoundedCornerShape(20.dp),
        title = { Text("用户名设置", fontWeight = FontWeight.Bold, color = Ink) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("用户名（1-30 个字符）") },
                    singleLine = true, shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth())
                Text("这是报销汇总和明细里显示的名字", fontSize = 12.sp, color = Muted)
                if (err.isNotEmpty()) Text(err, color = Color(0xFFB85C5C), fontSize = 13.sp)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = name.trim()
                    err = when {
                        trimmed.isEmpty() -> "用户名不能为空"
                        trimmed.length > 30 -> "用户名最多 30 个字符"
                        else -> ""
                    }
                    if (err.isNotEmpty()) return@Button
                    busy = true
                    scope.launch {
                        try {
                            val u = Api.updateProfile(trimmed)
                            Toast.makeText(ctx, "用户名已更新", Toast.LENGTH_SHORT).show()
                            onDone(u.displayName)
                        } catch (e: Exception) {
                            err = e.message ?: "保存失败"
                        }
                        busy = false
                    }
                },
                enabled = !busy, shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Accent)
            ) { Text(if (busy) "保存中…" else "保存") }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss, enabled = !busy, shape = RoundedCornerShape(999.dp)) {
                Text("取消", color = Ink)
            }
        }
    )
}

// ---------------- 修改密码 ----------------
@Composable
fun ChangePasswordDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var old by remember { mutableStateOf("") }
    var newPw by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = Color.White, shape = RoundedCornerShape(20.dp),
        title = { Text("修改密码", fontWeight = FontWeight.Bold, color = Ink) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(old, { old = it }, label = { Text("旧密码") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(newPw, { newPw = it }, label = { Text("新密码（至少 8 位）") },
                    singleLine = true, visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
                OutlinedTextField(confirm, { confirm = it }, label = { Text("确认新密码") },
                    singleLine = true, visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
                if (err.isNotEmpty()) Text(err, color = Color(0xFFB85C5C), fontSize = 13.sp)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    err = when {
                        old.isEmpty() -> "请输入旧密码"
                        newPw.length < 8 -> "新密码至少 8 位"
                        newPw != confirm -> "两次输入的新密码不一致"
                        else -> ""
                    }
                    if (err.isNotEmpty()) return@Button
                    busy = true
                    scope.launch {
                        try {
                            Api.changePassword(old, newPw)
                            Toast.makeText(ctx, "密码已修改", Toast.LENGTH_SHORT).show()
                            onDismiss()
                        } catch (e: Exception) {
                            err = e.message ?: "修改失败"
                        }
                        busy = false
                    }
                },
                enabled = !busy, shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Ink)
            ) { Text(if (busy) "修改中…" else "确认修改") }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss, enabled = !busy, shape = RoundedCornerShape(999.dp)) {
                Text("取消", color = Ink)
            }
        }
    )
}

// ---------------- 头像裁剪（双指缩放 + 拖动） ----------------
@Composable
fun AvatarCropDialog(bmp: Bitmap, onDismiss: () -> Unit, onConfirm: (ByteArray) -> Unit) {
    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val frameDp = 280.dp
    Dialog(onDismissRequest = onDismiss) {
        Card(shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White)) {
            Column(
                Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("调整头像", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Ink)
                Spacer(Modifier.height(4.dp))
                Text("双指缩放、拖动定位", fontSize = 12.sp, color = Muted)
                Spacer(Modifier.height(16.dp))
                Box(
                    Modifier.size(frameDp).clip(CircleShape).background(Bg)
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                scale = (scale * zoom).coerceIn(1f, 5f)
                                offset += pan
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bmp.asImageBitmap(), null,
                        Modifier.fillMaxSize()
                            .graphicsLayer(
                                scaleX = scale, scaleY = scale,
                                translationX = offset.x, translationY = offset.y
                            ),
                        contentScale = ContentScale.Crop
                    )
                }
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("缩放", fontSize = 13.sp, color = Muted)
                    Slider(
                        value = scale, onValueChange = { scale = it },
                        valueRange = 1f..5f, modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(thumbColor = Accent, activeTrackColor = Accent)
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onDismiss, shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.weight(1f)) { Text("取消", color = Ink) }
                    Button(
                        onClick = {
                            // 按当前缩放/位移从原图裁出方形区域
                            val side = minOf(bmp.width, bmp.height)
                            val cropSide = (side / scale).toInt().coerceIn(16, side)
                            // frame 内 Crop 显示：原图短边映射到 frame；offset 为 frame 像素
                            // 换算到原图坐标（近似，使用短边比例）
                            val ratio = side.toFloat() / 280f
                            val cx = bmp.width / 2f - offset.x * ratio / scale
                            val cy = bmp.height / 2f - offset.y * ratio / scale
                            val left = (cx - cropSide / 2f).toInt()
                                .coerceIn(0, (bmp.width - cropSide).coerceAtLeast(0))
                            val top = (cy - cropSide / 2f).toInt()
                                .coerceIn(0, (bmp.height - cropSide).coerceAtLeast(0))
                            val square = Bitmap.createBitmap(bmp, left, top, cropSide, cropSide)
                            onConfirm(square.scaled(256).toJpeg(88))
                        },
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Ink),
                        modifier = Modifier.weight(1f)
                    ) { Text("使用这张") }
                }
            }
        }
    }
}
