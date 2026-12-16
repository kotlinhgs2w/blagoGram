package dev.blagogram

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*

private val lilac = Color(0xFFA595FF)
private val muted = Color(0xFFB2AEC5)
private val tones = listOf(0xFF539EF5,0xFF46DA95,0xFF70CCFA,0xFFA58AFF,0xFFFF79CB,0xFFFF9055,0xFFFFCA54).map { Color(it) }

@Composable
private fun Next(text: String, enabled: Boolean, click: () -> Unit) {
    Button(onClick=click,enabled=enabled,modifier=Modifier.fillMaxWidth().height(56.dp),
        colors=ButtonDefaults.buttonColors(containerColor=Color.White,contentColor=Color.Black,
            disabledContainerColor=Color.White.copy(.14f),disabledContentColor=Color.White.copy(.45f))) {
        Text(text,fontSize=16.sp,fontWeight=FontWeight.SemiBold)
    }
}

@Composable
fun Auth(vm: Model) {
    var classic by remember { mutableStateOf(!vm.configured) }
    var step by remember { mutableIntStateOf(0) }
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    var free by remember { mutableStateOf<Boolean?>(null) }
    var failed by remember { mutableStateOf(false) }
    var accent by remember { mutableStateOf(tones[0]) }
    fun back() {
        if (vm.busy) return
        if (classic) classic = false
        else {
            if (step <= 2) { pass = ""; name = "" }
            visible = false
            step = (step - 1).coerceAtLeast(0)
        }
    }
    BackHandler(step>0 || classic && vm.configured) { back() }
    if (!vm.configured || classic) {
        ClassicAuth(vm) { classic = false }
        return
    }
    val valid = user.matches(Regex("[a-z][a-z0-9_]{4,23}"))
    LaunchedEffect(step,user) {
        if (step==1 && valid) {
            delay(320)
            try { free = vm.net.available(user) }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { failed=true }
        }
    }
    val glow = if (step==3) accent else Color(0xFF5C44FF)
    Box(Modifier.fillMaxSize().background(Color.Black).drawBehind {
        val w = size.width
        drawRect(Brush.radialGradient(listOf(glow.copy(.39f),Color.Transparent),Offset(w*.52f,size.height*.43f),w*.58f))
        drawRect(Brush.radialGradient(listOf(Color(0x59D5094E),Color.Transparent),Offset(w*1.14f,size.height*.72f),w*.52f))
    }) {
        BoxWithConstraints(Modifier.fillMaxSize().widthIn(max=500.dp).align(Alignment.TopCenter)) {
            val height = maxHeight
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min=height)
                .padding(horizontal=28.dp,vertical=10.dp)) {
                if (step==0) {
                    Spacer(Modifier.weight(1f))
                    LoginQr(vm)
                    Spacer(Modifier.weight(1f))
                    Next("@   Продолжить с юзернеймом", !vm.busy) { step=1; failed=false; free=null }
                    TextButton({ classic=true },Modifier.align(Alignment.CenterHorizontally),enabled=!vm.busy) {
                        Text("Вход Beta 4 и восстановление",color=muted)
                    }
                } else {
                    TextButton({ back() },contentPadding=PaddingValues(0.dp)) { Text("‹  Назад",color=lilac) }
                    Box(Modifier.fillMaxWidth().height(3.dp).background(Color.White.copy(.14f),CircleShape)) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(if(step==2 && free==false) 1f else step/3f)
                            .background(Color.White,CircleShape))
                    }
                    Spacer(Modifier.height(if(height>510.dp) 54.dp else 15.dp))
                    val registering = free==true
                    Text(when(step) {
                        1 -> "Ваш юзернейм"
                        2 -> if(registering) "Придумайте пароль" else "Введите пароль"
                        else -> "Как вас зовут?"
                    },fontWeight=FontWeight.Bold,color=Color.White,fontSize=31.sp,lineHeight=34.sp)
                    Spacer(Modifier.height(12.dp))
                    Text(when(step) {
                        1 -> "Если вы здесь впервые, придумаем пароль и создадим аккаунт."
                        2 -> if(registering) "12–128 символов, буква и цифра. Используйте минимум 6 разных символов." else "Пароль от аккаунта @$user"
                        else -> "Имя увидят контакты. Ваш юзернейм — @$user."
                    },color=muted,fontSize=15.sp,lineHeight=20.sp)
                    Spacer(Modifier.height(22.dp))
                    key(step) {
                        val focus = remember { FocusRequester() }
                        LaunchedEffect(Unit) { focus.requestFocus() }
                        OutlinedTextField(
                            value=when(step){1->user;2->pass;else->name},
                            onValueChange={ v ->
                                when(step) {
                                    1 -> {
                                        val clean=v.trim().removePrefix("@").lowercase().take(24)
                                        if(clean!=user){ free=null; failed=false; user=clean }
                                    }
                                    2 -> pass=v.take(128)
                                    else -> name=v.take(60)
                                }
                            }, modifier=Modifier.fillMaxWidth().focusRequester(focus),singleLine=true,
                            enabled=!vm.busy,shape=CircleShape,
                            placeholder={Text(when(step){1->"Юзернейм";2->"Пароль";else->"Ваше имя"},color=muted)},
                            keyboardOptions=KeyboardOptions(keyboardType=when(step){1->KeyboardType.Ascii;2->KeyboardType.Password;else->KeyboardType.Text}),
                            visualTransformation=if(step==2 && !visible) PasswordVisualTransformation() else VisualTransformation.None,
                            trailingIcon=if(step==2) {{ TextButton({visible=!visible}) { Text(if(visible)"Скрыть" else "Показать",color=lilac) } }} else null,
                            colors=OutlinedTextFieldDefaults.colors(focusedBorderColor=if(step==3)accent else lilac,
                                unfocusedBorderColor=muted,focusedContainerColor=Color.White.copy(.08f),
                                unfocusedContainerColor=Color.White.copy(.06f),cursorColor=Color.White,
                                focusedTextColor=Color.White,unfocusedTextColor=Color.White)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    when(step) {
                        1 -> Text(when {
                            !valid -> "5–24 символа. Начните с латинской буквы. Можно добавить цифры и _"
                            failed -> "Не удалось проверить имя. Повторите попытку."
                            free==null -> "Проверяем…"
                            registering -> "Юзернейм свободен"
                            else -> "Аккаунт найден"
                        },color=lilac,fontSize=13.sp,lineHeight=17.sp)
                        2 -> if (!registering) TextButton({pass=""; classic=true}) { Text("Забыли пароль?",color=lilac) }
                        else if(pass.isNotEmpty()) {
                            val ok=validPassword(pass)
                            Box(Modifier.fillMaxWidth().height(3.dp).background(Color.DarkGray,CircleShape)) {
                                Box(Modifier.fillMaxHeight().fillMaxWidth(if(ok) 1f else (pass.length/14f).coerceAtMost(.85f))
                                    .background(if(ok) tones[1] else tones[4],CircleShape))
                            }
                            Text(if(ok)"Пароль подходит" else "Проверьте требования к паролю",color=muted,fontSize=13.sp)
                        }
                        3 -> {
                            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                                tones.forEach { color ->
                                    Box(Modifier.size(35.dp).clip(CircleShape).clickable { accent=color }
                                        .border(1.dp,if(accent==color)Color.White else Color.Transparent,CircleShape)
                                        .padding(3.dp).background(color,CircleShape))
                                }
                            }
                            Text("Цвет подсветки",color=muted,fontSize=12.sp)
                        }
                    }
                    Spacer(Modifier.height(22.dp))
                    Spacer(Modifier.weight(1f))
                    val label=when {
                        vm.busy -> "Подождите…"
                        step==1 && failed -> "Повторить"
                        step==3 -> "Создать аккаунт"
                        step==2 && !registering -> "Войти"
                        else -> "Продолжить"
                    }
                    Next(label,!vm.busy && when(step){
                        1->valid && (free!=null || failed)
                        2->validPassword(pass)
                        else->name.isNotBlank()
                    }) {
                        when {
                            step==1 && failed -> vm.runAction { free=vm.net.available(user); failed=false }
                            step==1 -> step=2
                            step==2 && registering -> { visible=false; step=3 }
                            else -> vm.login(obj("op" to if(registering)"register" else "login",
                                "username" to user,"password" to pass,"name" to name.trim()))
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
}
