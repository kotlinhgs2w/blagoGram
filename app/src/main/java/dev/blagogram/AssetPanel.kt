package dev.blagogram

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*

internal fun ledgerReason(reason:String)=when(reason){
    "owner_set" -> "Изменение баланса"
    "owner_reset" -> "Обнуление баланса"
    "owner_refund" -> "Возврат после обнуления"
    "issue" -> "Начисление"
    "regular" -> "Покупка подарка"
    "welcome" -> "Бонус при регистрации"
    "buy" -> "Сделка на маркете"
    "upgrade" -> "Улучшение подарка"
    "subscribe" -> "Premium"
    "redeem" -> "Промокод"
    "sendBlago" -> "Перевод"
    else -> reason
}

internal fun nftCaption(g:Obj):String {
    val label=designs[g.s("art")]?:g.s("title")
    return label+" #"+g.s("edition").ifBlank{g.s("item").take(8)}
}

private data class Decision(val title:String,val body:String,val params:Obj,val destructive:Boolean=false)

@Composable
private fun AssetButton(label:String,danger:Boolean=false,enabled:Boolean=true,click:()->Unit){
    val color=if(danger)MaterialTheme.colorScheme.error else Color(0xFF128562)
    Button(click,Modifier.fillMaxWidth().heightIn(min=48.dp),shape=CircleShape,
        enabled=enabled,colors=ButtonDefaults.buttonColors(containerColor=color.copy(.12f),contentColor=color)){
        Text(label,fontWeight=FontWeight.Bold)
    }
}

@Composable
fun AssetPanel(vm:Model){
    if(!vm.me.b("owner") || vm.frozen)return
    val target=vm.target.s("id")
    val all=target.isEmpty()
    val filters=if(all)listOf("Архив NFT","Возврат Blago","Журнал") else listOf("Баланс","NFT","История","Архив NFT","Возврат Blago","Журнал")
    var tab by remember{mutableStateOf(vm.target.s("start").ifEmpty{filters.first()})}
    var query by remember{mutableStateOf("")}
    var page by remember{mutableIntStateOf(0)}
    var rev by remember{mutableIntStateOf(0)}
    var notice by remember{mutableStateOf("")}
    var selected by remember{mutableStateOf<Obj?>(null)}
    var confirm by remember{mutableStateOf<Decision?>(null)}
    var total by remember{mutableStateOf("")}
    var data by remember(tab,page,query,rev){mutableStateOf(Obj())}
    val section=when(tab){
        "Баланс"->"balance";"История"->"ledger";"NFT"->"inventory"
        "Архив NFT"->"archive";"Возврат Blago"->"refunds";else->"events"
    }
    LaunchedEffect(section,query,page,rev){
        if(query.isNotBlank())delay(300)
        try{
            data=vm.net.plus("manage",obj("action" to section,"uid" to target,"page" to page,"query" to query.trim()))
        }catch(e:CancellationException){throw e}
        catch(e:Exception){data=obj("error" to true)}
    }
    fun switchTo(label:String){tab=label;page=0;query="";total=""}
    val list=rememberLazyListState()
    LaunchedEffect(tab,page,query){list.scrollToItem(0)}
    val rows=data.rows()
    val user="@"+data.s("username").ifBlank{vm.target.s("username")}
    val balance=data.optLong("balance")
    Column(Modifier.fillMaxSize().padding(horizontal=12.dp)){
        Row(verticalAlignment=Alignment.CenterVertically){
            Text(if(all)"Все аккаунты" else user,Modifier.weight(1f),fontWeight=FontWeight.Bold,fontSize=18.sp)
            TextButton({rev++;notice="";vm.refresh()},enabled=!vm.busy){Text("Обновить")}
        }
        Chips(filters,tab){switchTo(it)}
        if(section in listOf("inventory","archive","refunds","events"))
            SearchPill(query,if(all)"@username, модель или номер" else "Модель или номер"){query=it.take(80);page=0}
        if(notice.isNotEmpty())Text(notice,Modifier.padding(8.dp),color=MaterialTheme.colorScheme.primary)
        when {
            data.b("error")->Text("Не удалось загрузить данные. Нажмите «Обновить».",Modifier.padding(12.dp))
            !data.has("rows")->LinearProgressIndicator(Modifier.fillMaxWidth())
            else->LazyColumn(Modifier.weight(1f),state=list,contentPadding=PaddingValues(vertical=10.dp),verticalArrangement=Arrangement.spacedBy(9.dp)){
                if(section=="balance")item{
                    Sheet{
                        Title("$balance Blago")
                        Input("Новый баланс в Blago",total){total=it.filter{ch->ch in '0'..'9'}.take(10)}
                        val n=total.toLongOrNull()
                        fun change(next:Long){
                            val reset=next==0L
                            confirm=Decision(if(reset)"Обнулить баланс" else "Изменить баланс",
                                "$user · $balance → $next Blago. "+if(reset)"Списанную сумму можно вернуть один раз." else "Операция останется в истории.",
                                obj("action" to if(reset)"reset" else "set","uid" to target,"amount" to next,"expected" to balance),next<balance)
                        }
                        BetaButton("Установить баланс",!vm.busy && n!=null && n in 0L..1000000000L && n!=balance){change(requireNotNull(n))}
                        AssetButton("Обнулить баланс",true,balance>0 && !vm.busy){change(0)}
                        AssetButton("Вернуть списанные Blago"){switchTo("Возврат Blago")}
                        TextButton({switchTo("История")}){Text("История операций")}
                    }
                }
                if(rows.isEmpty() && section!="balance")item{
                    Sheet{Note(if(query.isNotEmpty())"Совпадений нет" else if(page>0)"Конец списка" else "Здесь пока пусто")}
                }
                items(rows){r->
                    val who="@"+r.s("username")
                    val date=stamp(r.s("created_at"))
                    val reason=r.s("memo")
                    when(section){
                        "inventory","archive"->Tile(nftCaption(r),
                            if(section=="archive")"$who · $date $reason" else if(r.b("listed"))"На продаже" else if(r.b("displayed"))"В профиле" else "В коллекции",
                            if(section=="archive")"Вернуть" else "›",
                            leading={Box(Modifier.size(64.dp)){Art(r,square=true)}}){
                                selected=r
                            }
                        "refunds"->Sheet{
                            Title(who+" · "+r.s("amount")+" Blago")
                            Note("$date  $reason")
                            AssetButton("Восстановить баланс",enabled=!vm.busy){
                                confirm=Decision("Вернуть Blago","Вернуть "+r.s("amount")+" Blago пользователю $who? Сумма прибавится к текущему балансу.",
                                    obj("action" to "refund","uid" to r.s("uid"),"source" to r.s("event")))
                            }
                        }
                        "ledger"->Sheet{
                            val delta=r.optLong("delta")
                            Text((if(delta>0)"+" else "")+"$delta Blago",fontWeight=FontWeight.Bold,
                                color=if(delta>0)Color(0xFF168B71) else MaterialTheme.colorScheme.error)
                            Text(ledgerReason(r.s("reason")))
                            Note(date+if(reason.isNotBlank())" · $reason" else "")
                        }
                        else->Sheet{
                            Text("$who · "+r.s("label"),fontWeight=FontWeight.Bold)
                            Note("$date  $reason")
                        }
                    }
                }
                if(page>0 || data.b("more"))item{
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                        TextButton({page--},enabled=page>0){Text("Назад")}
                        TextButton({page++},enabled=data.b("more")){Text("Далее")}
                    }
                }
            }
        }
    }
    selected?.let{gift->
        key(gift.s("item")){
            AssetEditor(gift,{selected=null}){confirm=it}
        }
    }
    confirm?.let{action->
        var memo by remember(action){mutableStateOf("")}
        var checked by remember(action){mutableStateOf(false)}
        val request=remember(action){nonce()}
        val remove=action.params.s("action")=="delete"
        DialogBox(action.title,{if(!vm.busy)confirm=null}){
            Text(action.body)
            Input("Причина (необязательно)",memo,lines=2){memo=it.take(160)}
            if(remove)Row(verticalAlignment=Alignment.CenterVertically){
                Checkbox(checked,{checked=it})
                Text("Понимаю, что возврат невозможен")
            }
            AssetButton(if(remove)"Удалить навсегда" else "Подтвердить",action.destructive,!vm.busy && (!remove||checked)){
                val payload=Obj(action.params.toString()).put("memo",memo.trim()).put("nonce",request)
                vm.runAction{
                    val result=vm.net.plus("manage",payload)
                    notice=result.s("note")
                    selected=null;confirm=null;total="";rev++;vm.decorVersion++;vm.refresh()
                }
            }
        }
    }
}

@Composable
private fun AssetEditor(g:Obj,close:()->Unit,ask:(Decision)->Unit){
    val held=g.s("event").isNotBlank()
    val name=nftCaption(g)
    val who="@"+g.s("username")
    var model by remember{mutableStateOf(g.s("art"))}
    var bg by remember{mutableStateOf(g.s("backdrop"))}
    var motif by remember{mutableStateOf(g.s("pattern"))}
    fun params(op:String)=obj("action" to op,"uid" to g.s("uid"),"item" to g.s("item"),"source" to g.s("event"),"version" to g.s("version"))
    DialogBox(if(held)"Изъятый NFT" else "Управление NFT",close){
        Text(who+" · "+name,fontWeight=FontWeight.SemiBold)
        Art(obj("art" to model,"backdrop" to bg,"pattern" to motif),true)
        if(held){
            Note(g.s("memo"))
            AssetButton("Вернуть владельцу"){
                ask(Decision("Вернуть NFT","$name вернётся в коллекцию $who с тем же номером.",params("return")))
            }
        }else{
            if(g.b("listed"))Note("При изменении или изъятии предмет будет снят с продажи.")
            val group=designs[model]?.substringBefore(" · ").orEmpty()
            Note("Коллекция")
            Chips(series.keys.toList(),group){model=series.getValue(it).first()}
            LazyRow(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                items(series[group].orEmpty()){code->
                    Box(Modifier.size(72.dp).border(if(model==code)2.dp else 0.dp,MaterialTheme.colorScheme.primary,soft).clickable{model=code}.padding(4.dp)){
                        Art(obj("art" to code,"backdrop" to bg,"pattern" to motif),square=true)
                    }
                }
            }
            Text(designs[model].orEmpty())
            Note("Фон")
            Chips(backdrops.keys.map(::pretty),pretty(bg)){bg=it.replace(' ','_')}
            Note("Узор")
            Chips(motifs.map(::pretty),pretty(motif)){motif=it.replace(' ','_')}
            BetaButton("Сохранить изменения",model in designs && bg in backdrops && motif in motifs && (model!=g.s("art")||bg!=g.s("backdrop")||motif!=g.s("pattern"))){
                ask(Decision("Изменить NFT","$who · $name → "+designs[model]+" · "+pretty(bg)+" · "+pretty(motif)+". Номер сохранится. Объявление и предложения обмена будут сняты.",
                    params("edit").put("model",model).put("backdrop",bg).put("pattern",motif)))
            }
            AssetButton("Изъять в архив",true){
                ask(Decision("Изъять NFT","$name исчезнет из коллекции $who. Продажа и обмены отменятся. Вы сможете вернуть этот NFT.",params("hold"),true))
            }
        }
        AssetButton("Удалить навсегда",true){
            ask(Decision("Удалить NFT","$who · $name. NFT будет удалён из коллекции и архива без возможности возврата. Продажа и обмены отменятся.",params("delete"),true))
        }
    }
}
