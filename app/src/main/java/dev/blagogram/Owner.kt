package dev.blagogram

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun OwnerPanel(vm: Model) {
    if (!vm.me.b("owner") || vm.frozen) return
    var user by remember { mutableStateOf("") }
    var account by remember { mutableStateOf<Obj?>(null) }
    var tab by remember { mutableStateOf("Доступ") }
    var value by remember { mutableStateOf("") }
    var model by remember { mutableStateOf("EmeraldPlush") }
    var bg by remember { mutableStateOf("Onyx_Black") }
    var pattern by remember { mutableStateOf("Crown") }
    var confirm by remember { mutableStateOf<Obj?>(null) }
    var notice by remember { mutableStateOf("") }
    fun lookup() {
        val key = user
        vm.doOp("ownerLookup", obj("user" to key)) { if (user == key) account = it }
    }
    Scroll {
        Banner("Владелец", "BLAGOGRAM   /   УПРАВЛЕНИЕ")
        if (notice != "") Sheet { Text(notice, fontWeight = FontWeight.Bold) }
        Sheet {
            Input("Основной @username", user) {
                user = it.trim().removePrefix("@").lowercase().take(24)
                account = null
                notice = ""
                value = ""
            }
            Action("Найти аккаунт", !vm.busy && user.matches(Regex("[a-z][a-z0-9_]{4,23}"))) {
                lookup()
            }
        }
        account?.let { who ->
            Sheet {
                Face(vm, who)
                Title(who.s("name"))
                Text("@" + who.s("username") + "  ·  " + who.s("balance") + " Blago")
                Note(if (who.b("frozen")) "Только чтение" else "Аккаунт активен")
                Chips(listOf("Доступ", "Blago", "Предмет", "Имя", "Номер"), tab) {
                    tab = it
                    value = ""
                }
                fun prepare(op: String, text: String) {
                    confirm =
                        obj(
                            "op" to op,
                            "text" to text,
                            "data" to
                                obj(
                                    "nonce" to nonce(),
                                    "user" to who.s("username"),
                                    "recipient" to who.s("id"),
                                    "value" to value,
                                    "amount" to if (tab == "Blago") amount(value) else null,
                                    "model" to model,
                                    "backdrop" to bg,
                                    "pattern" to pattern,
                                ),
                        )
                }
                when (tab) {
                    "Доступ" ->
                        if (who.s("id") == vm.uid) Note("Свою учётную запись заморозить нельзя.")
                        else if (who.b("frozen"))
                            Action("Снять заморозку") {
                                prepare("unfreeze", "Разрешить изменения и отправку сообщений")
                            }
                        else {
                            Note(
                                "Пользователь сможет читать чаты. Активные объявления будут сняты, звонки завершатся."
                            )
                            Action("Заморозить аккаунт") {
                                prepare("freeze", "Включить режим чтения и снять все объявления")
                            }
                        }
                    "Blago" -> {
                        Input("Количество Blago", value) {
                            value = it.filter { ch -> ch in '0'..'9' }.take(10)
                        }
                        Action("Начислить", amount(value) != null) {
                            prepare("grantBlago", "Начислить $value Blago")
                        }
                    }
                    else -> {
                        val code =
                            when (tab) {
                                "Имя" -> "@" + value.removePrefix("@")
                                "Номер" -> "+" + value.removePrefix("+")
                                else -> model
                            }
                        Art(obj("art" to code, "backdrop" to bg, "pattern" to pattern), true)
                        when (tab) {
                            "Предмет" -> {
                                val group = designs.getValue(model).substringBefore(" · ")
                                val options = series.getValue(group)
                                Note("Серия · " + options.size + " моделей")
                                Chips(series.keys.toList(), group) {
                                    model = series.getValue(it).first()
                                }
                                key(group) {
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        items(options, key = { it }) { option ->
                                            Box(
                                                Modifier.size(86.dp)
                                                    .border(
                                                        2.dp,
                                                        if (option == model)
                                                            MaterialTheme.colorScheme.primary
                                                        else Color.Transparent,
                                                        soft,
                                                    )
                                                    .clickable { model = option }
                                                    .padding(4.dp)
                                            ) {
                                                Art(
                                                    obj(
                                                        "art" to option,
                                                        "backdrop" to bg,
                                                        "pattern" to pattern,
                                                    ),
                                                    square = true,
                                                )
                                            }
                                        }
                                    }
                                }
                                Text(designs.getValue(model), fontWeight = FontWeight.Bold)
                            }
                            "Имя" ->
                                Input("Имя · 2–4 символа", value) {
                                    value = it.removePrefix("@").lowercase().take(4)
                                }
                            "Номер" ->
                                Input("Номер · от +888", value) {
                                    value = it.filter { ch -> ch in '0'..'9' }.take(15)
                                }
                        }
                        Note("Фон")
                        Chips(backdrops.keys.map(::pretty), pretty(bg)) {
                            bg = it.replace(' ', '_')
                        }
                        Note("Узор")
                        Chips(motifs.map(::pretty), pretty(pattern)) {
                            pattern = it.replace(' ', '_')
                        }
                        val valid =
                            when (tab) {
                                "Имя" -> value.matches(Regex("[a-z][a-z0-9_]{1,3}"))
                                "Номер" -> value.matches(Regex("888[0-9]{0,12}"))
                                else -> true
                            }
                        Action("Выдать в коллекцию", valid) {
                            prepare(
                                when (tab) {
                                    "Имя" -> "grantName"
                                    "Номер" -> "grantNumber"
                                    else -> "grantItem"
                                },
                                "Выдать " +
                                    (designs[code] ?: code) +
                                    " · " +
                                    pretty(bg) +
                                    " · " +
                                    pretty(pattern),
                            )
                        }
                        Note(
                            "Цифровой предмет внутри Blagogram. Владение в Telegram и блокчейне не меняется."
                        )
                    }
                }
            }
        }
        Title("Последние действия")
        vm.other.rows().forEach { row ->
            Sheet {
                Text(row.getJSONObject("details").s("label") + " · @" + row.s("username"))
                Note(stamp(row.s("created_at")))
            }
        }
    }
    confirm?.let { dialog ->
        val data = dialog.getJSONObject("data")
        DialogBox("Подтверждение", { if (!vm.busy) confirm = null }) {
            Text("@" + data.s("user"), fontWeight = FontWeight.Bold)
            Text(dialog.s("text") + "?")
            Action("Подтвердить", !vm.busy) {
                vm.doOp(dialog.s("op"), data) {
                    notice = "Готово · " + it.s("label") + " · @" + data.s("user")
                    confirm = null
                    account = null
                    value = ""
                }
            }
        }
    }
}

@Composable
fun OwnerBinding(vm: Model) {
    var expanded by remember { mutableStateOf(false) }
    if (vm.me.b("owner"))
        Tile("Панель владельца", "Аккаунты, Blago и коллекции", "→") { vm.go("Управление") }
    else if (!vm.me.b("ownerAssigned")) {
        TextButton({ expanded = !expanded }) { Text("Настройка владельца сервера") }
        if (expanded)
            Sheet {
                Text(
                    "Только для создателя проекта. Скопируйте команду в SQL Editor своего Supabase. Убедитесь, что это ваш аккаунт @" +
                        vm.me.s("username") +
                        "."
                )
                SelectionContainer { Text("select private.bind_owner('" + vm.uid + "'::uuid);") }
                Note("Не выполняйте команды для чужого ID. После привязки нажмите «Обновить».")
            }
    }
}
