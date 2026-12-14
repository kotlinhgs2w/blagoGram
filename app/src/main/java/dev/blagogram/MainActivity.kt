package dev.blagogram

import android.graphics.BitmapFactory
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.viewModels
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import java.time.*
import kotlinx.coroutines.*

class MainActivity : ComponentActivity() {
    private val vm: Model by viewModels()

    override fun attachBaseContext(base: android.content.Context) {
        val c = android.content.res.Configuration(base.resources.configuration)
        c.setLocale(java.util.Locale.forLanguageTag("ru"))
        super.attachBaseContext(base.createConfigurationContext(c))
    }

    override fun onStart() {
        super.onStart()
        vm.enabled = true
        vm.refresh()
    }

    override fun onStop() {
        vm.enabled = false
        vm.net.close()
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { App(vm) }
    }
}

val violet = Color(0xFF5742D7)
val mint = Color(0xFFADFFDF)
val soft = RoundedCornerShape(22.dp)

@Composable
fun Title(s: String) = Text(s, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 29.sp)

@Composable
fun Note(s: String) =
    Text(
        s,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

@Composable
fun Input(
    label: String,
    value: String,
    secret: Boolean = false,
    lines: Int = 1,
    change: (String) -> Unit,
) {
    OutlinedTextField(
        value,
        change,
        Modifier.fillMaxWidth(),
        label = { Text(label) },
        singleLine = lines == 1,
        maxLines = lines,
        visualTransformation =
            if (secret) PasswordVisualTransformation() else VisualTransformation.None,
        shape = RoundedCornerShape(16.dp),
    )
}

@Composable
fun Action(label: String, enabled: Boolean = true, click: () -> Unit) {
    Button(
        click,
        Modifier.fillMaxWidth().heightIn(min = 50.dp),
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
    ) {
        Text(label)
    }
}

@Composable
fun Sheet(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = soft,
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

@Composable
fun Scroll(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

@Composable
fun Photo(vm: Model, path: String, modifier: Modifier) {
    var bitmap by remember(path) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(path) {
        bitmap =
            runCatching {
                val f = vm.net.download(path)
                withContext(Dispatchers.IO) {
                    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(f.path, opts)
                    opts.inJustDecodeBounds = false
                    while (maxOf(opts.outWidth, opts.outHeight) / opts.inSampleSize > 900) opts
                        .inSampleSize *= 2
                    BitmapFactory.decodeFile(f.path, opts)?.asImageBitmap()
                }
            }
                .getOrNull()
    }
    bitmap?.let { Image(it, null, modifier, contentScale = ContentScale.Crop) }
}

@Composable
fun Face(vm: Model, p: Obj, size: Int = 50) {
    val text = p.s("name").ifEmpty { p.s("title") }
    val brush =
        Brush.linearGradient(
            if (p.s("accent") == "mint") listOf(Color(0xFF187C77), Color(0xFF34BB94))
            else listOf(violet, Color(0xFF9981F6))
        )
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(brush),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text.take(1).uppercase(),
            fontWeight = FontWeight.Bold,
            color = Color.White,
            fontSize = (size * 0.4).sp,
        )
        if (p.s("avatar") != "") Photo(vm, p.s("avatar"), Modifier.fillMaxSize())
    }
}

@Composable
fun Tile(
    title: String,
    subtitle: String = "",
    end: String = "",
    leading: (@Composable () -> Unit)? = null,
    click: () -> Unit,
) {
    Surface(Modifier.fillMaxWidth().clip(soft).clickable(onClick = click), shape = soft) {
        Row(
            Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            leading?.invoke()
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (subtitle != "")
                    Text(
                        subtitle,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 14.sp,
                    )
            }
            if (end != "")
                Text(end, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun Chips(labels: List<String>, selected: String, choose: (String) -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        labels.forEach { FilterChip(it == selected, { choose(it) }, { Text(it) }) }
    }
}

@Composable
fun DialogBox(title: String, close: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    AlertDialog(
        onDismissRequest = close,
        title = { Title(title) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = content,
            )
        },
        confirmButton = { TextButton(close) { Text(stringResource(R.string.close)) } },
    )
}

@Composable
fun Banner(title: String, sub: String) {
    Column(
        Modifier.fillMaxWidth()
            .clip(soft)
            .background(Brush.linearGradient(listOf(Color(0xFF332878), violet, Color(0xFF7964EF))))
            .padding(22.dp)
    ) {
        Text(
            sub,
            color = mint,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
        )
        Spacer(Modifier.height(9.dp))
        Text(
            title,
            color = Color.White,
            fontSize = 30.sp,
            lineHeight = 36.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
fun App(vm: Model) {
    val dark = vm.theme == 2 || (vm.theme == 0 && isSystemInDarkTheme())
    val custom = vm.theme == 3 && vm.me.b("premium")
    val palette =
        if (dark)
            darkColorScheme(
                primary = Color(0xFFC1B6FF),
                background = Color(0xFF10101B),
                surface = Color(0xFF1D1D2D),
            )
        else
            lightColorScheme(
                primary = if (custom) Color(0xFF12745F) else violet,
                background = if (custom) Color(0xFFEBFCF4) else Color(0xFFF3F4FB),
                surface = Color.White,
            )
    MaterialTheme(colorScheme = palette) {
        Surface(Modifier.fillMaxSize(), color = palette.background) {
            Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing).imePadding()) {
                if (vm.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (!vm.authenticated) Auth(vm)
                else {
                    val labels =
                        listOf(
                            R.string.chats,
                            R.string.contacts,
                            R.string.calls,
                            R.string.market,
                            R.string.account,
                        )
                    val pages = listOf("Чаты", "Контакты", "Звонки", "Маркет", "Я")
                    val icons =
                        listOf(
                            Icons.Default.Email,
                            Icons.Default.Person,
                            Icons.Default.Call,
                            Icons.Default.ShoppingCart,
                            Icons.Default.AccountCircle,
                        )
                    val root = vm.page in pages && vm.stack.isEmpty()
                    BackHandler(!root) { vm.back() }
                    if (vm.frozen)
                        Surface(
                            color = palette.errorContainer,
                            shape = soft,
                            modifier = Modifier.padding(8.dp),
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "Ваш аккаунт был заморожен. Доступен только режим чтения.",
                                    Modifier.weight(1f),
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                )
                                TextButton({ vm.logout() }) { Text("Выйти") }
                            }
                        }
                    if (vm.page != "room")
                        Row(
                            Modifier.fillMaxWidth().padding(12.dp, 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (!root)
                                IconButton({ vm.back() }) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад")
                                }
                            else Image(painterResource(R.drawable.mark), null, Modifier.size(35.dp))
                            Spacer(Modifier.width(10.dp))
                            Box(Modifier.weight(1f)) {
                                Title(
                                    if (vm.page == "Я") stringResource(R.string.profile)
                                    else vm.page
                                )
                            }
                            IconButton({ vm.refresh() }) { Icon(Icons.Default.Refresh, "Обновить") }
                            if (root && !vm.frozen)
                                IconButton({ vm.go("Настройки") }) {
                                    Icon(Icons.Default.Settings, stringResource(R.string.settings))
                                }
                        }
                    if (vm.offline)
                        Text(
                            "Нет связи · повторяем подключение",
                            Modifier.padding(10.dp),
                            color = palette.error,
                        )
                    Box(Modifier.weight(1f)) {
                        key(vm.page, vm.id, vm.frozen) {
                            when (vm.page) {
                                "Управление" -> OwnerPanel(vm)
                                "Чаты" -> Chats(vm)
                                "room" -> Room(vm)
                                "Контакты" -> Contacts(vm)
                                "Профиль",
                                "Я" -> Profile(vm)
                                "Настройки",
                                "Сессии" -> Settings(vm)
                                "Звонки" -> Calls(vm)
                                else -> Economy(vm)
                            }
                        }
                    }
                    if (root && !vm.frozen)
                        NavigationBar(containerColor = palette.surface) {
                            pages.forEachIndexed { i, page ->
                                NavigationBarItem(
                                    vm.page == page,
                                    { vm.go(page, root = true) },
                                    { Icon(icons[i], page) },
                                    label = {
                                        Text(
                                            stringResource(labels[i]),
                                            fontSize = 10.sp,
                                            maxLines = 1,
                                        )
                                    },
                                )
                            }
                        }
                    if (vm.recovery.isNotEmpty())
                        DialogBox("Код восстановления", { vm.recovery = "" }) {
                            Text(
                                "Сохраните код в менеджере паролей. Он показывается один раз и заменяет пароль при восстановлении."
                            )
                            SelectionContainer { Text(vm.recovery, fontWeight = FontWeight.Bold) }
                        }
                    if (!vm.frozen) {
                        CallLayer(vm)
                        Notifications(vm)
                    }
                }
            }
            if (vm.error != "") DialogBox("Blagogram", { vm.error = "" }) { Text(vm.error) }
        }
    }
}

@Composable
fun Auth(vm: Model) {
    var mode by remember { mutableStateOf("Вход") }
    var user by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var url by remember { mutableStateOf(vm.net.url) }
    var key by remember { mutableStateOf(vm.net.key) }
    var available by remember { mutableStateOf("") }
    val valid = user.matches(Regex("[a-z][a-z0-9_]{4,23}"))
    Scroll {
        Spacer(Modifier.height(26.dp))
        Image(painterResource(R.drawable.mark), null, Modifier.size(76.dp))
        Text("Blagogram", fontSize = 38.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp)
        Text(
            "YOUR DIGITAL WORLD",
            letterSpacing = 2.sp,
            color = MaterialTheme.colorScheme.primary,
            fontSize = 12.sp,
        )
        if (!vm.configured) {
            Sheet {
                Title(stringResource(R.string.connection))
                Text(
                    "Для первого запуска нужны адрес проекта Supabase и его публичный ключ. Используйте только свой сервер Blagogram."
                )
                Input("https://…supabase.co", url) { url = it.trim().trimEnd('/') }
                Input("sb_publishable_…", key) { key = it.trim() }
                Action(stringResource(R.string.save), validProject(url, key)) {
                    vm.net.url = url
                    vm.net.key = key
                    vm.net.prefs.edit().putString("url", url).putString("key", key).apply()
                    vm.configured = true
                }
            }
        } else {
            Chips(listOf("Вход", "Регистрация", "Восстановление"), mode) { mode = it }
            Sheet {
                Input("Имя пользователя", user) {
                    user = it.trim().removePrefix("@").lowercase()
                    available = ""
                }
                if (mode == "Регистрация") {
                    Note("5–24 символа. Латинские буквы, цифры и _ . Начните с буквы.")
                    TextButton(
                        {
                            vm.runAction {
                                available =
                                    if (vm.net.available(user)) "Имя свободно" else "Имя занято"
                            }
                        },
                        enabled = valid,
                    ) {
                        Text(available.ifEmpty { "Проверить имя" })
                    }
                    Input("Ваше имя", name) { name = it.take(60) }
                }
                if (mode == "Восстановление")
                    Input("Одноразовый код", code, true) { code = it.trim() }
                Input(
                    if (mode == "Восстановление") "Новый пароль"
                    else stringResource(R.string.password),
                    password,
                    true,
                ) {
                    password = it
                }
                if (mode != "Вход")
                    Note(if (password.isNotEmpty() && !validPassword(password))
                        "Проверьте пароль. Нужно 12–128 символов, хотя бы одна буква, цифра от 0 до 9 и минимум 6 разных символов."
                    else "12–128 символов, буквы и цифры, минимум 6 разных символов.")
                Action(
                    when (mode) {
                        "Вход" -> stringResource(R.string.sign_in)
                        "Регистрация" -> stringResource(R.string.create)
                        else -> "Сменить пароль"
                    },
                    valid &&
                        (if (mode == "Вход") password.length in 12..128 else validPassword(password)) &&
                        (mode != "Регистрация" || name.isNotBlank()) &&
                        (mode != "Восстановление" || code.isNotBlank()) &&
                        !vm.busy,
                ) {
                    vm.login(
                        obj(
                            "op" to
                                when (mode) {
                                    "Вход" -> "login"
                                    "Регистрация" -> "register"
                                    else -> "recover"
                                },
                            "username" to user,
                            "name" to name,
                            "password" to password,
                            "code" to code,
                        )
                    )
                }
            }
            TextButton({ vm.configured = false }) { Text("Настройки сервера") }
        }
    }
}

fun stamp(s: String) = runCatching {
    Instant.parse(s)
        .atZone(ZoneId.systemDefault())
        .format(java.time.format.DateTimeFormatter.ofPattern("dd.MM · HH:mm"))
}
    .getOrDefault("")
