package dev.blagogram

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.res.stringResource

@Composable
fun Contacts(vm: Model) {
    Scroll {
        Input("Имя, @username или номер", vm.query) { vm.search(it.removePrefix("@")) }
        if (vm.other.rows().isEmpty())
            Note(
                if (vm.query.isBlank()) "Введите имя, чтобы добавить контакт."
                else "Совпадений пока нет"
            )
        vm.other.rows().forEach { p ->
            Tile(
                p.s("name") + (if (p.b("premium")) " ✦" else ""),
                "@" + p.s("username"),
                if (p.b("contact")) "✓" else "",
                { Face(vm, p) },
            ) {
                vm.go("Профиль", p)
            }
        }
    }
}

@Composable
fun Profile(vm: Model) {
    val own = vm.page == "Я" || vm.uid == vm.id
    val p = if (own) vm.me else vm.other
    if (p.s("id") == "") {
        Note("Загрузка профиля…")
        return
    }
    val name = p.s("username")
    val id = obj("id" to p.s("id"))
    var report by remember { mutableStateOf(false) }
    Scroll {
        Sheet {
            Face(vm, p, 82)
            Title(p.s("name") + if (p.b("premium")) " ✦" else "")
            Note("@" + name + "   " + p.s("status"))
            if (p.s("bio") != "") Text(p.s("bio"))
        }
        if (own) {
            if (p.b("owner")) OwnerBinding(vm)
            Banner(vm.home.s("balance") + " Blago", "МОЙ БАЛАНС")
            Tile("Кошелёк", "Перевод и история операций", "→") { vm.go("Blago") }
            Tile(
                "Premium",
                if (p.b("premium")) "Пробный период активен" else "Темы и расширенная коллекция",
                "✦",
            ) {
                vm.go("Premium")
            }
            Tile("Изменить профиль", "Фото, описание, приватность") { vm.go("Настройки") }
        } else {
            Action("Написать") { vm.create("dm", obj("user" to name)) }
            DialButtons(vm, p)
            Tile(if (p.b("contact")) "Убрать из контактов" else "Добавить в контакты") {
                vm.doOp("contact", id)
            }
            Tile("Перевести Blago") { vm.go("Blago", p) }
        }
        Tile("Коллекция", if (own) "Подарки, имена и номера" else "Выставлено в профиле", "→") {
            vm.go("Коллекция", p)
        }
        if (!own) TextButton({ report = true }) { Text("Пожаловаться") }
    }
    if (report)
        DialogBox("Жалоба", { report = false }) {
            var reason by remember { mutableStateOf("") }
            Input("Причина", reason, lines = 4) { reason = it.take(500) }
            Action("Отправить", reason.isNotBlank()) {
                vm.doOp("report", id.put("body", reason)) { report = false }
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
    var avatar by remember { mutableStateOf<Uri?>(null) }
    val photo = rememberLauncherForActivityResult(OpenDocument()) { avatar = it }
    Scroll {
        Sheet {
            Note("Оформление")
            val themes =
                listOf("Система", "Светлая", "Тёмная") +
                    if (p.b("premium")) listOf("Мята ✦") else emptyList()
            Chips(themes, themes.getOrElse(vm.theme) { themes.first() }) {
                vm.setStyle(themes.indexOf(it))
            }
        }
        Sheet {
            Face(vm, p, 66)
            TextButton({ photo.launch(arrayOf("image/jpeg", "image/png", "image/webp")) }) {
                Text(if (avatar == null) "Выбрать фото" else "Фото выбрано")
            }
            Input("Имя", name) { name = it.take(60) }
            Input("Статус", status) { status = it.take(60) }
            Input("О себе", bio, lines = 4) { bio = it.take(300) }
            SwitchLine("Показывать в общем поиске", visible) { visible = it }
            SwitchLine("Личные сообщения и звонки только от контактов", contacts) { contacts = it }
            if (p.b("premium")) SwitchLine("Мятный аватар ✦", accent) { accent = it }
            Action(stringResource(R.string.save), name.isNotBlank() && !vm.busy) {
                vm.runAction {
                    val path = avatar?.let { vm.net.upload(it).s("path") }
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
                    vm.back()
                }
            }
        }
        WallpaperSettings(vm)
        OwnerBinding(vm)
        Tile("Активные сессии") { vm.go("Сессии") }
        TextButton({ vm.logout() }) { Text(stringResource(R.string.logout)) }
    }
}
