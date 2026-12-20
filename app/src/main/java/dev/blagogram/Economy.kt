package dev.blagogram

import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*

private val categories =
    mapOf(
        "Подарки" to "gift",
        "Имена" to "username",
        "Номера" to "number",
        "Аватары" to "avatar",
        "Стикеры" to "sticker",
        "Фоны" to "background",
        "Эмодзи" to "emoji",
        "Декор" to "decor",
        "Сезон" to "season",
        "Лимитированные" to "limited",
    )

fun amount(s: String) = s.toLongOrNull()?.takeIf { it in 1..1000000000 }

@Composable
fun Economy(vm: Model) {
    when (vm.page) {
        "Маркет",
        "Коллекция" -> Market(vm)
        "Blago" -> Wallet(vm)
        "История" ->
            Scroll {
                Banner(vm.target.s("title"), "ИСТОРИЯ ВЛАДЕНИЯ")
                PriceLine(vm.other.rows())
                vm.other.rows().forEach { r ->
                    Sheet {
                        val seller = r.s("seller")
                        Text(
                            (if (seller != "") "@$seller → " else "Выпуск · ") +
                                "@" +
                                r.s("username")
                        )
                        Note(
                            stamp(r.s("created_at")) +
                                if (r.s("price") != "") " · " + r.s("price") + " Blago" else ""
                        )
                    }
                }
            }
        "Premium" ->
            Scroll {
                Banner("Premium ✦", "BLAGOGRAM")
                Sheet {
                    Title("Ещё больше вашего стиля")
                    Text(
                        "Мятная тема и акцент аватара, значок в профиле, доступ к эксклюзивным предметам и 30 мест в витрине вместо 6."
                    )
                    Note("Один пробный период на 30 дней. Бесплатно, без карты и автопродления.")
                    if (vm.me.b("premium")) Action("Настроить тему") { vm.go("Оформление") }
                    else Action("Активировать пробный период") { vm.doOp("premium") }
                }
            }
    }
}

@Composable
fun Wallet(vm: Model) {
    var who by remember { mutableStateOf(vm.target.s("username")) }
    var value by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf<Obj?>(null) }
    Scroll {
        Banner(vm.home.s("balance") + " Blago", "ДОСТУПНО")
        Sheet {
            Title("Перевод")
            Note("Чтобы получить Blago, сообщите отправителю своё имя @" + vm.me.s("username"))
            Input("Получатель", who) { who = it.trim().removePrefix("@").lowercase() }
            Input("Количество Blago", value) { value = it.filter(Char::isDigit).take(10) }
            Action("Проверить перевод", amount(value) != null && who.isNotEmpty()) {
                confirm = obj("user" to who, "amount" to amount(value), "nonce" to nonce())
            }
        }
        Title("Операции")
        if (vm.other.rows().isEmpty()) Note("Операций пока нет")
        vm.other.rows().forEach { row ->
            val n = row.optLong("delta")
            Sheet {
                Text((if (n > 0) "+" else "") + "$n Blago", fontWeight = FontWeight.Bold)
                val note =
                    when (row.s("reason")) {
                        "owner_reset","owner_set","owner_refund" -> ledgerReason(row.s("reason"))
                        "issue" -> "Начисление"
                        "welcome" -> "Бонус за регистрацию"
                        "regular" -> "Покупка подарка"
                        "buy" -> if (n > 0) "Продажа" else "Покупка"
                        else -> "Перевод"
                    }
                Note(
                    note +
                        " · " +
                        stamp(row.s("created_at")) +
                        if (row.s("username") != "") " · @" + row.s("username") else ""
                )
            }
        }
    }
    confirm?.let { data ->
        DialogBox("Подтверждение", { confirm = null }) {
            Text("Перевести $value Blago пользователю @$who? Отменить перевод нельзя.")
            Action("Перевести", !vm.busy) {
                vm.doOp("sendBlago", data) {
                    value = ""
                    confirm = null
                }
            }
        }
    }
}

@Composable
fun Market(vm: Model) {
    var category by remember { mutableStateOf("Все") }
    var sort by remember { mutableStateOf("Новинки") }
    var selected by remember { mutableStateOf<Obj?>(null) }
    var gift by remember { mutableStateOf<Obj?>(null) }
    var filter by remember { mutableStateOf("") }
    var ceiling by remember { mutableStateOf("") }
    val data =
        vm.other.rows().filter { i -> listOf("art","title","rarity","backdrop","pattern").any { pretty(i.s(it)).contains(filter,true) } && i.optLong("price") <= (ceiling.toLongOrNull()?:Long.MAX_VALUE) }.filter {
            when (category) {
                "Все" -> true
                "Редкие" -> it.s("rarity") !in listOf("Common", "Uncommon")
                "Избранное" -> it.b("favorite")
                else -> it.s("kind") == categories[category]
            }
        }
    val items =
        when (sort) {
            "По цене" -> data.sortedBy { it.optLong("price") }
            "Популярное" -> data.sortedByDescending { it.optInt("likes") }
            else -> data
        }
    LazyVerticalGrid(
        GridCells.Adaptive(144.dp),
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                if (vm.page == "Маркет") {
                    Tile(vm.home.s("balance") + " Blago", "Мой кошелёк", "→") { vm.go("Blago") }
                    Input("Модель, редкость, фон или узор",filter){filter=it}
                    Input("Цена до",ceiling){ceiling=it.filter(Char::isDigit)}
                    Tile("Обмены и рейтинг"){vm.go("Обмены")}
                    Tile("Предложения цены","Входящие и отправленные"){vm.go("Предложения цены")}
                    Tile("Моя коллекция", "Выставить предмет на продажу") {
                        vm.go("Коллекция", vm.me)
                    }
                }
                vm.home.rows("gifts").forEach { g ->
                    Tile("Подарок от " + g.s("name"), "Открыть", "✦") { gift = g }
                }
                Input("Найти предмет", vm.query) { vm.search(it) }
                Chips(listOf("Все", "Избранное", "Редкие") + categories.keys, category) {
                    category = it
                }
                Chips(listOf("Новинки", "Популярное", "По цене"), sort) { sort = it }
                if (items.isEmpty()) Note("Здесь пока нет предметов")
            }
        }
        items(items, key = { it.s("id") }) { i ->
            Surface(Modifier.clip(soft).clickable { selected = i }, shape = soft) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Art(i)
                    Text(
                        (if (i.b("favorite")) "♥ " else "") + itemName(i),
                        fontWeight = FontWeight.Bold,
                    )
                    Note(i.s("rarity") + " · @" + i.s("username"))
                    if (i.s("price") != "")
                        Text(i.s("price") + " Blago", color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
    selected?.let { i -> ItemDialog(vm, i) { selected = null } }
    gift?.let { g ->
        DialogBox("Подарок", { gift = null }) {
            var opened by remember { mutableStateOf(false) }
            AnimatedVisibility(opened, enter = fadeIn() + scaleIn()) {
                Column {
                    Reveal(g)
                    Title(itemName(g))
                }
            }
            if (!opened)
                Action("Открыть подарок") {
                    vm.doOp("open", obj("transfer" to g.s("transfer"))) { opened = true }
                }
        }
    }
}

@Composable
fun ItemDialog(vm: Model, i: Obj, close: () -> Unit) {
    val mine = vm.uid == i.s("uid")
    val listed = i.s("listing") != ""
    var price by remember { mutableStateOf("") }
    var recipient by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    val request = remember { nonce() }
    var sent by remember { mutableStateOf(false) }
    if(sent){
        DialogBox("Отправлено @$recipient",close){ Reveal(i);BetaButton("Готово"){close()} }
        return
    }
    val nft=i.s("art") in designs
    val data=if(i.s("kind")=="gift")showcaseData(vm,"gift",i.s("id")) else Obj()
    fun act(op: String) {
        vm.doOp(
            op,
            obj(
                "item" to i.s("id"),
                "listing" to i.s("listing").ifEmpty { null },
                "nonce" to request,
                "amount" to amount(price),
                "user" to recipient,
            ),
        ) {
            if(op=="show")vm.decorVersion++
            if(op=="gift" && nft)sent=true else close()
        }
    }
    ItemFrame(vm,i,data,close) {
        if(nft && !mine && listed){
            BetaButton(if(confirmation=="buy")"Подтвердить покупку" else "Купить за ◆ "+i.s("price")+" Blago",!vm.busy){
                if(confirmation=="buy")act("buy") else confirmation="buy"
            }
            if(confirmation=="buy"){
                TextButton({confirmation=""}){Text("Отмена")}
                return@ItemFrame
            }
        }
        if(!mine && listed){
            var offer by remember{mutableStateOf("")}
            Input("Предложить свою цену",offer){offer=it.filter(Char::isDigit).take(10)}
            Action("Отправить предложение",!vm.busy && (offer.toLongOrNull()?:0L) in 1L until i.optLong("price")){vm.runAction{
                vm.net.showcase("bid",obj("id" to i.s("listing"),"amount" to offer));close();vm.go("Предложения цены")
            }}
        }
        if(mine && !listed && i.s("art") in regularGifts) Upgrade(vm,i,close)
        if(i.s("kind")=="gift") GiftStats(vm,i,mine,data,close)
        if(!mine && !listed && i.s("kind")=="gift" && i.s("art") !in regularGifts) Action("Предложить обмен"){close();vm.go("Обмены",i)}
        if (i.s("art") in regularGifts) Note("Можно показать в профиле. Продажа и повторная отправка недоступны.")
        else if(!nft) {
            Note(pretty(i.s("backdrop")) + " · " + pretty(i.s("pattern")))
            Note("Коллекция Blagogram · без прав на предмет в других сервисах")
            Note(i.s("rarity") + " · " + i.s("id"))
        }
        if (i.b("exclusive")) Note("Только для Premium ✦")
        if(!nft) TextButton({
            close()
            vm.go("Профиль", obj("id" to i.s("uid")))
        }) {
            Text("Владелец @" + i.s("username"))
        }
        if (confirmation != "") {
            Text(
                when (confirmation) {
                    "buy" -> "Купить за " + i.s("price") + " Blago?"
                    "gift" -> "Передать @$recipient безвозвратно?"
                    else -> "Выставить за $price Blago? Комиссия 5% с округлением вниз."
                }
            )
            Action("Подтвердить", !vm.busy) { act(confirmation) }
        } else {
            if (mine) {
                Action(if (i.b("displayed")) "Скрыть из профиля" else "Показать в профиле") {
                    act("show")
                }
                if (listed) Action("Снять с продажи") { act("cancel") }
                else if (i.b("tradable")) {
                    Input("Цена в Blago", price) { price = it.filter(Char::isDigit).take(10) }
                    Action("Продать", amount(price) != null) { confirmation = "sell" }
                    Input("Имя получателя", recipient) { recipient = it.trim().removePrefix("@") }
                    Action("Подарить", recipient.isNotBlank()) { confirmation = "gift" }
                }
            } else if (listed && !nft)
                Action("Купить · " + i.s("price") + " Blago") { confirmation = "buy" }
            Action(if (i.b("favorite")) "Убрать из избранного" else "В избранное") {
                act("favorite")
            }
            TextButton({
                close()
                vm.go("История", i)
            }) {
                Text("История владения")
            }
        }
    }
}

fun itemName(i: Obj) =
    when (i.s("kind")) {
        "number",
        "username" -> i.s("art")
        else -> i.s("title")
    }
