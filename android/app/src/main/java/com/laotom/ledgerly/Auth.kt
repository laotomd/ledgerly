package com.laotom.ledgerly

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private enum class AuthPage { LOGIN, REGISTER, FORGOT }

val TERMS_TEXT = """Ledgerly 报销可视化用户协议

1. 本服务用于记录、统计和导出个人或团队的报销凭证与金额。您应确保录入内容真实、合法，并对自己账号下的全部操作负责。
2. 请妥善保管账号与密码；因您保管不当造成的损失由您自行承担。发现账号异常时请及时修改密码并联系管理员。
3. 您上传的截图、发票等凭证仅用于报销记录展示与导出，未经您同意不会用于其他用途。
4. 不得利用本服务从事违法违规活动，不得干扰服务正常运行或尝试未授权访问他人数据。
5. 服务可能因维护、升级等原因暂时中断，我们会尽量提前通知。因不可抗力造成的数据损失，我们将在合理范围内协助恢复。
6. 继续使用本服务即表示您同意本协议。协议如有更新，将在应用内提示。"""

val PRIVACY_TEXT = """Ledgerly 报销可视化隐私政策

1. 我们收集的信息：注册邮箱、显示名、您录入的报销记录（日期、类别、金额、说明）及上传的凭证图片。
2. 使用目的：账号登录与安全验证、报销统计展示、文件导出，以及必要的服务维护。
3. 验证码邮件通过邮件服务商 Resend 发送，仅用于注册与找回密码验证。
4. 我们不会出售您的个人信息。除提供服务所必需（如邮件发送）外，不会向第三方共享您的数据。
5. 数据存储于服务提供方服务器，并采取访问控制与备份措施。您可以联系管理员导出或删除您的账号数据。
6. 如对隐私有疑问，请联系管理员。继续使用即表示您同意本政策。"""

@Composable
fun AuthScreen(onLogin: (User) -> Unit) {
    var page by remember { mutableStateOf(AuthPage.LOGIN) }
    AnimatedContent(
        targetState = page,
        transitionSpec = {
            (scaleIn(initialScale = 0.94f, animationSpec = tween(350)) + fadeIn(tween(350))) togetherWith
                (scaleOut(targetScale = 0.94f, animationSpec = tween(350)) + fadeOut(tween(350)))
        },
        label = "authPage"
    ) { p ->
        when (p) {
            AuthPage.LOGIN -> LoginPage(onLogin, { page = AuthPage.REGISTER }, { page = AuthPage.FORGOT })
            AuthPage.REGISTER -> RegisterPage(onLogin) { page = AuthPage.LOGIN }
            AuthPage.FORGOT -> ForgotPage { page = AuthPage.LOGIN }
        }
    }
}

@Composable
private fun AuthHeader(title: String) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(104.dp).shadow(10.dp, CircleShape)
                .clip(CircleShape).background(Color.White),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painterResource(R.drawable.ic_logo), contentDescription = "Ledgerly",
                modifier = Modifier.size(64.dp).clip(RoundedCornerShape(18.dp))
            )
        }
        Spacer(Modifier.height(20.dp))
        Text(title, fontSize = 25.sp, fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp, color = Ink)
    }
}

@Composable
private fun PillField(
    value: String, onValue: (String) -> Unit, placeholder: String,
    icon: @Composable () -> Unit,
    keyboardType: KeyboardType = KeyboardType.Text,
    password: Boolean = false,
    trailing: @Composable (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var visible by remember { mutableStateOf(false) }
    TextField(
        value = value, onValueChange = onValue, singleLine = true,
        placeholder = { Text(placeholder, color = Muted) },
        leadingIcon = icon,
        trailingIcon = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (password) {
                    IconButton(onClick = { visible = !visible }) {
                        Icon(
                            if (visible) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                            contentDescription = if (visible) "隐藏密码" else "显示密码", tint = Muted
                        )
                    }
                }
                trailing?.invoke()
            }
        },
        visualTransformation = if (password && !visible) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else keyboardType),
        shape = RoundedCornerShape(999.dp),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.White, unfocusedContainerColor = Color.White,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent
        ),
        modifier = modifier.fillMaxWidth().height(56.dp)
    )
}

@Composable
private fun PrimaryButton(text: String, busy: Boolean, enabled: Boolean, shake: Animatable<Float, *>, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val btnScale by animateFloatAsState(if (pressed) 0.96f else 1f, tween(120), label = "btnPress")
    Button(
        onClick = onClick, enabled = enabled && !busy, interactionSource = interaction,
        modifier = Modifier.fillMaxWidth().height(54.dp)
            .offset { IntOffset(shake.value.roundToInt(), 0) }.scale(btnScale),
        shape = RoundedCornerShape(999.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Accent, disabledContainerColor = Accent.copy(alpha = 0.45f))
    ) {
        if (busy) {
            CircularProgressIndicator(Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
        }
        Text(if (busy) "处理中…" else text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun AgreementRow(agreed: Boolean, onAgreed: (Boolean) -> Unit) {
    var dialog by remember { mutableStateOf<String?>(null) }
    Row(
        Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Checkbox(
            checked = agreed, onCheckedChange = onAgreed,
            colors = CheckboxDefaults.colors(checkedColor = Accent)
        )
        Text("阅读并同意", color = Muted, fontSize = 13.sp)
        Text("《用户协议》", color = Accent, fontSize = 13.sp,
            modifier = Modifier.clickable { dialog = TERMS_TEXT })
        Text("和", color = Muted, fontSize = 13.sp)
        Text("《隐私政策》", color = Accent, fontSize = 13.sp,
            modifier = Modifier.clickable { dialog = PRIVACY_TEXT })
    }
    dialog?.let { text ->
        AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(text.lineSequence().first(), fontWeight = FontWeight.Bold, color = Ink) },
            text = {
                Text(
                    text.substringAfter("\n").trim(), color = Ink, fontSize = 14.sp,
                    modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())
                )
            },
            confirmButton = {
                TextButton(onClick = { dialog = null }) { Text("知道了", color = Accent) }
            },
            shape = RoundedCornerShape(20.dp), containerColor = Color.White
        )
    }
}

private suspend fun shakeAnim(shake: Animatable<Float, *>) {
    shake.animateTo(0f, keyframes {
        durationMillis = 420
        0f at 0; -14f at 60; 12f at 130; -9f at 200; 7f at 270; -4f at 340; 0f at 420
    })
}

@Composable
private fun LoginPage(onLogin: (User) -> Unit, goRegister: () -> Unit, goForgot: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var user by remember { mutableStateOf("") }
    var pw by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var agreed by remember { mutableStateOf(false) }
    val shake = remember { Animatable(0f) }
    Column(
        Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 30.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        AuthHeader("欢迎使用 Ledgerly")
        Spacer(Modifier.height(34.dp))
        PillField(user, { user = it }, "请输入账号 / 邮箱",
            icon = { Icon(Icons.Filled.Person, null, tint = Muted) })
        Spacer(Modifier.height(14.dp))
        PillField(pw, { pw = it }, "请输入密码", password = true,
            icon = { Icon(Icons.Filled.Lock, null, tint = Muted) },
            trailing = {
                Text("忘记？", color = Muted, fontSize = 14.sp,
                    modifier = Modifier.padding(end = 14.dp).clickable { goForgot() })
            })
        if (err.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text(err, color = Color(0xFFB85C5C), fontSize = 14.sp)
        }
        Spacer(Modifier.height(22.dp))
        PrimaryButton("登录", busy, user.isNotBlank() && pw.isNotEmpty(), shake) {
            if (!agreed) {
                Toast.makeText(ctx, "请先阅读并同意《用户协议》和《隐私政策》", Toast.LENGTH_SHORT).show()
                scope.launch { shakeAnim(shake) }
                return@PrimaryButton
            }
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            busy = true; err = ""
            scope.launch {
                try {
                    val u = Api.login(user.trim(), pw)
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLogin(u)
                } catch (e: Exception) {
                    err = e.message ?: "登录失败"
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    shakeAnim(shake)
                }
                busy = false
            }
        }
        Spacer(Modifier.height(18.dp))
        Text("注册账号", color = Muted, fontSize = 15.sp,
            modifier = Modifier.align(Alignment.CenterHorizontally).clickable { goRegister() }
                .padding(8.dp))
        Spacer(Modifier.height(26.dp))
        AgreementRow(agreed) { agreed = it }
    }
}

@Composable
private fun CodeField(email: String, code: String, onCode: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var countdown by remember { mutableStateOf(0) }
    var sending by remember { mutableStateOf(false) }
    LaunchedEffect(countdown) {
        if (countdown > 0) { delay(1000); countdown-- }
    }
    PillField(code, { onCode(it.filter { c -> c.isDigit() }.take(6)) }, "请输入验证码",
        icon = { Icon(Icons.Filled.Email, null, tint = Muted) },
        keyboardType = KeyboardType.Number,
        trailing = {
            Text(
                when {
                    sending -> "发送中…"
                    countdown > 0 -> "${countdown}s 后重发"
                    else -> "获取验证码"
                },
                color = if (countdown > 0 || sending) Muted else Accent, fontSize = 14.sp,
                modifier = Modifier.padding(end = 16.dp).clickable(enabled = countdown == 0 && !sending) {
                    if (!email.contains("@")) {
                        Toast.makeText(ctx, "请先填写正确的邮箱", Toast.LENGTH_SHORT).show()
                    } else {
                        sending = true
                        scope.launch {
                            try {
                                Api.sendCode(email.trim())
                                countdown = 60
                                Toast.makeText(ctx, "验证码已发送到邮箱", Toast.LENGTH_SHORT).show()
                            } catch (e: Exception) {
                                Toast.makeText(ctx, e.message ?: "发送失败", Toast.LENGTH_LONG).show()
                            }
                            sending = false
                        }
                    }
                }
            )
        })
}

@Composable
private fun RegisterPage(onLogin: (User) -> Unit, goLogin: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var email by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var pw by remember { mutableStateOf("") }
    var pw2 by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var agreed by remember { mutableStateOf(false) }
    val shake = remember { Animatable(0f) }
    Column(
        Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 30.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        AuthHeader("注册 Ledgerly 账号")
        Spacer(Modifier.height(30.dp))
        PillField(email, { email = it }, "请输入邮箱", keyboardType = KeyboardType.Email,
            icon = { Icon(Icons.Filled.Email, null, tint = Muted) })
        Spacer(Modifier.height(14.dp))
        CodeField(email, code) { code = it }
        Spacer(Modifier.height(14.dp))
        PillField(name, { name = it }, "显示名（可选）",
            icon = { Icon(Icons.Filled.Person, null, tint = Muted) })
        Spacer(Modifier.height(14.dp))
        PillField(pw, { pw = it }, "设置密码（至少 8 位）", password = true,
            icon = { Icon(Icons.Filled.Lock, null, tint = Muted) })
        Spacer(Modifier.height(14.dp))
        PillField(pw2, { pw2 = it }, "确认密码", password = true,
            icon = { Icon(Icons.Filled.Lock, null, tint = Muted) })
        if (err.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text(err, color = Color(0xFFB85C5C), fontSize = 14.sp)
        }
        Spacer(Modifier.height(22.dp))
        PrimaryButton("注册", busy, email.contains("@") && code.length == 6 && pw.length >= 8, shake) {
            if (!agreed) {
                Toast.makeText(ctx, "请先阅读并同意《用户协议》和《隐私政策》", Toast.LENGTH_SHORT).show()
                scope.launch { shakeAnim(shake) }
                return@PrimaryButton
            }
            if (pw != pw2) {
                err = "两次输入的密码不一致"
                scope.launch { shakeAnim(shake) }
                return@PrimaryButton
            }
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            busy = true; err = ""
            scope.launch {
                try {
                    val u = Api.register(email.trim(), code, pw, name.trim())
                    Toast.makeText(ctx, "注册成功", Toast.LENGTH_SHORT).show()
                    onLogin(u)
                } catch (e: Exception) {
                    err = e.message ?: "注册失败"
                    shakeAnim(shake)
                }
                busy = false
            }
        }
        Spacer(Modifier.height(18.dp))
        Text("已有账号？去登录", color = Muted, fontSize = 15.sp,
            modifier = Modifier.align(Alignment.CenterHorizontally).clickable { goLogin() }
                .padding(8.dp))
        Spacer(Modifier.height(20.dp))
        AgreementRow(agreed) { agreed = it }
    }
}

@Composable
private fun ForgotPage(goLogin: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var pw by remember { mutableStateOf("") }
    var pw2 by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val shake = remember { Animatable(0f) }
    Column(
        Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 30.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        AuthHeader("找回密码")
        Spacer(Modifier.height(30.dp))
        PillField(email, { email = it }, "请输入注册邮箱", keyboardType = KeyboardType.Email,
            icon = { Icon(Icons.Filled.Email, null, tint = Muted) })
        Spacer(Modifier.height(14.dp))
        CodeField(email, code) { code = it }
        Spacer(Modifier.height(14.dp))
        PillField(pw, { pw = it }, "设置新密码（至少 8 位）", password = true,
            icon = { Icon(Icons.Filled.Lock, null, tint = Muted) })
        Spacer(Modifier.height(14.dp))
        PillField(pw2, { pw2 = it }, "确认新密码", password = true,
            icon = { Icon(Icons.Filled.Lock, null, tint = Muted) })
        if (err.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text(err, color = Color(0xFFB85C5C), fontSize = 14.sp)
        }
        Spacer(Modifier.height(22.dp))
        PrimaryButton("重置密码", busy, email.contains("@") && code.length == 6 && pw.length >= 8, shake) {
            if (pw != pw2) {
                err = "两次输入的密码不一致"
                scope.launch { shakeAnim(shake) }
                return@PrimaryButton
            }
            busy = true; err = ""
            scope.launch {
                try {
                    Api.resetPassword(email.trim(), code, pw)
                    Toast.makeText(ctx, "密码已重置，请登录", Toast.LENGTH_LONG).show()
                    goLogin()
                } catch (e: Exception) {
                    err = e.message ?: "重置失败"
                    shakeAnim(shake)
                }
                busy = false
            }
        }
        Spacer(Modifier.height(18.dp))
        Text("返回登录", color = Muted, fontSize = 15.sp,
            modifier = Modifier.align(Alignment.CenterHorizontally).clickable { goLogin() }
                .padding(8.dp))
    }
}
