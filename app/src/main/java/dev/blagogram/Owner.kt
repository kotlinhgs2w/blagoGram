package dev.blagogram

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal fun splitHandles(input:String):List<String> =
    input.lowercase().split(Regex("[,;\\s]+")).filter{it.isNotBlank()}.map{it.removePrefix("@")}

internal fun validHandles(names:List<String>) =
    names.size in 1..10 && names.distinct().size==names.size && names.all { it.matches(Regex("[a-z][a-z0-9_]{1,3}")) }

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
        GroupCard {
            Shortcut(Icons.Default.Settings,Color(0xFF7056BC),"Управление сервисом","Бонусы, цены, Premium и модерация") {
                vm.go("Управление сервисом")
            }
        }
        GroupCard {
            Shortcut(presentIcon,Color(0xFF5686DC),"Архив изъятий","Вернуть NFT или списанные Blago") { vm.go("Баланс и NFT") }
            Shortcut(Icons.Default.Person,violet,"Моя коллекция","Управление моими NFT"){ vm.go("Баланс и NFT",obj("id" to vm.uid,"username" to vm.me.s("username"),"start" to "NFT")) }
        }
        Title("Управление аккаунтом")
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
                AccountLabel(who, who.s("name"), size = 22.sp, weight = FontWeight.Bold)
                Text("@" + who.s("username") + "  ·  " + who.s("balance") + " Blago")
                Note(if (who.b("frozen")) "Только чтение" else "Аккаунт активен")
                BetaButton("Баланс и NFT"){ vm.go("Баланс и NFT",who) }
                Chips(listOf("Доступ", "Бейджи", "Blago", "Предмет", "Имя", "Номер"), tab) {
                    tab = it
                    value = ""
                }
                val names=remember(value){splitHandles(value)}
                fun prepare(op: String, text: String, mode: String = "") {
                    confirm =
                        obj(
                            "op" to op,
                            "text" to text,
                            "data" to
                                obj(
                                    "nonce" to nonce(),
                                    "mode" to mode,
                                    "user" to who.s("username"),
                                    "recipient" to who.s("id"),
                                    "value" to if(op=="grantName") names.joinToString(",") else value,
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
                    "Бейджи" -> {
                        if (!who.has("badge_status")) {
                            Note("Для выдачи бейджей выполните обновление 010 в Supabase.")
                        } else {
                            val current = who.s("badge_status")
                            Note("Галочка и SCAM заменяют друг друга.")
                            if (current != "verified") Action("Выдать галочку") {
                                prepare("badge", "Отметить аккаунт как проверенный", "verified")
                            }
                            if (current != "scam") Action("Установить SCAM") {
                                prepare("badge", "Показать всем предупреждение SCAM", "scam")
                            }
                            if (current.isNotEmpty()) Action(if (current == "verified") "Снять галочку" else "Снять SCAM") {
                                prepare("badge", "Снять текущий статус", "clear")
                            }
                            HorizontalDivider()
                            Input("Свой бейдж", value) { value = it.take(12) }
                            Note("До 12 символов · русские и латинские буквы, цифры, дефис и подчёркивание")
                            if (validBadge(value))
                                AccountLabel(obj("custom_badge" to value), who.s("name"))
                            Action("Установить бейдж", validBadge(value)) {
                                prepare("badge", "Установить бейдж «$value»", "custom")
                            }
                            if (who.s("custom_badge").isNotEmpty()) Action("Снять бейдж") {
                                prepare("badge", "Убрать текстовый бейдж", "remove")
                            }
                        }
                    }
                    "Blago" -> {
                        Action("Управление балансом и история"){ vm.go("Баланс и NFT",who) }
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
                                "Имя" -> "@" + names.firstOrNull().orEmpty()
                                "Номер" -> "+" + value.removePrefix("+")
                                else -> model
                            }
                        val preview=obj("art" to code, "backdrop" to bg, "pattern" to pattern)
                        if(tab=="Предмет" && code.startsWith("B8")) NftHero(preview) else Art(preview,true)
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
                            "Имя" -> {
                                val owned=who.rows("handles").map{it.s("art")}
                                if(owned.isNotEmpty()){
                                    Note("Владелец @"+who.s("username"))
                                    SelectionContainer { Text(owned.joinToString("  ")) }
                                }
                                Input("Коллекционные имена",value,lines=4){value=it}
                                Note("До 10 имён через пробел, запятую или с новой строки. Например, @sky @ice @neo.")
                                when {
                                    names.size>10 -> Note("За один раз можно выдать до 10 имён.")
                                    names.distinct().size!=names.size -> Note("Уберите повторяющиеся имена.")
                                    names.any{"@"+it in owned} -> Note("Одно из имён уже есть у пользователя.")
                                    names.isNotEmpty() && !validHandles(names) -> Note("Нужно от 2 до 4 символов. Сначала латинская буква, дальше буквы, цифры или _.")
                                    names.isNotEmpty() -> Text(names.joinToString("  "){"@$it"},color=MaterialTheme.colorScheme.primary)
                                }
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
                                "Имя" -> validHandles(names) && who.rows("handles").none{it.s("art").removePrefix("@") in names}
                                "Номер" -> value.matches(Regex("888[0-9]{0,12}"))
                                else -> true
                            }
                        Action(if(tab=="Имя")"Выдать имена · "+names.size else "Выдать в коллекцию", valid && !vm.busy) {
                            prepare(
                                when (tab) {
                                    "Имя" -> "grantName"
                                    "Номер" -> "grantNumber"
                                    else -> "grantItem"
                                },
                                "Выдать " +
                                    (if(tab=="Имя")names.joinToString(", "){"@$it"} else designs[code] ?: code) +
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
        GroupCard {
            Shortcut(Icons.Default.Person,violet,"Панель владельца","Аккаунты, коллекции и настройки Beta") {
                vm.go("Управление")
            }
        }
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
