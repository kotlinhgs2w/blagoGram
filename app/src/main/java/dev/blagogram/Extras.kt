package dev.blagogram

import android.app.KeyguardManager
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView

val extraPages=listOf("Предложения цены","Истории","Избранное","Мой профиль","Обмены","Промокоды","Управление сервисом")

fun Model.extra(op:String,p:Obj=Obj(),done:(Obj)->Unit={})=runAction {
    val r=net.plus(op,p.put("nonce",nonce()))
    done(r)
    android.widget.Toast.makeText(net.app,r.s("note").ifBlank{"Готово"},android.widget.Toast.LENGTH_SHORT).show()
    refresh()
}
@Composable
fun plusData(vm:Model,op:String,id:String=vm.uid):Obj {
    var state by remember(op,id){mutableStateOf(Obj())}
    LaunchedEffect(op,id,vm.page){
        try {state=vm.net.plus(op,obj("id" to id))}
        catch(e:Exception){state=obj("failed" to true)}
    }
    return state
}
@Composable
fun AnimatedBody(value:String){
    if(value in listOf("🔥","❤️","😂","👏","👍","⭐","💎","🎁","✦")){
        val pulse=rememberInfiniteTransition(label="emoji")
        val scale by pulse.animateFloat(.85f,1.08f,infiniteRepeatable(tween(720),RepeatMode.Reverse),label="size")
        Text(value,Modifier.scale(scale),fontSize=32.sp)
    }else Text(value)
}
@Composable
fun CircleClip(vm:Model,path:String){
    var file by remember(path){mutableStateOf("")}
    if(file.isEmpty()) TextButton({vm.runAction{file=vm.net.download(path).path}}){Text("▶ Видео")}
    else key(file){AndroidView(factory={ctx-> VideoView(ctx).apply {
        setVideoPath(file);setOnPreparedListener{start()};setOnClickListener{if(isPlaying) pause() else start()}
    }},modifier=Modifier.size(206.dp).clip(CircleShape))}
}
@Composable
fun PriceLine(rows:List<Obj>){
    val prices=rows.mapNotNull{it.s("price").toFloatOrNull()}.reversed()
    if(prices.size<2)return
    val ink=MaterialTheme.colorScheme.primary
    Sheet{
        Note("История продаж · Blago от "+prices.min().toLong()+" до "+prices.max().toLong())
        Canvas(Modifier.fillMaxWidth().height(64.dp)){
            fun point(i:Int)=Offset(i*size.width/prices.lastIndex,size.height*(prices.max()-prices[i])/(prices.max()-prices.min()).coerceAtLeast(1f))
            for(i in 1..prices.lastIndex)drawLine(ink,point(i-1),point(i),4f)
        }
    }
}
@Composable
fun Upgrade(vm:Model,item:Obj,close:()->Unit){
    var confirm by remember{mutableStateOf(false)}
    val settings=plusData(vm,"prices")
    val flag=upgradeFlag(item.s("art"))
    if(!settings.has(flag)){
        Note(if(settings.b("failed"))"Не удалось проверить доступность улучшения" else "Проверяем доступность улучшения…")
        return
    }
    if(!settings.b(flag)){Note("Улучшение этой категории выключено");return}
    if(!confirm) BetaButton("Улучшить · 1 000 Blago"){confirm=true}
    else {
        Note("Подарок навсегда заменится случайной коллекционной моделью. Номер сохранится.")
        if(vm.home.optLong("balance")<1000L)Note("Недостаточно Blago для улучшения")
        BetaButton("Подтвердить за 1 000 Blago",!vm.busy && vm.home.optLong("balance")>=1000L){vm.extra("upgrade",obj("id" to item.s("id"),"price" to 1000)){vm.decorVersion++;close()}}
    }
}
@Composable
fun Extras(vm:Model){
    if(vm.page=="Избранное"){SavedRoom(vm);return}
    if(vm.page=="Предложения цены"){PriceOffers(vm);return}
    if(vm.page=="Мой профиль"){ ShowcaseEditor(vm);return }
    if(vm.page=="Управление сервисом" && (!vm.me.b("owner") || vm.frozen)) return
    var reload by remember{mutableIntStateOf(0)}
    val state=key(reload){plusData(vm,when(vm.page){
        "Мой профиль"->"info";"Обмены"->"offers";"Истории"->"feed";"Управление сервисом"->"stats";else->"settings"
    })}
    fun submit(op:String,p:Obj=Obj()){vm.extra(op,p){reload++}}
    var value by remember{mutableStateOf("")}
    Scroll{
        if(state.b("failed")){
            Sheet{Note("Нет связи с сервисом Blagogram. Проверьте сеть и обновление базы данных.");Action("Повторить"){reload++}}
            return@Scroll
        }
        if(state.length()==0){CircularProgressIndicator();return@Scroll}
        when(vm.page){
            "Промокоды"->Sheet{
                Input("Промокод",value){value=it.trim()}
                var receipt by remember{mutableStateOf("")}
                BetaButton("Активировать",value.isNotBlank() && !vm.busy){vm.extra("redeem",obj("code" to value.trim())){receipt=it.s("note");value=""}}
                if(receipt.isNotBlank())Text(receipt,color=MaterialTheme.colorScheme.primary)
            }
            "Истории"->StoryList(vm,state){reload++}
            "Обмены"->{
                if(vm.id.isNotBlank())Sheet{
                    Title("В обмен на "+itemName(vm.target))
                    Note("Выберите свой подарок. После согласия получателя обмен завершится автоматически.")
                    state.rows("mine").forEach{r->Tile(r.s("title")+" #"+r.s("edition"),"Предложить"){vm.extra("offer",obj("id" to vm.id,"give" to r.s("item"))){vm.back()}}}
                }
                Sheet{Title("Предложения");Note("Чтобы предложить обмен, откройте коллекционный подарок в чужом профиле. Срок предложения — сутки.")}
                state.rows().forEach{r->Sheet{
                    Text("@"+r.s("username")+" предлагает "+r.s("a")+" за "+r.s("b"))
                    if(r.b("incoming"))Action("Принять обмен"){submit("accept",r)}
                    TextButton({submit("cancel",r)}){Text("Отменить")}
                }}
                Sheet{Title("Топ коллекций");state.rows("top").forEach{r->Text("@"+r.s("username")+"   ·   "+r.s("n"))}}
            }
            "Управление сервисом" -> OwnerTools(vm,state){reload++}
        }
        TextButton({reload++}){Text("Обновить")}
    }
}
@Composable
fun StoryList(vm:Model,state:Obj,refresh:()->Unit){
    var caption by remember{mutableStateOf("")}
    var file by remember{mutableStateOf("")}
    var contacts by remember{mutableStateOf(false)}
    val media=rememberLauncherForActivityResult(OpenDocument()){uri->if(uri!=null)vm.runAction{
        file=if(vm.net.app.contentResolver.getType(uri)?.startsWith("image/")==true)
            vm.net.uploadPhoto(preparePhoto(vm.net.app.contentResolver,uri,false))
        else vm.net.upload(uri).s("path")
    }}
    Sheet{
        Title("Новая история")
        Input("Текст",caption){caption=it.take(500)}
        Chips(listOf("❤️","🔥","💎","🎁","⭐"),""){caption=(caption+it).take(500)}
        TextButton({media.launch(arrayOf("image/*","video/mp4"))}){Text(if(file.isEmpty())"Фото или MP4 до 15 МБ" else "Медиа добавлено ✓")}
        SwitchLine("Только моим контактам",contacts){contacts=it}
        Action("Опубликовать на 24 часа",caption.isNotBlank()||file.isNotBlank()){
            vm.extra("story",obj("body" to caption,"path" to file,"restricted" to contacts)){caption="";file="";refresh()}
        }
    }
    var viewing by remember{mutableStateOf(vm.id)}
    val rows=state.rows()
    if(viewing.isNotBlank())TextButton({viewing=""}){Text("Все истории")}
    rows.filter{viewing==""||it.s("id")==viewing}.forEach{r->key(r.s("id")){Sheet{
        Text("@"+r.s("username")+"  ·  "+stamp(r.s("created_at")))
        var opened by remember{mutableStateOf(r.b("mine")||vm.id==r.s("id"))}
        if(opened){
        LaunchedEffect(Unit){if(!r.b("mine"))runCatching{vm.net.plus("view",obj("id" to r.s("id")))}}
        if(r.s("mime")=="video/mp4")CircleClip(vm,r.s("path"))
        else if(r.s("path")!="")Photo(vm,r.s("path"),Modifier.fillMaxWidth().height(280.dp))
        AnimatedBody(r.s("body"))
        }
        if(r.b("mine")){
            var viewers by remember{mutableStateOf(false)}
            TextButton({viewers=!viewers}){Text("Кто смотрел")}
            if(viewers)Note(showcaseData(vm,"views",r.s("id")).rows().joinToString{ "@"+it.s("username") }.ifEmpty{"Нет данных"})
            Note((if(r.b("archived"))"Архив · " else "")+"Просмотры "+r.s("views")+" · ❤️ "+r.s("likes"))
            TextButton({vm.extra("pinStory",obj("id" to r.s("id"))){refresh()}}){Text(if(r.b("pinned"))"Открепить" else "Закрепить после 24 часов")}
            TextButton({vm.extra("removeStory",obj("id" to r.s("id"))){refresh()}}){Text("Удалить")}
        }else{
            if(!opened)TextButton({opened=true}){Text("Открыть историю")}
            Row{
                TextButton({vm.extra("like",obj("id" to r.s("id"))){refresh()}}){Text("❤️ "+r.s("likes"))}
                TextButton({vm.create("dm",obj("user" to r.s("username")))}){Text("Написать")}
            }
        }
    }}}
}
@Composable
fun Announcement(vm:Model){
    val a=vm.home.s("news")
    if(a.isNotBlank())Box(Modifier.fillMaxWidth().padding(12.dp).clip(soft).background(MaterialTheme.colorScheme.primary.copy(.09f)).padding(15.dp)){
        Column{Text("Объявление Blagogram",color=MaterialTheme.colorScheme.primary);Spacer(Modifier.height(4.dp));Text(a)}
    }
}
@Composable
fun TimerSheet(vm:Model,chat:String,draft:String,close:()->Unit,sent:()->Unit){
    val queue=plusData(vm,"queue",chat)
    var minutes by remember{mutableStateOf("60")}
    DialogBox("Отложенные сообщения",close){
        Note("Текст отправится при первом обновлении чатов любым участником после указанного времени.")
        if(draft.isNotBlank()){
            Text(draft.take(100))
            Input("Через сколько минут",minutes){minutes=it.filter(Char::isDigit).take(5)}
            Action("Отложить",(minutes.toIntOrNull()?:0) in 1..43200){
                vm.extra("schedule",obj("id" to chat,"minutes" to minutes,"body" to draft)){sent()}
            }
        }else Note("Напишите текст в чате и нажмите на часы рядом с отправкой.")
        queue.rows().forEach{r->
            Tile(r.s("body").ifBlank{"Автоудаление"},stamp(r.s("date")),"Отменить"){
                vm.extra("untimer",obj("id" to r.s("id"))){close()}
            }
        }
    }
}

@Composable
private fun OwnerTools(vm: Model, state: Obj, refresh: () -> Unit) {
    var mode by remember { mutableStateOf("") }
    Sheet {
        Text("Аккаунты · " + state.s("users"))
        Text("Сообщения · " + state.s("messages"))
        Editions(vm)
    }
    GroupCard {
        Shortcut(Icons.Default.Star, Color(0xFF0BA990), "Бонус за регистрацию",
            state.s("bonus") + " Blago для новых аккаунтов") { mode = "Бонус" }
        Shortcut(presentIcon, Color(0xFFFF9228), "Цены подарков", "Стоимость в Blago") { mode = "Цена" }
        Shortcut(Icons.Default.Add, Color(0xFF3998E7), "Создать промокод", "Одноразовое начисление Blago") { mode = "Создать код" }
        Shortcut(Icons.Default.Favorite, Color(0xFFDB538A), "Выдать Premium", "От 1 до 12 месяцев") { mode = "Premium" }
    }
    Sheet{
        Title("Улучшение в NFT")
        Note("Стоимость улучшения · 1 000 Blago")
        listOf("regular_upgrade" to "Обычные подарки","special_upgrade" to "Неулучшенные подарки").forEach { (flag,label) ->
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Text(label,Modifier.weight(1f))
                Switch(checked=state.b(flag),enabled=state.has(flag) && !vm.busy,onCheckedChange={on->
                    vm.extra("admin",obj("mode" to "upgrade_switch","value" to flag,"amount" to if(on)1 else 0)){refresh()}
                })
            }
        }
    }
    GroupCard {
        Shortcut(Icons.Default.Lock, Color(0xFFE55754), "Временный бан", "Заблокировать или снять бан") { mode = "Бан" }
        Shortcut(Icons.Default.Edit, Color(0xFF7956D9), "Объявление", state.s("news").take(48).ifBlank{"Для всех пользователей"}) { mode = "Объявление" }
    }
    Sheet {
        Title("Промокоды")
        if(state.rows("coupons").isEmpty())Note("Промокодов пока нет")
        val clipboard=androidx.compose.ui.platform.LocalClipboardManager.current
        state.rows("coupons").forEach{c->
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Column(Modifier.weight(1f)){
                    Text(c.s("code"))
                    Note(c.s("amount")+" Blago · "+if(c.b("used"))"Использован" else "Доступен")
                }
                if(!c.b("used")) TextButton({clipboard.setText(androidx.compose.ui.text.AnnotatedString(c.s("code")))}){Text("Копировать")}
            }
        }
    }
    Sheet {
        Title("Последние жалобы")
        if (state.rows().isEmpty()) Note("Жалоб пока нет")
        state.rows().forEach { Text("@"+it.s("username")+" · "+it.s("reason")) }
    }
    if (mode.isEmpty()) return
    var value by remember(mode) { mutableStateOf(if(mode=="Объявление")state.s("news") else "") }
    var number by remember(mode) { mutableStateOf(if(mode=="Бонус")state.s("bonus") else "") }
    val title = when(mode) {
        "Цена" -> "Цена подарка"
        "Бонус" -> "Бонус за регистрацию"
        "Создать код" -> "Создать промокод"
        "Premium" -> "Выдать Premium"
        "Бан" -> "Временный бан"
        else -> "Объявление"
    }
    DialogBox(title, { mode = "" }) {
        when (mode) {
            "Цена" -> {
                val gifts = regularGifts.values.toList()
                Chips(gifts.map { it.title },regularGifts[value]?.title.orEmpty()) { name ->
                    value = gifts.first { it.title == name }.key
                    number = ""
                }
            }
            "Бонус" -> Note("Только для новых аккаунтов")
            "Объявление" -> {
                Input("Текст для всех", value, lines = 4) { value = it.take(500) }
                Note("Пустой текст уберёт объявление.")
            }
            "Создать код" -> Input("Промокод от 4 символов", value) { value = it.take(80) }
            else -> Input("@username", value) { value = it.trim().removePrefix("@").take(24) }
        }
        if (mode != "Объявление") {
            val label = when(mode) {
                "Бан" -> "Часы, 0 для снятия"
                "Premium" -> "Срок в месяцах"
                else -> "Blago"
            }
            if(mode=="Бан" && number!="0")Note("При блокировке завершатся все сессии пользователя.")
            Input(label,number) { number = it.filter { c -> c in '0'..'9' }.take(7) }
        }
        val n = number.toIntOrNull() ?: -1
        val valid = when(mode) {
            "Бан" -> value.isNotBlank() && n in 0..8760
            "Premium" -> value.isNotBlank() && n in 1..12
            "Бонус" -> n in 0..1000000
            "Цена" -> value in regularGifts && n in 1..1000000
            "Создать код" -> value.trim().length >= 4 && n in 1..1000000
            else -> true
        }
        val action = when {
            mode == "Бан" && n == 0 -> "Снять бан"
            mode == "Бан" -> "Заблокировать"
            mode == "Объявление" && value.isBlank() -> "Убрать объявление"
            mode == "Объявление" -> "Опубликовать"
            else -> "Применить"
        }
        BetaButton(action,valid && !vm.busy) {
            vm.extra("admin",obj("mode" to mode,"value" to value,"amount" to number)) {
                mode = ""
                refresh()
            }
        }
    }
}
