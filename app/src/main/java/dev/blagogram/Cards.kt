package dev.blagogram

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

private val finishes = linkedMapOf(
    "gold" to listOf(0xFFFFCF50,0xFFAA5906,0xFFFFCF42),
    "sky" to listOf(0xFF85D5FF,0xFF176DDE,0xFF7FCDFF),
    "violet" to listOf(0xFFA359FD,0xFF5821C8,0xFFE599FF),
    "onyx" to listOf(0xFF646978,0xFF17191E,0xFF505461),
    "gem" to listOf(0xFF48BEFD,0xFF6554DC,0xFFFF8ED8),
)
private val styles = listOf("Золото","Небо","Аметист","Оникс","Опал")

@Composable
fun ProfileCard(vm: Model, own: Boolean, p: Obj) {
    val data = vm.other.optJSONObject("card")
    val shown = data?.b("published") == true
    if (!own && !shown) return
    var opened by remember(p.s("id")) { mutableStateOf(false) }
    val balance = if (own) vm.home.s("balance") else data?.s("balance").orEmpty()
    Box(Modifier.fillMaxWidth(),contentAlignment = Alignment.Center) {
        Text("Баланс  ◆  $balance Blago  ›",
            Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(.12f))
                .clickable { opened = true }.padding(horizontal = 14.dp,vertical = 6.dp),
            color = MaterialTheme.colorScheme.primary,fontWeight = FontWeight.SemiBold,fontSize = 14.sp)
    }
    if (!opened) return
    var style by remember(data?.s("style")) { mutableStateOf(data?.s("style").orEmpty().ifEmpty { "gem" }) }
    val supports = data?.has("stickers") == true
    val editor = remember(p.s("id"), supports) { StickerEditor(data?.decals().orEmpty()) }
    Dialog(onDismissRequest = { opened = false },properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.widthIn(max = 480.dp).fillMaxWidth(.94f).heightIn(max = 700.dp),shape = soft) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Карта Blago",Modifier.weight(1f),style = MaterialTheme.typography.titleLarge)
                    TextButton({ opened = false }) { Text("Закрыть") }
                }
                val paints = finishes.getValue(style).map { Color(it) }
                Box(Modifier.fillMaxWidth().heightIn(min = 175.dp).clip(soft).background(Brush.linearGradient(paints))
                    .border(1.dp,Color.White.copy(.4f),soft)) {
                    Canvas(Modifier.matchParentSize()) {
                        for (i in 1..13) {
                            val c = Offset(size.width*((i*37)%101)/101f,size.height*((i*67)%103)/103f)
                            val d = if (i%3==0) 4.dp.toPx() else 2.dp.toPx()
                            drawLine(Color.White.copy(.52f),c-Offset(0f,d),c+Offset(0f,d),2f)
                            drawLine(Color.White.copy(.52f),c-Offset(d,0f),c+Offset(d,0f),2f)
                        }
                    }
                    Column(Modifier.fillMaxWidth().padding(start=16.dp,top=16.dp,bottom=16.dp,end=60.dp)) {
                        Text("BLAGO     •     "+style.uppercase(),color=Color.White,fontSize=11.sp,letterSpacing=2.sp)
                        Text("◆ $balance BLAGO",color=Color.White,fontWeight=FontWeight.Bold,fontSize=20.sp)
                        Text("@"+p.s("username"),color=Color.White,fontWeight=FontWeight.Medium)
                        Spacer(Modifier.height(38.dp))
                        val serial = data?.s("number").orEmpty()
                        Text(if(serial.isBlank()) "Предпросмотр" else "BLAGO  "+serial.padStart(12,'0').chunked(4).joinToString("  "),
                            color=Color.White,fontSize=12.sp,fontWeight=FontWeight.SemiBold)
                    }
                    StickerCanvas(if (own) editor.layers else data?.decals().orEmpty(),
                        if (own && supports && !vm.busy) editor else null,Modifier.matchParentSize())
                }
                if (own) Column(Modifier.weight(1f,fill=false).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    if (data == null) Note(if (vm.other.has("collection")) "Карты недоступны. Проверьте обновление 012 и подключение." else "Загрузка…")
                    else {
                        Chips(styles,styles[finishes.keys.indexOf(style)]) { style=finishes.keys.elementAt(styles.indexOf(it)) }
                        if (supports) StickerTools(editor,vm.other.rows("collection"))
                        else Note("Для наклеек установите обновление базы 012.")
                        Note(if (shown) "Баланс виден другим пользователям." else
                            "После публикации всем вошедшим пользователям будет виден ваш текущий баланс Blago.")
                        fun save(publish: Boolean) {
                            vm.runAction {
                                if (supports && publish) vm.net.saveStickers(style,editor.payload())
                                else vm.net.card(vm.uid,style,publish)
                                opened = false
                                vm.refresh()
                            }
                        }
                        Action(if (shown) "Сохранить оформление" else "Добавить карту в профиль", !vm.busy) { save(true) }
                        if (shown) TextButton({ save(false) },enabled = !vm.busy) { Text("Скрыть карту и баланс") }
                    }
                }
            }
        }
    }
}
