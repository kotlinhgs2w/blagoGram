package dev.blagogram

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*

@Composable
fun GiftRecipients(vm: Model) {
    val times = vm.home.rows("chats").filter { it.s("kind") == "dm" }
        .associate { it.s("peer_id") to it.s("updated") }
    val q = vm.query
    val people = vm.other.rows().sortedWith(compareByDescending<Obj> { it.s("username").equals(q,true) }
        .thenByDescending { times[it.s("id")].orEmpty() })
    Scroll {
        SearchPill(q,"Найти по @username") { vm.search(it.trimStart().removePrefix("@").take(100)) }
        if (vm.me.s("username").contains(q,true) || vm.me.s("name").contains(q,true)) GroupCard {
            Text("Это вы", Modifier.padding(16.dp,10.dp),color=MaterialTheme.colorScheme.primary)
            Tile(vm.me.s("name"),"Купить подарок себе",leading={ Face(vm,vm.me,44) },person=vm.me) {
                vm.go("Купить подарок",vm.me)
            }
        }
        GroupCard {
            Text(if(q.isBlank()) "Контакты" else "Результаты поиска",Modifier.padding(16.dp,10.dp),
                color=MaterialTheme.colorScheme.primary)
            if (!vm.other.has("rows")) LinearProgressIndicator(Modifier.fillMaxWidth())
            else if (people.isEmpty()) Box(Modifier.padding(16.dp)) {
                Note(if (q.isBlank()) "Введите юзернейм получателя в поиске" else "Никого не нашли")
            }
            people.forEach { p ->
                Tile(p.s("name"),"@"+p.s("username"),leading={Face(vm,p,44)},person=p) {
                    if(p.b("frozen"))vm.error=freezeText else vm.go("Купить подарок",p)
                }
            }
        }
    }
}

@Composable
fun GiftPicker(vm: Model) {
    val target = vm.target
    val prices = plusData(vm,"prices")
    val recipient = target.s("username")
    val self = vm.uid == target.s("id")
    val balance = vm.home.optLong("balance")
    var tab by remember { mutableStateOf("Обычные") }
    var purchase by remember { mutableStateOf<StandardGift?>(null) }
    var transfer by remember { mutableStateOf<Obj?>(null) }
    var receipt by remember { mutableStateOf("") }
    var delivered by remember { mutableStateOf<Obj?>(null) }
    delivered?.let{ g-> DialogBox(receipt,{delivered=null}){
        Reveal(g)
        Action("Готово"){delivered=null}
    }}
    val owned = vm.other.rows().filter {
        it.s("uid")==vm.uid && it.b("tradable") && it.s("listing").isEmpty() && it.s("kind")=="gift"
    }
    LazyVerticalGrid(columns=GridCells.Fixed(3),contentPadding=PaddingValues(12.dp),
        horizontalArrangement=Arrangement.spacedBy(7.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        item(span={ GridItemSpan(maxLineSpan) }) {
            Column(Modifier.fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally,
                verticalArrangement=Arrangement.spacedBy(7.dp)) {
                Box(Modifier.fillMaxWidth()) {
                    Box(Modifier.align(Alignment.Center)) { Face(vm,target,74) }
                    Text("$balance Blago",Modifier.align(Alignment.TopEnd)
                        .background(MaterialTheme.colorScheme.surface,CircleShape).padding(10.dp,7.dp),
                        fontWeight=FontWeight.Bold,fontSize=13.sp)
                }
                AccountLabel(target,if(self) "Подарок себе" else "Для @$recipient",size=21.sp,weight=FontWeight.Bold)
                Note("Получатель сможет показать подарок в профиле.")
                Chips(if(self) listOf("Обычные","Неулучшенные") else listOf("Обычные","Коллекционные"),tab) { tab=it }
                if (receipt.isNotBlank()) Text(receipt,color=MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(4.dp))
            }
        }
        if (tab!="Коллекционные") {
            val special=tab=="Неулучшенные"
            if(special)item(span={GridItemSpan(maxLineSpan)}){
                Note(if(prices.b("special_upgrade")) "Купите подарок себе и улучшите его в профиле до случайного NFT за 1 000 Blago." else "Доступна покупка себе. Улучшение сейчас недоступно.")
            }
            items(regularGifts.values.filter{(it.key in specialKeys)==special}.map { it.copy(cost=prices.optInt(it.key,it.cost)) },key={it.key}) { gift ->
                Column(Modifier.clip(soft).background(MaterialTheme.colorScheme.surface)
                    .clickable(enabled=!vm.busy) { purchase=gift }.padding(5.dp,6.dp,5.dp,12.dp),
                    horizontalAlignment=Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().aspectRatio(1f)) { Art(obj("art" to gift.key),square=true) }
                    if(special)Text(gift.title,fontSize=12.sp,maxLines=2)
                    Text("${gift.cost} Blago",Modifier.background(Color(0xFFFFEBC1),CircleShape).padding(9.dp,4.dp),
                        fontWeight=FontWeight.SemiBold,fontSize=12.sp,lineHeight=16.sp,color=Color(0xFF995000))
                }
            }
        } else {
            item(span={ GridItemSpan(maxLineSpan) }) {
                if (!vm.other.has("rows")) LinearProgressIndicator(Modifier.fillMaxWidth())
                else if (owned.isEmpty()) Action("Нет подарков · Открыть маркет") { vm.go("Маркет") }
                else Note("Выберите подарок из своей коллекции. Предметы на продаже нужно сначала снять с продажи.")
            }
            items(owned,key={it.s("id")}) { gift ->
                Column(Modifier.clip(soft).clickable(enabled=!vm.busy) { transfer=gift }) {
                    Box(Modifier.fillMaxWidth().aspectRatio(1f)) { Art(gift,square=true) }
                    Note(gift.s("description").ifEmpty { itemName(gift) })
                }
            }
        }
    }
    purchase?.let { gift ->
        val token=remember(gift.key,target.s("id")) { nonce() }
        DialogBox(gift.title,{ if(!vm.busy) purchase=null }) {
            if(gift.key in regularGifts)SpecialPreview(gift.key) else Art(obj("art" to gift.key))
            Text(if(self) "Вы покупаете подарок себе" else "Получатель @$recipient")
            Note(if(gift.key !in specialKeys)"Обычный подарок нельзя перепродать или передать повторно."
                else if(prices.b("special_upgrade"))"После покупки можно улучшить в случайный NFT за 1 000 Blago."
                else "Улучшение для этой категории выключено.")
            if (balance<gift.cost) Text("Не хватает ${gift.cost-balance} Blago",color=MaterialTheme.colorScheme.error)
            Action((if(self) "Купить" else "Подарить")+" за ${gift.cost} Blago",!vm.busy && balance>=gift.cost) {
                vm.runAction {
                    vm.net.buyGift(gift,target.s("id"),token)
                    purchase=null
                    delivered=obj("art" to gift.key)
                    receipt=if(self) "Подарок в вашей коллекции" else "Подарок отправлен @$recipient"
                    vm.refresh()
                }
            }
        }
    }
    transfer?.let { gift ->
        val token=remember(gift.s("id"),recipient) { nonce() }
        DialogBox("Отправить подарок",{ if(!vm.busy) transfer=null }) {
            Reveal(gift)
            Text(itemName(gift)+" · "+gift.s("description"))
            Note("После отправки предмет перейдёт в коллекцию получателя. Отменить передачу нельзя.")
            Action("Подарить @$recipient",!vm.busy && !self) {
                vm.doOp("gift",obj("item" to gift.s("id"),"user" to recipient,"nonce" to token)) {
                    transfer=null
                    delivered=gift
                    receipt="Подарок отправлен @$recipient"
                }
            }
        }
    }
}
