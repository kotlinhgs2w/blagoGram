package dev.blagogram
import androidx.compose.ui.graphics.Brush

import android.graphics.Bitmap
import kotlinx.coroutines.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*

@Composable
fun Contacts(vm: Model) {
    Scroll {
        SearchPill(vm.query,"Имя, @username или номер") { vm.search(it.removePrefix("@")) }
        GroupCard {
            Shortcut(Icons.Default.Call,Color(0xFF31B258),"Недавние звонки") { vm.go("Звонки") }
            Shortcut(Icons.Default.Person,violet,"Поделиться профилем") {
                val share = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(android.content.Intent.EXTRA_TEXT, "Найди меня в Blagogram · @" + vm.me.s("username"))
                }
                vm.net.app.startActivity(android.content.Intent.createChooser(share,"Поделиться")
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
        GroupCard {
        Text(if (vm.query.isBlank()) "Мои контакты" else "Результаты поиска",
            Modifier.padding(16.dp,12.dp),fontWeight = FontWeight.SemiBold,color = MaterialTheme.colorScheme.primary)
        if (vm.other.rows().isEmpty())
            Box(Modifier.padding(16.dp)) { Note(
                if (vm.query.isBlank()) "Введите имя, чтобы добавить контакт."
                else "Совпадений пока нет"
            ) }
        vm.other.rows().forEach { p ->
            Tile(
                p.s("name") + (if (p.b("premium")) " ✦" else ""),
                "@" + p.s("username"),
                if (p.b("contact")) "✓" else "",
                { Face(vm, p) },
                person = p,
            ) {
                vm.go("Профиль", p)
            }
        }
        }
        Spacer(Modifier.height(dockSpace))
    }
}

fun formatCollectibleNumber(value: String): String {
    val digits = value.filter { it in '0'..'9' }
    if (!digits.startsWith("888")) return value
    return (listOf("+888") + digits.drop(3).chunked(4)).joinToString(" ")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Profile(vm: Model) {
    val own = vm.page == "Я" || vm.uid == vm.id
    val p = if (own) vm.me else vm.other
    if (p.s("id").isBlank()) {
        Note("Загрузка профиля…")
        return
    }
    val name = p.s("username")
    val linked=vm.target.s("gift")
    val id = obj("id" to p.s("id"))
    val collection =
        vm.other
            .rows("collection")
            .filter { it.s("uid") == p.s("id") && (own || it.b("displayed")) }
            .sortedByDescending { it.b("displayed") }
    val handles =
        collection
            .filter { it.s("kind") in listOf("number", "username") }
            .sortedBy { it.s("kind") != "number" }
    val gifts = collection.filterNot { it.s("kind") in listOf("number", "username") }
    var selected by remember { mutableStateOf(linked) }
    var details by remember { mutableStateOf(linked!="") }
    var report by remember { mutableStateOf(false) }
    var publishedOnly by remember { mutableStateOf(false) }
    var tab by remember{mutableStateOf("Подарки")}
    val data=showcaseData(vm,"profile",p.s("id"))
    val info=plusData(vm,"info",p.s("id"))
    val tint=tints[data.s("tint")]?:MaterialTheme.colorScheme.onSurface
    val shade=tints[data.s("bg")]?:Color(0xFF2488DA)
    val grid = if(tab!="Подарки") emptyList() else if (publishedOnly) gifts.filter { it.b("displayed") } else gifts

    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp,12.dp,12.dp,if (vm.page == "Я") dockSpace else 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.fillMaxWidth().clip(soft).background(Brush.verticalGradient(listOf(shade.copy(.26f),Color.Transparent))).padding(vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(verticalAlignment=Alignment.CenterVertically){Portrait(vm,p,data);info.optJSONObject("star")?.let{star->Box(Modifier.size(38.dp)){Art(star,square=true)}}}
                    AccountLabel(p, p.s("name") + if (p.b("premium")) " ✦" else "",
                        color=tint,size = 23.sp, weight = FontWeight.Bold, lines = 2)
                    AccountLabel(p, "@" + name, color = MaterialTheme.colorScheme.primary, weight = FontWeight.Normal)
                    if (p.s("status").isNotBlank()) Note(p.s("status"))
                }
                if(info.s("since")!="")Note("В Blagogram с "+info.s("since").split("-").reversed().joinToString("."))
                if(data.s("title")!="")Tile("📣 "+data.s("title"),"Личный канал"){
                    val channel=vm.home.rows("chats").find{it.s("id")==data.s("channel")}
                    if(channel!=null)vm.go("room",channel) else vm.error="Вы не подписаны на этот канал"
                }
                val stars=data.rows("pins")
                if(stars.isNotEmpty())Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                    stars.forEach{star->Box(Modifier.size(82.dp).clickable{selected=star.s("id");details=true}){Art(star,square=true)}}
                }
                ProfileCard(vm,own,p)
                if(own)Tile("Оформить профиль","Фото, видео, цвет имени и личный канал"){vm.go("Мой профиль")}
                if (own) Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    ProfileShortcut(Icons.Default.Edit,"Изменить") { vm.go("Аккаунт") }
                    ProfileShortcut(Icons.Default.Favorite,"Подарок") { vm.go("Отправить подарок") }
                    ProfileShortcut(Icons.Default.Settings,"Настройки") { vm.go("Настройки",root = true) }
                }
                if (handles.isNotEmpty() || p.s("bio").isNotBlank())
                    Sheet {
                        handles.forEach { handle ->
                            val number = handle.s("kind") == "number"
                            Row(
                                Modifier.fillMaxWidth()
                                    .clickable {
                                        selected = handle.s("id")
                                        details = false
                                    }
                                    .padding(vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        if (number) formatCollectibleNumber(handle.s("art"))
                                        else itemName(handle),
                                        color = MaterialTheme.colorScheme.primary,
                                        fontSize = 19.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Note(if (number) "Коллекционный номер" else "Коллекционное имя")
                                }
                                if (own)
                                    Switch(
                                        checked = handle.b("displayed"),
                                        enabled = !vm.busy,
                                        onCheckedChange = {
                                            vm.doOp("show", obj("item" to handle.s("id")))
                                        },
                                    )
                                else Text("›", fontSize = 22.sp)
                            }
                        }
                        if (own && handles.isNotEmpty())
                            Note("Включённые номера и имена видны в профиле всем.")
                        if (p.s("bio").isNotBlank()) {
                            HorizontalDivider()
                            Text(p.s("bio"))
                            Note("О себе")
                        }
                    }
                if (own) {
                    Tile("Маркет", "Подарки, имена и номера") { vm.go("Маркет") }
                    if (p.b("owner")) OwnerBinding(vm)
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilledTonalButton({ vm.go("Blago") }, Modifier.weight(1f)) {
                            Text(vm.home.s("balance") + " Blago")
                        }
                        OutlinedButton({ vm.go("Premium") }, Modifier.weight(1f)) {
                            Text("Premium ✦")
                        }
                    }
                } else {
                    Action("Написать") { vm.create("dm", obj("user" to name)) }
                    DialButtons(vm, p)
                    Tile(if (p.b("contact")) "Убрать из контактов" else "Добавить в контакты") {
                        vm.doOp("contact", id)
                    }
                    Tile("Отправить подарок") { vm.go("Купить подарок", p) }
                    Tile("Перевести Blago") { vm.go("Blago", p) }
                }
                Chips(listOf("Публикации","Подарки","Медиа"),tab){tab=it}
                if(tab!="Подарки")Highlights(vm,data,tab) else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Подарки · " + grid.size,
                        Modifier.weight(1f),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    TextButton({ vm.go("Коллекция", p) }) { Text("Коллекция ›") }
                }
                if (!vm.other.has("collection")) LinearProgressIndicator(Modifier.fillMaxWidth())
                else {
                    if (own && gifts.isNotEmpty()) {
                        Chips(
                            listOf("Все", "В профиле"),
                            if (publishedOnly) "В профиле" else "Все",
                        ) {
                            publishedOnly = it == "В профиле"
                        }
                        Note(
                            "Звездой отмечены подарки, которые видят гости. Нажмите на подарок, чтобы изменить показ."
                        )
                    }
                    if (grid.isEmpty())
                        Note(
                            if (own && !publishedOnly) "Здесь появятся ваши подарки"
                            else "В профиле пока нет подарков"
                        )
                }
                }
            }
        }
        items(grid, key = { it.s("id") }) { gift ->
            Box(
                Modifier.fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(soft)
                    .clickable {
                        selected = gift.s("id")
                        details = true
                    }
                    .semantics {
                        contentDescription =
                            itemName(gift) + if (gift.b("displayed")) ", в профиле" else ", скрыт"
                    }
            ) {
                Art(gift, square = true)
                if (own && gift.b("displayed"))
                    Text(
                        "★",
                        Modifier.align(Alignment.TopStart)
                            .padding(5.dp)
                            .background(Color(0xAA151323), CircleShape)
                            .padding(horizontal = 5.dp, vertical = 2.dp),
                        color = Color.White,
                        fontSize = 11.sp,
                    )
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            if (own) TextButton({ vm.go("Аккаунт") }) { Text("Изменить профиль") }
            else TextButton({ report = true }) { Text("Пожаловаться") }
        }
    }
    collection
        .firstOrNull { it.s("id") == selected }
        ?.let { item ->
            if (details) ItemDialog(vm, item) { selected = "" }
            else
                ModalBottomSheet(onDismissRequest = { selected = "" }) {
                    val clipboard = LocalClipboardManager.current
                    val number = item.s("kind") == "number"
                    val raw = itemName(item)
                    Column(
                        Modifier.fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Face(vm, p, 56)
                        Title(if (number) formatCollectibleNumber(raw) else raw)
                        Note(
                            (if (number) "Коллекционный номер" else "Коллекционное имя") +
                                " · @" +
                                name
                        )
                        if (own)
                            Action(
                                if (item.b("displayed")) "Скрыть из профиля"
                                else "Показать в профиле",
                                !vm.busy,
                            ) {
                                vm.doOp("show", obj("item" to selected)) { selected = "" }
                            }
                        Action("Подробнее") { details = true }
                        TextButton({
                            clipboard.setText(AnnotatedString(raw))
                            selected = ""
                        }) {
                            Text(if (number) "Копировать номер" else "Копировать имя")
                        }
                    }
                }
        }
    if (report)
        DialogBox("Жалоба", { report = false }) {
            var reason by remember { mutableStateOf("") }
            Input("Причина", reason, lines = 4) { reason = it.take(500) }
            Action("Отправить", reason.isNotBlank()) {
                vm.doOp("report", obj("id" to p.s("id"), "body" to reason)) { report = false }
            }
        }
}

@Composable
fun SwitchLine(label: String, value: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(value, change)
    }
}

@Composable
fun Settings(vm: Model) {
    if (vm.page == "Сессии") {
        Scroll {
            ApproveQr(vm)
            vm.other.rows().forEach { s ->
                val current = s.s("id") == vm.net.session.s("sid")
                Tile(s.s("device"), stamp(s.s("created")), if (current) "Выйти" else "Завершить") {
                    if (current) vm.logout() else vm.doOp("revoke", obj("id" to s.s("id")))
                }
            }
        }
        return
    }
    val p = vm.me
    if (p.length() == 0) {
        Scroll {
            Note("Загрузка данных сервера…")
            Action("Выйти") { vm.logout() }
        }
        return
    }
    var name by remember { mutableStateOf(p.s("name")) }
    var bio by remember { mutableStateOf(p.s("bio")) }
    var status by remember { mutableStateOf(p.s("status")) }
    var visible by remember { mutableStateOf(p.b("visible")) }
    var contacts by remember { mutableStateOf(p.b("contacts_only")) }
    var accent by remember { mutableStateOf(p.s("accent") == "mint") }
    var avatar by remember { mutableStateOf<Bitmap?>(null) }
    var reading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val photo = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            reading = true
            try {
                avatar = prepareAvatar(vm.net.app.contentResolver, uri)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                vm.error = "Не удалось открыть фото. Попробуйте другое изображение из галереи."
            } finally {
                reading = false
            }
        }
    }
    Scroll {
        if (vm.page == "Оформление") {
            Sheet {
            SwitchLine("Liquid Glass", vm.glass) {
                vm.glass = it
                vm.net.prefs.edit().putBoolean("glass",it).apply()
            }
            Note("Размытие под нижней панелью на Android 12 и новее")
            Note("Оформление")
            val themes =
                listOf("Система", "Светлая", "Тёмная") +
                    if (p.b("premium")) listOf("Мята ✦") else emptyList()
            Chips(themes, themes.getOrElse(vm.theme) { themes.first() }) {
                vm.setStyle(themes.indexOf(it))
            }
        }
            WallpaperSettings(vm)
            var drift by remember{mutableStateOf(vm.net.prefs.getBoolean("drift",false))}
            SwitchLine("Движение света на обоях",drift){drift=it;vm.net.prefs.edit().putBoolean("drift",it).apply()}
            return@Scroll
        }
        Sheet {
            val preview = avatar
            if (preview == null) Face(vm, p, 82)
            else Image(preview.asImageBitmap(), "Новое фото", Modifier.size(82.dp).clip(CircleShape))
            if (reading) LinearProgressIndicator(Modifier.fillMaxWidth())
            Row {
                TextButton({ photo.launch(arrayOf("image/*")) }, enabled = !reading && !vm.busy) {
                    Text(if (preview == null) "Выбрать фото" else "Сменить фото")
                }
                if (preview != null) TextButton({ avatar = null }, enabled = !reading && !vm.busy) {
                    Text("Отменить выбор")
                }
            }
            if (preview != null) Note("Нажмите «Сохранить», чтобы обновить аватар.")
            Input("Имя", name) { name = it.take(60) }
            Input("Статус", status) { status = it.take(60) }
            Input("О себе", bio, lines = 4) { bio = it.take(300) }
            SwitchLine("Показывать в общем поиске", visible) { visible = it }
            SwitchLine("Личные сообщения и звонки только от контактов", contacts) { contacts = it }
            if (p.b("premium")) SwitchLine("Мятный аватар ✦", accent) { accent = it }
            Action(stringResource(R.string.save), name.isNotBlank() && !vm.busy && !reading && !vm.frozen) {
                vm.runAction {
                    val path = preview?.let { vm.net.uploadAvatar(it) }
                    vm.net.rpc(
                        "profile",
                        obj(
                            "name" to name,
                            "avatar" to path,
                            "bio" to bio,
                            "status" to status,
                            "visible" to visible,
                            "contacts_only" to contacts,
                            "accent" to if (accent) "mint" else "iris",
                        ),
                    )
                    if (path != null) {
                        val updated = vm.net.rpc("home")
                        if (updated.optJSONObject("me")?.s("avatar") != path) throw ApiError("avatar")
                        vm.home = updated
                    }
                    vm.back()
                }
            }
        }
    }
}
