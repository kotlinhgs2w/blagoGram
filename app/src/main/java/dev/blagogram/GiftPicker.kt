package dev.blagogram

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp

@Composable
fun GiftPicker(vm: Model) {
    var recipient by remember { mutableStateOf(vm.target.s("username")) }
    var selected by remember { mutableStateOf<Obj?>(null) }
    var sent by remember { mutableStateOf("") }
    val gifts = vm.other.rows().filter {
        it.s("uid") == vm.uid && it.b("tradable") && it.s("listing").isEmpty() && it.s("kind") == "gift"
    }
    Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Input("Кому · @username",recipient) { recipient = it.trim().removePrefix("@").lowercase().take(24) }
        if (sent.isNotEmpty()) Text(sent, color = MaterialTheme.colorScheme.primary)
        Note("Выберите подарок из своей коллекции. Предметы на продаже нужно сначала снять с продажи.")
        if (!vm.other.has("rows")) LinearProgressIndicator(Modifier.fillMaxWidth())
        else if (gifts.isEmpty()) {
            Text("Нет доступных подарков")
            Action("Открыть маркет") { vm.go("Маркет") }
        }
        LazyVerticalGrid(columns = GridCells.Adaptive(100.dp), horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(gifts,key = { it.s("id") }) { gift ->
                Column(Modifier.clip(soft).clickable(enabled = !vm.busy) { selected = gift }) {
                    Box(Modifier.fillMaxWidth().aspectRatio(1f)) { Art(gift, square = true) }
                    Note(gift.s("description").ifEmpty { itemName(gift) })
                }
            }
        }
    }
    selected?.let { gift ->
        val token = remember(gift.s("id"),recipient) { nonce() }
        DialogBox("Отправить подарок", { if (!vm.busy) selected = null }) {
            Art(gift)
            Text(itemName(gift) + " · " + gift.s("description"))
            Input("Получатель",recipient) { recipient = it.trim().removePrefix("@").lowercase().take(24) }
            Note("После отправки предмет перейдёт в коллекцию получателя. Отменить передачу нельзя.")
            Action("Подарить @$recipient", !vm.busy && recipient != vm.me.s("username") &&
                recipient.matches(Regex("[a-z][a-z0-9_]{4,23}"))) {
                val name = recipient
                vm.doOp("gift",obj("item" to gift.s("id"),"user" to name,"nonce" to token)) {
                    selected = null
                    sent = "Подарок отправлен @$name"
                }
            }
        }
    }
}
