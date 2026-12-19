package dev.blagogram

import android.Manifest
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.ui.unit.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.shape.CircleShape
import java.io.File

@Composable
fun Chats(vm: Model) {
    var filter by remember { mutableStateOf("Все") }
    var search by remember { mutableStateOf("") }
    val chats =
        vm.home.rows("chats").filter {
            it.b("archived") == (filter == "Архив") &&
                when (filter) {
                    "Группы" -> it.s("kind") == "group"
                    "Каналы" -> it.s("kind") == "channel"
                    else -> true
                } &&
                (it.s("title") + " @" + it.s("peer") + " " + it.s("last")).contains(search, true)
        }
    val surface = MaterialTheme.colorScheme.surface
    val accent = MaterialTheme.colorScheme.primary
    val recent = vm.home.rows("chats").filter { !it.b("archived") && it.s("kind") == "dm" }
        .sortedByDescending { it.s("updated") }.take(12)
    var menuOpen by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(surface)) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = if (vm.frozen) 12.dp else 150.dp)) {
            item {
                Row(Modifier.fillMaxWidth().padding(start = 18.dp,end = 6.dp,top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("Blagogram", color = accent, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                    Text("BETA",Modifier.padding(start = 7.dp).background(accent.copy(.1f),CircleShape)
                        .padding(horizontal = 7.dp, vertical = 1.dp),color = accent, fontSize = 10.sp,
                        lineHeight = 16.sp,fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    if (!vm.frozen) IconButton({ vm.go("Поиск людей") }) {
                        Icon(Icons.Default.Search,"Поиск людей")
                    }
                    Box {
                        IconButton({ menuOpen = true }) { Icon(Icons.Default.MoreVert,"Меню") }
                        DropdownMenu(menuOpen, { menuOpen = false }) {
                            DropdownMenuItem({ Text("Обновить") }, { menuOpen = false; vm.refresh() })
                            if (!vm.frozen) {
                                listOf("Истории","Звонки","Маркет","Blago","Настройки").forEach { dest ->
                                    DropdownMenuItem({ Text(dest) }, { menuOpen = false; vm.go(dest) })
                                }
                            }
                        }
                    }
                }
            }
            if (search.isEmpty() && filter == "Все" && vm.home.s("news").isNotBlank()) item { Announcement(vm) }
            if (search.isEmpty() && filter == "Все" && !vm.frozen) item {
                StoryStrip(vm)
                LazyRow(contentPadding = PaddingValues(horizontal = 8.dp,vertical = 6.dp)) {
                    item {
                        RecentFace(vm,vm.me,"Истории") { vm.go("Истории") }
                    }
                    items(recent,key = { it.s("id") }) { c ->
                        RecentFace(vm,c,c.s("title")) { vm.go("room",c) }
                    }
                }
            }
            item {
                Column(Modifier.padding(12.dp,8.dp),verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    SearchPill(search,"Поиск чатов") { search = it }
                    Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.onSurface.copy(.045f),
                        CircleShape).horizontalScroll(rememberScrollState()).padding(3.dp)) {
                        listOf("Все","Группы","Каналы","Архив").forEach { tab ->
                            val on = filter == tab
                            Text(if(tab == "Все") "Все чаты" else tab,
                                Modifier.clip(CircleShape).background(if(on) accent.copy(.13f) else Color.Transparent)
                                    .clickable { filter = tab }.padding(13.dp,6.dp),
                                color = if(on) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 13.sp,fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
            val saved=filter=="Все" && "Избранное".contains(search,true)
            if(saved)item(key="saved"){SavedRow(vm)}
            if (chats.isEmpty() && !saved) item {
                Column(Modifier.fillMaxWidth().padding(24.dp),horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(when {
                        vm.me.length()==0 -> "Подключение…"
                        search.isNotEmpty() -> "Ничего не найдено"
                        filter == "Все" -> "Здесь пока тихо"
                        else -> "Папка пуста"
                    }, fontWeight = FontWeight.SemiBold,fontSize = 18.sp)
                    if (!vm.frozen) TextButton({ vm.go("Поиск людей") }) { Text("Найти собеседника") }
                }
            }
            items(chats, key = { it.s("id") }) { c ->
                val draft = remember(c.s("id")) { vm.net.vault.read("draft/" + vm.uid + "/" + c.s("id")) }
                val time = stamp(c.s("updated"))
                val unread = unreadLabel(c.optInt("unread"))
                Row(Modifier.fillMaxWidth().clickable { vm.go("room",c) }.padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                    Face(vm,c,54)
                    Column(Modifier.weight(1f)) {
                        Row(Modifier.fillMaxWidth().padding(top = 12.dp),verticalAlignment = Alignment.CenterVertically) {
                            AccountLabel(c,c.s("title"),Modifier.weight(1f),size = 16.sp,weight = FontWeight.Bold)
                            Text((if (c.b("pinned")) "◆ " else "") +
                                if (time.take(5) == stamp(java.time.Instant.now().toString()).take(5)) time.takeLast(5)
                                else time.take(5),fontSize = 12.sp,color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row(Modifier.fillMaxWidth().padding(top = 3.dp,bottom = 12.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(if (draft.isNotBlank()) "Черновик · $draft" else c.s("last").ifBlank {
                                when (c.s("kind")) { "channel" -> "Канал"; "group" -> "Группа"; else -> "Начать диалог" }
                            },Modifier.weight(1f),maxLines = 1,overflow = TextOverflow.Ellipsis,
                                color = if(draft.isNotBlank()) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 15.sp)
                            if (unread.isNotEmpty()) Text(unread,Modifier.background(accent,CircleShape)
                                .padding(horizontal = 7.dp,vertical = 1.dp),color = MaterialTheme.colorScheme.onPrimary,
                                fontWeight = FontWeight.Bold,fontSize = 12.sp,lineHeight = 17.sp)
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(.07f))
                    }
                }
            }
        }
        if (!vm.frozen) FloatingActionButton(
            onClick = { vm.go("Новое сообщение") },
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp,bottom = dockSpace),
            shape = CircleShape, containerColor = accent,contentColor = MaterialTheme.colorScheme.onPrimary
        ) { Icon(Icons.Default.Add,"Новое сообщение") }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun Room(vm: Model) {
    var recording by remember{mutableStateOf("")}
    LaunchedEffect(vm.id,vm.enabled){
        while(vm.enabled && !vm.frozen){
            recording=runCatching{vm.net.showcase("listening",obj("id" to vm.id)).s("username")}.getOrDefault("")
            kotlinx.coroutines.delay(4300)
        }
    }
    val c = vm.home.rows("chats").firstOrNull { it.s("id") == vm.id } ?: vm.target
    val owner = c.s("creator") == vm.uid
    val write = !vm.frozen && !c.b("peer_frozen") && (c.s("kind") != "channel" || owner)
    val chat = vm.id
    val touch=androidx.compose.ui.platform.LocalHapticFeedback.current
    val key = "draft/" + vm.uid + "/" + chat
    var draft by remember { mutableStateOf(vm.net.vault.read(key)) }
    var selected by remember { mutableStateOf<Obj?>(null) }
    var reply by remember { mutableStateOf<Obj?>(null) }
    var edit by remember { mutableStateOf<Obj?>(null) }
    var menu by remember { mutableStateOf(false) }
    var stickers by remember{mutableStateOf(false)}
    val video=rememberLauncherForActivityResult(StartActivityForResult()){res->if(res.resultCode==android.app.Activity.RESULT_OK)res.data?.data?.let{vm.upload(chat,it)}}
    fun capture(){runCatching{video.launch(android.content.Intent(android.provider.MediaStore.ACTION_VIDEO_CAPTURE).putExtra(android.provider.MediaStore.EXTRA_DURATION_LIMIT,30).putExtra(android.provider.MediaStore.EXTRA_SIZE_LIMIT,15000000L).putExtra(android.provider.MediaStore.EXTRA_VIDEO_QUALITY,0))}.onFailure{vm.error="Камера недоступна"}}
    val permit=rememberLauncherForActivityResult(RequestPermission()){if(it)capture() else vm.error="Нет доступа к камере"}
    var timers by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Obj?>(null) }
    var forward by remember { mutableStateOf<Obj?>(null) }
    val messages = vm.room.rows("messages")
    val grouped=remember(messages){
        val result=mutableListOf<MutableList<Obj>>()
        for(m in messages){
            val last=result.lastOrNull()
            val f=m.s("filename")
            if(last!=null && last.size<10 && f.startsWith("Album-") && m.s("mime").startsWith("image/") &&
                last.first().s("mime").startsWith("image/") && last.first().s("filename")==f && last.first().s("sender")==m.s("sender") && m.s("body").isBlank()) last.add(m)
            else result.add(mutableListOf(m))
        }
        result
    }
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
    val gallery = rememberLauncherForActivityResult(GetMultipleContents()) { uris ->
        if (uris.isNotEmpty()) {
            val replyId = reply?.s("id")
            vm.runAction {
                val filename=if(uris.size>1)"Album-"+nonce()+".jpg" else "Фото.jpg"
                for(uri in uris.take(10)){
                val path = vm.net.uploadPhoto(preparePhoto(vm.net.app.contentResolver,uri,false))
                vm.enqueue(obj("chat" to chat,"path" to path,"file" to filename,"reply" to replyId)) }
                reply = null
            }
        }
    }
    LaunchedEffect(messages.lastOrNull()?.s("id")) {
        if (messages.isNotEmpty()) list.scrollToItem(grouped.size)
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
                        if(recording!="")"@$recording записывает голосовое…" else if (typing != "") "$typing печатает…"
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
        if(c.b("peer_frozen"))Text("❄️  Аккаунт заморожен · чат доступен только для чтения",Modifier.padding(12.dp),color=MaterialTheme.colorScheme.primary)
        if (searching) Input("Поиск в переписке", vm.query) { vm.search(it) }
        if (vm.room.s("pins") != "")
            Text("◆ " + vm.room.s("pins"), Modifier.padding(10.dp), maxLines = 2)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (vm.wallpaper != "") { Backdrop(vm.wallpaper, vm.motif, true);if(vm.net.prefs.getBoolean("drift",false))Drift() }
            LazyColumn(
                Modifier.fillMaxSize(),
                state = list,
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item {
                    if (messages.size == 75)
                        TextButton({
                            vm.highlight = ""
                            vm.before = messages.first().s("created_at")
                            vm.refresh()
                        }) {
                            Text("Ранее")
                        }
                    if (vm.before != "")
                        TextButton({
                            vm.highlight = ""
                            vm.before = ""
                            vm.refresh()
                        }) {
                            Text("К последним")
                        }
                }
                items(grouped, { it.first().s("id") }) { album ->
                    val m=album.first()
                    val mine = m.s("sender") == vm.uid
                    val color =
                        if (mine) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surface
                    Row(
                        Modifier.fillMaxWidth().animateItem(),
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
                                .then(if (vm.highlight == m.s("id")) Modifier.border(2.dp,violet,soft) else Modifier)
                                .pointerInput(write,m.s("id")) {
                                    var dx=0f
                                    detectHorizontalDragGestures(onDragStart={dx=0f},onDragEnd={
                                        if(write && dx < -60.dp.toPx()){touch.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress);reply=m;edit=null}
                                    }){_,drag->dx+=drag}
                                }
                                .combinedClickable(enabled = !vm.frozen,onDoubleClick={vm.doOp("react",obj("id" to m.s("id"),"chat" to chat,"emoji" to "❤️"))},onClick = { selected = m }, onLongClick = { selected = m })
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
                            when {
                                album.size>1 -> Column{album.chunked(2).forEach{pair->Row{pair.forEach{photo->
                                    key(photo.s("id")){ ChatImage(vm,photo,true){if(!vm.frozen)selected=photo} }
                                }}}}
                                m.s("mime")=="video/mp4" -> CircleClip(vm,m.s("path"))
                                m.s("mime").startsWith("image/") -> ChatImage(vm,m) { if (!vm.frozen) selected = m }
                                m.s("mime").startsWith("audio/") -> AudioBubble(vm,m)
                                m.s("path") != "" -> TextButton({ vm.openFile(m) }) { Text("↗ " + m.s("filename")) }
                            }
                            if (m.s("body") != "") AnimatedBody(m.s("body"))
                            linkPattern.find(m.s("body"))?.let { link ->
                                TextButton({ vm.follow(link.value) }) { Text("Открыть сообщение ↗") }
                            }
                            if (m.s("path").isNotEmpty() && !vm.frozen) TextButton({ selected = m }) {
                                Text("•••  Действия")
                            }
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
                if (edit == null && draft.isBlank()) IconButton(
                    { gallery.launch("image/*") }, enabled = !vm.busy, modifier = Modifier.width(38.dp)
                ) { PhotoGlyph("Выбрать фото") }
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
                if(draft.isNotBlank() && edit==null)TextButton({timers=true},modifier=Modifier.width(43.dp),contentPadding=PaddingValues(0.dp)){Text("◷",fontSize=24.sp)}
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
                else if (edit == null) Recorder(vm, chat)
            }
        }
    }
    if (vm.frozen) return
    if(stickers) Stickers(vm,chat){stickers=false}
    if(timers) TimerSheet(vm,chat,draft,{timers=false},{clear();timers=false})
    if (menu)
        DialogBox(c.s("title"), { menu = false }) {
            if(write) Action("Видеокружок"){menu=false;permit.launch(Manifest.permission.CAMERA)}
            if(write) Action("Стикеры"){menu=false;stickers=true}
            if(write) Action("Отложенные сообщения"){menu=false;timers=true}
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
        ModalBottomSheet(onDismissRequest = { selected = null },
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha=if(vm.glass) .93f else 1f),
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .background(Brush.linearGradient(listOf(Color(0x285A94FF),Color(0x267949CE))))
                .padding(horizontal = 24.dp,vertical = 8.dp)) {
                val p = obj("id" to m.s("id"), "chat" to chat)
                Chips(listOf("❤️", "👍", "🔥", "👏", "😂"), "") {
                    vm.doOp("react", p.put("emoji", it))
                    selected = null
                }
                MenuLine("В избранное") { vm.extra("save",obj("id" to m.s("id"))); selected=null }
                if (write) MenuLine("Ответить") { reply = m; edit = null; selected = null }
                CopyOptions(vm,m) { selected = null }
                MenuLine("Переслать") { forward = m; selected = null }
                val author = m.s("sender") == vm.uid
                val manage = author || (owner && c.s("kind") != "dm")
                if (manage) MenuLine(if (m.b("pinned")) "Открепить" else "Закрепить") {
                    vm.doOp("pin", p)
                    selected = null
                }
                if (author && write) MenuLine("Изменить") {
                    edit = m
                    reply = null
                    draft = m.s("body")
                    selected = null
                }
                Regex("@[a-z][a-z0-9_]{4,23}").findAll(m.s("body")).take(5).forEach { match ->
                    MenuLine("Открыть " + match.value) {
                        selected = null
                        vm.go("Контакты")
                        vm.search(match.value.drop(1))
                    }
                }
                if (manage) MenuLine("Удалить",danger = true) { deleting = m; selected = null }
            }
        }
    }
    deleting?.let { m ->
        DialogBox("Удалить у всех?", { deleting = null }) {
            Text("Отменить действие нельзя.")
            Action("Удалить",!vm.busy) {
                vm.doOp("delete",obj("id" to m.s("id"),"chat" to chat)) { deleting = null }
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
                        vm.forwardTo(it.s("id"),m)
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
    var handsFree by remember { mutableStateOf(false) }
    LaunchedEffect(recorder){
        while(recorder!=null){
            runCatching{vm.net.showcase("record",obj("id" to chat))}
            kotlinx.coroutines.delay(4500)
        }
    }
    fun beginRecording() {
        if (recorder!=null) return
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
    }
    fun stopRecording(send:Boolean) {
        val active=recorder?:return
        val ok=runCatching { active.stop() }.isSuccess
        active.release()
        recorder=null
        if(send && ok)vm.upload(chat,null,file)
        else {file.delete();if(send)vm.error="Запись слишком короткая"}
    }
    val grant=rememberLauncherForActivityResult(RequestPermission()){ok->
        if(ok){handsFree=true;beginRecording()}else vm.error="Нужен доступ к микрофону"
    }
    DisposableEffect(Unit) {
        onDispose {
            recorder?.release()
            if (recorder != null) file.delete()
        }
    }
    Text(if(recorder==null)"Голос" else "●",Modifier.pointerInput(vm.busy){
        if(!vm.busy)detectTapGestures(onPress={
            if(vm.net.app.checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=android.content.pm.PackageManager.PERMISSION_GRANTED){
                grant.launch(Manifest.permission.RECORD_AUDIO)
            }else{
                handsFree=false
                val start=android.os.SystemClock.elapsedRealtime()
                beginRecording()
                val released=tryAwaitRelease()
                if(released && android.os.SystemClock.elapsedRealtime()-start<350) handsFree=true
                else stopRecording(released)
            }
        })
    }.padding(12.dp),color=MaterialTheme.colorScheme.primary)
    if(handsFree)recorder?.let { r ->
        fun finish(send:Boolean)=stopRecording(send)
        var seconds by remember { mutableIntStateOf(0) }
        LaunchedEffect(r) {
            while (true) {
                kotlinx.coroutines.delay(1000)
                seconds++
            }
        }
        DialogBox("Запись · %02d:%02d".format(seconds/60,seconds%60), { finish(false) }) {
            Action("Остановить и отправить") { finish(true) }
            Note("Закройте окно, чтобы отменить запись.")
        }
    }
}

@Composable
private fun RecentFace(vm: Model, p: Obj, label: String, click: () -> Unit) {
    Column(Modifier.width(72.dp).clip(soft).clickable(onClick = click),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.border(2.dp, Brush.linearGradient(listOf(violet,Color(0xFF22C8A6))),
            CircleShape).padding(4.dp)) { Face(vm,p,48) }
        Text(label,Modifier.padding(horizontal = 3.dp),maxLines = 1,
            overflow = TextOverflow.Ellipsis,fontSize = 12.sp,fontWeight = FontWeight.Medium)
    }
}
