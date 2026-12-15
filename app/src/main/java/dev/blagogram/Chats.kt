package dev.blagogram

import android.Manifest
import android.media.MediaRecorder
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.io.File

@Composable
fun Chats(vm: Model) {
    var filter by remember { mutableStateOf("Все") }
    var mode by remember { mutableStateOf("") }
    var search by remember { mutableStateOf("") }
    val chats =
        vm.home.rows("chats").filter {
            it.b("archived") == (filter == "Архив") &&
                when (filter) {
                    "Группы" -> it.s("kind") == "group"
                    "Каналы" -> it.s("kind") == "channel"
                    else -> true
                } &&
                (it.s("title") + " " + it.s("last")).contains(search, true)
        }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        item {
            Input("Поиск по чатам", search) { search = it }
            Chips(listOf("Все", "Группы", "Каналы", "Архив"), filter) { filter = it }
            if (!vm.frozen) Action("＋  Начать общение") { mode = "Личный" }
        }
        if (chats.isEmpty())
            item {
                Sheet {
                    Title(if (vm.me.length() == 0) "Подключение…" else "Здесь пока тихо")
                    if (!vm.frozen)
                        Text("Найдите собеседника по имени пользователя или создайте группу.")
                    if (!vm.frozen) TextButton({ vm.go("Контакты") }) { Text("Найти людей") }
                }
            }
        items(chats, { it.s("id") }) { c ->
            val draft =
                remember(c.s("id")) { vm.net.vault.read("draft/" + vm.uid + "/" + c.s("id")) }
            val prefix =
                when (c.s("kind")) {
                    "channel" -> "Канал · "
                    "group" -> "Группа · "
                    else -> ""
                }
            Tile(
                (if (c.b("pinned")) "◆ " else "") + c.s("title"),
                if (draft != "") "Черновик · $draft" else prefix + c.s("last"),
                if (c.optInt("unread") > 0) c.s("unread") else "",
                { Face(vm, c) },
                person = c,
            ) {
                vm.go("room", c)
            }
        }
    }
    if (mode != "")
        DialogBox("Новый чат", { mode = "" }) {
            var users by remember { mutableStateOf("") }
            var name by remember { mutableStateOf("") }
            Chips(listOf("Личный", "Группа", "Канал"), mode) { mode = it }
            if (mode != "Личный") Input("Название", name) { name = it.take(80) }
            Input(if (mode == "Личный") "Имя пользователя" else "Участники через запятую", users) {
                users = it.replace("@", "")
            }
            Action("Создать", if (mode == "Личный") users.isNotBlank() else name.isNotBlank()) {
                vm.create(
                    when (mode) {
                        "Личный" -> "dm"
                        "Канал" -> "channel"
                        else -> "group"
                    },
                    obj("user" to users, "members" to users, "title" to name),
                )
                mode = ""
            }
        }
}

@Composable
fun Room(vm: Model) {
    val c = vm.home.rows("chats").firstOrNull { it.s("id") == vm.id } ?: vm.target
    val owner = c.s("creator") == vm.uid
    val write = !vm.frozen && (c.s("kind") != "channel" || owner)
    val chat = vm.id
    val key = "draft/" + vm.uid + "/" + chat
    var draft by remember { mutableStateOf(vm.net.vault.read(key)) }
    var selected by remember { mutableStateOf<Obj?>(null) }
    var reply by remember { mutableStateOf<Obj?>(null) }
    var edit by remember { mutableStateOf<Obj?>(null) }
    var menu by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    var forward by remember { mutableStateOf<Obj?>(null) }
    val messages = vm.room.rows("messages")
    val list = rememberLazyListState()
    fun clear() {
        draft = ""
        vm.net.vault.write(key, "")
        reply = null
        edit = null
    }
    val picker =
        rememberLauncherForActivityResult(OpenDocument()) { uri ->
            if (uri != null) vm.upload(chat, uri)
        }
    LaunchedEffect(messages.lastOrNull()?.s("id")) {
        if (messages.isNotEmpty()) list.scrollToItem(messages.size)
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton({ vm.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад") }
            val peer = c.s("peer_id").takeIf { c.s("kind") == "dm" && it.isNotBlank() }
            Row(
                Modifier.weight(1f).clickable(enabled = !vm.frozen) {
                    if (peer != null) vm.go("Профиль", obj("id" to peer))
                    else menu = true
                },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                if (peer != null) Face(vm, c, 40)
                Column(Modifier.weight(1f)) {
                    AccountLabel(c, c.s("title"), weight = FontWeight.Bold)
                    val typing = vm.room.s("typing")
                    Note(
                        if (typing != "") "$typing печатает…"
                        else
                            when (c.s("kind")) {
                                "dm" -> "@" + c.s("peer")
                                "channel" -> "Канал"
                                else -> "Группа"
                            }
                    )
                }
            }
            IconButton({
                searching = !searching
                if (!searching) vm.search("")
            }) {
                Icon(Icons.Default.Search, stringResource(R.string.search))
            }
            if (!vm.frozen) IconButton({ menu = true }) { Icon(Icons.Default.MoreVert, "Действия") }
        }
        if (searching) Input("Поиск в переписке", vm.query) { vm.search(it) }
        if (vm.room.s("pins") != "")
            Text("◆ " + vm.room.s("pins"), Modifier.padding(10.dp), maxLines = 2)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (vm.wallpaper != "") Backdrop(vm.wallpaper, vm.motif, true)
            LazyColumn(
                Modifier.fillMaxSize(),
                state = list,
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item {
                    if (messages.size == 75)
                        TextButton({
                            vm.before = messages.first().s("created_at")
                            vm.refresh()
                        }) {
                            Text("Ранее")
                        }
                    if (vm.before != "")
                        TextButton({
                            vm.before = ""
                            vm.refresh()
                        }) {
                            Text("К последним")
                        }
                }
                items(messages, { it.s("id") }) { m ->
                    val mine = m.s("sender") == vm.uid
                    val color =
                        if (mine) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surface
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
                    ) {
                        Column(
                            Modifier.widthIn(max = 300.dp)
                                .clip(
                                    RoundedCornerShape(
                                        18.dp,
                                        18.dp,
                                        if (mine) 4.dp else 18.dp,
                                        if (mine) 18.dp else 4.dp,
                                    )
                                )
                                .background(color)
                                .clickable(enabled = !vm.frozen) { selected = m }
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (!mine)
                                AccountLabel(
                                    m, m.s("name"),
                                    color = MaterialTheme.colorScheme.primary,
                                    weight = FontWeight.Bold,
                                    modifier =
                                        Modifier.clickable(enabled = !vm.frozen) {
                                            vm.go("Профиль", obj("id" to m.s("sender")))
                                        },
                                )
                            if (m.b("forwarded")) Note("Переслано")
                            if (m.s("reply") != "")
                                Note("↳ " + m.s("quote").ifEmpty { "Сообщение" })
                            if (m.s("mime").startsWith("image/"))
                                Photo(
                                    vm,
                                    m.s("path"),
                                    Modifier.size(200.dp).clip(soft).clickable { vm.openFile(m) },
                                )
                            if (m.s("path") != "")
                                TextButton({ vm.openFile(m) }) { Text("↗ " + m.s("filename")) }
                            if (m.s("body") != "") Text(m.s("body"))
                            if (m.s("reactions") != "") Text(m.s("reactions"))
                            val delivery =
                                when {
                                    !mine -> ""
                                    m.optInt("reads") > 0 -> " · прочитано"
                                    m.optInt("delivered") > 0 -> " · доставлено"
                                    else -> " ✓"
                                }
                            Note(
                                (if (m.b("edited")) "изм. " else "") +
                                    stamp(m.s("created_at")) +
                                    delivery
                            )
                        }
                    }
                }
                items(vm.out.filter { it.s("chat") == chat }) { item ->
                    Sheet {
                        Note("В очереди · " + item.s("body").ifEmpty { item.s("file") })
                        Row {
                            TextButton({ vm.refresh() }) { Text("Повторить") }
                            TextButton({ vm.discard(item) }) { Text("Убрать") }
                        }
                    }
                }
            }
        }
        if (write) {
            if (reply != null || edit != null)
                TextButton({ clear() }) {
                    Text(
                        "×  " +
                            (if (edit != null) "Изменение" else "Ответ") +
                            " · " +
                            (edit ?: reply)?.s("body")?.take(42)
                    )
                }
            Row(
                Modifier.fillMaxWidth().padding(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (edit == null)
                    IconButton({
                        picker.launch(
                            arrayOf(
                                "image/jpeg",
                                "image/png",
                                "image/webp",
                                "audio/mpeg",
                                "audio/mp4",
                                "audio/ogg",
                                "video/mp4",
                                "application/pdf",
                                "text/plain",
                            )
                        )
                    }) {
                        Icon(Icons.Default.Add, "Прикрепить")
                    }
                OutlinedTextField(
                    draft,
                    {
                        draft = it.take(4096)
                        vm.net.vault.write(key, draft)
                        vm.typing()
                    },
                    Modifier.weight(1f),
                    placeholder = { Text(stringResource(R.string.message)) },
                    shape = soft,
                    maxLines = 5,
                )
                if (draft.isNotBlank())
                    IconButton({
                        val p = obj("chat" to chat, "body" to draft, "reply" to reply?.s("id"))
                        if (edit != null) vm.doOp("edit", p.put("id", edit!!.s("id"))) { clear() }
                        else {
                            vm.enqueue(p)
                            clear()
                        }
                    }) {
                        Icon(Icons.AutoMirrored.Filled.Send, "Отправить")
                    }
                else Recorder(vm, chat)
            }
        }
    }
    if (vm.frozen) return
    if (menu)
        DialogBox(c.s("title"), { menu = false }) {
            if (owner && c.s("kind") != "dm") {
                var user by remember { mutableStateOf("") }
                Input("Имя пользователя", user) { user = it.removePrefix("@") }
                Action("Добавить участника", user.isNotBlank()) {
                    vm.doOp("invite", obj("chat" to chat, "user" to user)) { menu = false }
                }
            }
            for ((op, label) in
                listOf(
                    "archive" to if (c.b("archived")) "Из архива" else "В архив",
                    "pinChat" to if (c.b("pinned")) "Открепить чат" else "Закрепить чат",
                )) {
                Action(label) { vm.doOp(op, obj("chat" to chat)) { vm.back() } }
            }
        }
    selected?.let { m ->
        DialogBox("Сообщение", { selected = null }) {
            val p = obj("id" to m.s("id"), "chat" to chat)
            SelectionContainer { Text(m.s("body")) }
            Chips(listOf("❤️", "👍", "🔥", "👏", "😂"), "") {
                vm.doOp("react", p.put("emoji", it))
                selected = null
            }
            Regex("@[a-z][a-z0-9_]{4,23}").findAll(m.s("body")).take(5).forEach { match ->
                TextButton({
                    vm.go("Контакты")
                    vm.search(match.value.drop(1))
                }) {
                    Text(match.value)
                }
            }
            if (write)
                Action("Ответить") {
                    reply = m
                    edit = null
                    selected = null
                }
            if (m.s("body") != "")
                Action("Переслать текст") {
                    forward = m
                    selected = null
                }
            if (m.s("sender") == vm.uid)
                Action("Изменить") {
                    edit = m
                    reply = null
                    draft = m.s("body")
                    selected = null
                }
            if (m.s("sender") == vm.uid || (owner && c.s("kind") != "dm")) {
                Action(if (m.b("pinned")) "Открепить" else "Закрепить") {
                    vm.doOp("pin", p)
                    selected = null
                }
                TextButton({
                    vm.doOp("delete", p)
                    selected = null
                }) {
                    Text("Удалить у всех")
                }
            }
        }
    }
    forward?.let { m ->
        DialogBox("Переслать в…", { forward = null }) {
            vm.home
                .rows("chats")
                .filter { it.s("kind") != "channel" || it.s("creator") == vm.uid }
                .forEach {
                    Tile(it.s("title")) {
                        vm.enqueue(obj("chat" to it.s("id"), "forward" to m.s("id")))
                        forward = null
                    }
                }
        }
    }
}

@Suppress("DEPRECATION")
@Composable
fun Recorder(vm: Model, chat: String) {
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    val file = remember { File(vm.net.app.cacheDir, nonce() + ".m4a") }
    val grant =
        rememberLauncherForActivityResult(RequestPermission()) { ok ->
            if (ok)
                try {
                    val r = MediaRecorder()
                    recorder = r
                    r.setAudioSource(MediaRecorder.AudioSource.MIC)
                    r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                    r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                    r.setAudioSamplingRate(44100)
                    r.setAudioEncodingBitRate(96000)
                    r.setOutputFile(file.path)
                    r.prepare()
                    r.start()
                } catch (e: Exception) {
                    recorder?.release()
                    recorder = null
                    vm.error = "Не удалось начать запись"
                }
            else vm.error = "Нужен доступ к микрофону"
        }
    DisposableEffect(Unit) {
        onDispose {
            recorder?.release()
            if (recorder != null) file.delete()
        }
    }
    TextButton({ grant.launch(Manifest.permission.RECORD_AUDIO) }, enabled = !vm.busy) {
        Text("Голос")
    }
    recorder?.let { r ->
        fun finish(send: Boolean) {
            val ok = runCatching { r.stop() }.isSuccess
            r.release()
            recorder = null
            if (send && ok) vm.upload(chat, null, file)
            else {
                file.delete()
                if (send) vm.error = "Запись слишком короткая"
            }
        }
        DialogBox("Идёт запись…", { finish(false) }) {
            Action("Остановить и отправить") { finish(true) }
            Note("Закройте окно, чтобы отменить запись.")
        }
    }
}
