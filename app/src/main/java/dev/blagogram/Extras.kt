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

val extraPages=listOf("Истории","Избранное","Мой профиль","Обмены","Промокоды","Защита","Панель Beta")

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
fun Unlock(vm:Model){
    val manager=LocalContext.current.getSystemService(KeyguardManager::class.java)
    val auth=rememberLauncherForActivityResult(StartActivityForResult()){if(it.resultCode==android.app.Activity.RESULT_OK)vm.locked=false}
    Box(Modifier.fillMaxSize().padding(24.dp),contentAlignment=Alignment.Center){
        Action("Разблокировать Blagogram"){
            val intent=manager.createConfirmDeviceCredentialIntent("Blagogram","Подтвердите вход")
            if(intent!=null)auth.launch(intent) else if(!manager.isDeviceSecure) vm.locked=false
        }
    }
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
fun PremiumPlans(vm:Model){
    var user by remember{mutableStateOf(vm.me.s("username"))}
    var months by remember{mutableStateOf("1")}
    val cost=mapOf("1" to 500,"3" to 1200,"6" to 2000,"12" to 3500)
    var confirm by remember{mutableStateOf(false)}
    Sheet{
        AnimatedBody("✦")
        Input("Получатель @username",user){user=it.trim().removePrefix("@")}
        Note("Срок в месяцах")
        Chips(cost.keys.toList(),months){months=it}
        Action("Premium за "+cost[months]+" Blago",user.isNotBlank()){confirm=true}
    }
    if(confirm)DialogBox("Premium для @$user",{confirm=false}){
        Note("$months мес. · без автопродления")
        Action("Списать "+cost[months]+" Blago",!vm.busy){vm.extra("subscribe",obj("user" to user,"months" to months)){confirm=false}}
    }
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
    if(!confirm) Action("Улучшить · 50 Blago"){confirm=true}
    else {
        Note("Подарок навсегда заменится случайной коллекционной моделью. Номер сохранится.")
        Action("Подтвердить за 50 Blago",!vm.busy){vm.extra("upgrade",obj("id" to item.s("id"))){close()}}
    }
}
@Composable
fun PlusProfile(vm:Model,p:Obj,own:Boolean){
    val info=plusData(vm,"info",p.s("id"))
    if(info.has("since")){
        Sheet{
            info.optJSONObject("star")?.let { star ->
                Row(verticalAlignment=Alignment.CenterVertically){ Box(Modifier.size(68.dp)){Art(star)}; Spacer(Modifier.width(10.dp)); Text(star.s("title")+" #"+star.s("edition")) }
                if(own)TextButton({vm.extra("feature"){vm.back()}}){Text("Снять закрепление")}
            }
            if(info.s("since").isNotBlank()) Note("Blagogram · "+info.s("since"))
            if(info.s("birth").isNotBlank())Text("🎂 "+info.s("birth"))
            if(info.s("channel").isNotBlank())Text("📣 "+info.s("channel"))
            if(info.s("path").isNotBlank())AudioBubble(vm,info)
            if(own)TextButton({vm.go("Мой профиль")}){Text("Настроить")}
            else TextButton({vm.extra("block",obj("id" to p.s("id"))){vm.back()}}){Text("Заблокировать")}
        }
    }
}
@Composable
fun Extras(vm:Model){
    if(vm.page=="Панель Beta" && (!vm.me.b("owner") || vm.frozen)) return
    var reload by remember{mutableIntStateOf(0)}
    val state=key(reload){plusData(vm,when(vm.page){
        "Мой профиль"->"info";"Обмены"->"offers";"Истории"->"feed";"Избранное"->"saved";"Панель Beta"->"stats";else->"settings"
    })}
    fun submit(op:String,p:Obj=Obj()){vm.extra(op,p){reload++}}
    var value by remember{mutableStateOf("")}
    Scroll{
        if(state.b("failed")){
            Sheet{Note("Нет связи с сервисом Beta 7. Проверьте сеть и обновление базы данных.");Action("Повторить"){reload++}}
            return@Scroll
        }
        if(state.length()==0){CircularProgressIndicator();return@Scroll}
        when(vm.page){
            "Защита"->{
                val manager=LocalContext.current.getSystemService(KeyguardManager::class.java)
                var lock by remember{mutableStateOf(vm.net.prefs.getBoolean("lock",false))}
                Sheet{
                    SwitchLine("Блокировка при выходе",lock){
                        if(it && !manager.isDeviceSecure)vm.error="Сначала настройте блокировку экрана Android"
                        else {lock=it;vm.net.prefs.edit().putBoolean("lock",it).apply()}
                    }
                    Note("Используется системная защита Android. После возврата потребуется разблокировка.")
                    Action("Активные сессии"){vm.go("Сессии")}
                }
                Sheet{Title("Чёрный список");Note("Блокируйте в профиле. Нажмите на имя здесь для разблокировки.")
                    state.rows().forEach{r->Tile("@"+r.s("username"),"Разблокировать"){submit("unblock",r)}}
                }
            }
            "Промокоды"->Sheet{
                Input("Промокод",value){value=it.trim()}
                Action("Активировать",value.isNotEmpty()){submit("redeem",obj("code" to value))}
            }
            "Мой профиль"->{
                var birthday by remember(state){mutableStateOf(state.s("birth"))}
                var channel by remember(state){mutableStateOf(state.s("channel"))}
                var path by remember(state){mutableStateOf(state.s("path"))}
                val music=rememberLauncherForActivityResult(GetContent()){uri->if(uri!=null)vm.runAction{path=vm.net.upload(uri).s("path")}}
                Sheet{
                    Note("Эти данные будут видны в профиле. Можно указать день рождения, название канала или любимую музыку.")
                    Input("День рождения",birthday){birthday=it.take(30)}
                    Input("Личный канал",channel){channel=it.take(60)}
                    Action(if(path.isBlank())"Выбрать MP3" else "Заменить музыку"){music.launch("audio/mpeg")}
                    if(path.isNotBlank())TextButton({path=""}){Text("Убрать музыку")}
                    Action("Сохранить"){submit("profile",obj("birth" to birthday,"channel" to channel,"path" to path))}
                }
            }
            "Избранное"->{
                Sheet{Input("Заметка для себя",value){value=it};Action("Сохранить",value.isNotBlank()){submit("save",obj("body" to value));value=""}}
                state.rows().forEach{r->Sheet{
                    Text(r.s("body"));Note(r.s("filename"))
                    if(r.s("mime").startsWith("image/"))Photo(vm,r.s("path"),Modifier.fillMaxWidth().height(180.dp))
                    if(r.s("mime").startsWith("audio/"))AudioBubble(vm,r)
                    TextButton({submit("forget",r)}){Text("Убрать")}
                }}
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
            "Панель Beta" -> OwnerTools(vm,state){reload++}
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
    state.rows().forEach{r->key(r.s("id")){Sheet{
        Text("@"+r.s("username")+"  ·  "+stamp(r.s("created_at")))
        if(r.s("mime")=="video/mp4")CircleClip(vm,r.s("path"))
        else if(r.s("path")!="")Photo(vm,r.s("path"),Modifier.fillMaxWidth().height(280.dp))
        AnimatedBody(r.s("body"))
        if(r.b("mine")){
            Note((if(r.b("archived"))"Архив · " else "")+"Просмотры "+r.s("views")+" · ❤️ "+r.s("likes"))
            TextButton({vm.extra("pinStory",obj("id" to r.s("id"))){refresh()}}){Text(if(r.b("pinned"))"Открепить" else "Закрепить после 24 часов")}
            TextButton({vm.extra("removeStory",obj("id" to r.s("id"))){refresh()}}){Text("Удалить")}
        }else{
            LaunchedEffect(Unit){runCatching{vm.net.plus("view",obj("id" to r.s("id")))}}
            Row{
                TextButton({vm.extra("like",obj("id" to r.s("id"))){refresh()}}){Text("❤️ "+r.s("likes"))}
                TextButton({vm.create("dm",obj("user" to r.s("username")))}){Text("Написать")}
            }
        }
    }}}
}
@Composable
fun Announcement(vm:Model){
    val login=vm.home.s("new_login")
    if(login.isNotEmpty())Tile("Новый вход · "+stamp(login),"Проверить устройства"){vm.go("Сессии")}
    val a=plusData(vm,"news").s("body")
    if(a.isNotBlank())Sheet{Note("Blagogram · объявление");Text(a)}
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
    }
    GroupCard {
        Shortcut(Icons.Default.Star, Color(0xFF0BA990), "Бонус за регистрацию",
            state.s("bonus") + " Blago для новых аккаунтов") { mode = "Бонус" }
        Shortcut(presentIcon, Color(0xFFFF9228), "Цены подарков", "Стоимость в Blago") { mode = "Цена" }
        Shortcut(Icons.Default.Add, Color(0xFF3998E7), "Создать промокод", "Одноразовое начисление Blago") { mode = "Создать код" }
        Shortcut(Icons.Default.Favorite, Color(0xFFDB538A), "Выдать Premium", "От 1 до 12 месяцев") { mode = "Premium" }
    }
    GroupCard {
        Shortcut(Icons.Default.Lock, Color(0xFFE55754), "Временный бан", "Заблокировать или снять бан") { mode = "Бан" }
        Shortcut(Icons.Default.Edit, Color(0xFF7956D9), "Объявление", "Для всех пользователей") { mode = "Объявление" }
    }
    Sheet {
        Title("Последние жалобы")
        if (state.rows().isEmpty()) Note("Жалоб пока нет")
        state.rows().forEach { Text("@"+it.s("username")+" · "+it.s("reason")) }
    }
    if (mode.isEmpty()) return
    var value by remember(mode) { mutableStateOf("") }
    var number by remember(mode) { mutableStateOf("") }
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
        Action(action,valid && !vm.busy) {
            vm.extra("admin",obj("mode" to mode,"value" to value,"amount" to number)) {
                mode = ""
                refresh()
            }
        }
    }
}
