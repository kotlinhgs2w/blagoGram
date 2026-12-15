package dev.blagogram

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*

internal val peoplePages = setOf("Новое сообщение", "Поиск людей", "Новая группа", "Новый канал")

internal fun peopleQuery(raw: String) = raw.trim().removePrefix("@").trim().take(100)

internal fun memberNames(raw: String) = raw.split(',', ' ', '\n')
    .map { it.trim().removePrefix("@").lowercase() }.filter { it.isNotBlank() }.distinct()

private val groupIcon by lazy {
    ImageVector.Builder("Group", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = androidx.compose.ui.graphics.SolidColor(Color.White)) {
            moveTo(8f,4f)
            curveTo(3f,4f,3f,12f,8f,12f); curveTo(13f,12f,13f,4f,8f,4f)
            moveTo(16f,5f)
            curveTo(12f,5f,12f,12f,16f,12f); curveTo(20.5f,12f,20.5f,5f,16f,5f)
            moveTo(1f,20f); verticalLineTo(18f)
            curveTo(1f,12f,15f,12f,15f,18f); verticalLineTo(20f); close()
            moveTo(14f,14f); curveTo(20f,13f,23f,15f,23f,18f)
            verticalLineTo(20f); horizontalLineTo(17f); curveTo(17f,16f,16f,15f,14f,14f); close()
        }
    }.build()
}

private val broadcastIcon by lazy {
    ImageVector.Builder("Channel", 24.dp, 24.dp, 24f, 24f).apply {
        path(fill = androidx.compose.ui.graphics.SolidColor(Color.White)) {
            moveTo(3f,9f); horizontalLineTo(8f); verticalLineTo(16f); horizontalLineTo(3f)
            curveTo(1f,14f,1f,11f,3f,9f); close()
            moveTo(9f,9f); lineTo(19f,4f); verticalLineTo(21f); lineTo(9f,16f); close()
            moveTo(5f,17f); horizontalLineTo(9f); lineTo(10f,21f); horizontalLineTo(7f); close()
            moveTo(20f,9f); curveTo(24f,10f,24f,15f,20f,16f); close()
        }
    }.build()
}

@Composable
internal fun People(vm: Model) {
    val page = vm.page
    val global = page == "Поиск людей"
    val channel = page == "Новый канал"
    val creating = channel || page == "Новая группа"
    val palette = MaterialTheme.colorScheme
    val focus = remember { FocusRequester() }
    var title by rememberSaveable { mutableStateOf("") }
    var members by rememberSaveable { mutableStateOf("") }
    var recent by rememberSaveable { mutableStateOf(true) }
    val chosen = memberNames(members)
    val q = vm.query
    var inputText by remember { mutableStateOf(q) }
    val times = vm.home.rows("chats").filter { it.s("kind") == "dm" }
        .associate { it.s("peer_id") to it.s("updated") }
    val people = vm.other.rows().sortedWith(compareBy<Obj> {
        val user = it.s("username")
        when {
            !global -> 0
            user.equals(q, true) -> 0
            user.startsWith(q, true) -> 1
            user.contains(q, true) -> 2
            else -> 3
        }
    }.thenByDescending { if (!global && recent) times[it.s("id")].orEmpty() else "" }
        .thenBy { it.s("name").lowercase() })
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton({ vm.back() }, Modifier.background(palette.surface, CircleShape)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack,"Назад")
            }
            if (global) {
                Box(Modifier.weight(1f).padding(start = 8.dp).background(palette.surface, CircleShape)) {
                    SearchPill(inputText,"Имя или @username",Modifier.focusRequester(focus)) {
                        inputText = it.take(101)
                        val input = peopleQuery(inputText)
                        if (input != q) vm.search(input)
                    }
                }
                LaunchedEffect(Unit) { focus.requestFocus() }
            } else {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(page, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1,
                        overflow = TextOverflow.Ellipsis)
                }
                if (creating) Spacer(Modifier.size(48.dp)) else {
                    IconButton({ vm.go("Поиск людей") }, Modifier.background(palette.surface, CircleShape)) {
                        Icon(Icons.Default.Search,"Поиск людей")
                    }
                }
            }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 16.dp)) {
            if (!global && !creating) item {
                GroupCard {
                    Shortcut(groupIcon, Color(0xFF179EE9), "Создать группу") { vm.go("Новая группа") }
                    Shortcut(broadcastIcon, Color(0xFF36B854), "Создать канал") { vm.go("Новый канал") }
                }
                Spacer(Modifier.height(12.dp))
            }
            if (creating) item {
                GroupCard {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Input(if (channel) "Название канала" else "Название группы",title) { title = it.take(80) }
                        Input("Участники через запятую",members, lines = 3) { members = it }
                        Note("Выберите контакты или введите @username. Участников можно добавить позже.")
                        Action(if (channel) "Создать канал" else "Создать группу",title.isNotBlank() && !vm.busy) {
                            vm.create(if (channel) "channel" else "group",
                                obj("title" to title.trim(), "members" to chosen.joinToString(",")))
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            item {
                Row(Modifier.fillMaxWidth().background(palette.surface,
                    androidx.compose.foundation.shape.RoundedCornerShape(topStart = 19.dp, topEnd = 19.dp))
                    .padding(horizontal = 16.dp).heightIn(min = 45.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(if (global) "Глобальный поиск" else "Мои контакты",Modifier.weight(1f),
                        color = palette.primary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    if (!global) TextButton({ recent = !recent }) {
                        Text(if (recent) "Сначала недавние" else "По имени")
                    }
                }
            }
            if (people.isEmpty()) item {
                Box(Modifier.fillMaxWidth().background(palette.surface).padding(16.dp)) {
                    when {
                        global && q.isBlank() -> Note("Введите имя или @username пользователя Blagogram.")
                        vm.offline -> TextButton({ vm.refresh() }) { Text("Повторить поиск") }
                        !vm.other.has("rows") -> LinearProgressIndicator(Modifier.fillMaxWidth())
                        global -> Note("Пользователи не найдены")
                        creating -> Note("В контактах пока никого нет")
                        else -> TextButton({ vm.go("Поиск людей") }) { Text("Найти собеседника") }
                    }
                }
            }
            items(people, key = { it.s("id") }) { person ->
                val user = person.s("username")
                val selected = user.lowercase() in chosen
                Row(Modifier.fillMaxWidth().background(palette.surface).clickable(enabled = !vm.busy) {
                    when {
                        global -> vm.go("Профиль", person)
                        creating -> members = (if (selected) chosen - user.lowercase() else chosen + user)
                            .joinToString(", ") { "@$it" }
                        else -> vm.create("dm", obj("user" to user))
                    }
                }.padding(horizontal = 14.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Face(vm,person,46)
                    Column(Modifier.weight(1f)) {
                        AccountLabel(person,person.s("name"),size = 16.sp,weight = FontWeight.Bold)
                        Text(if (global) "@$user" else person.s("status").ifBlank { "@$user" },
                            color = if (global) palette.primary else palette.onSurfaceVariant,
                            fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (creating) Checkbox(selected,onCheckedChange = null)
                }
            }
            item { Spacer(Modifier.fillMaxWidth().height(13.dp).background(palette.surface,
                androidx.compose.foundation.shape.RoundedCornerShape(bottomStart = 19.dp,bottomEnd = 19.dp))) }
        }
    }
}
