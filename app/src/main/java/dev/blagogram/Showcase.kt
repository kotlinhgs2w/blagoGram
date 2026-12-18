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
import androidx.compose.foundation.pager.*
import androidx.compose.ui.graphics.Brush
import kotlin.math.*

@Composable
fun Reveal(g:Obj){
    val a=remember { Animatable(0f) }
    LaunchedEffect(Unit){ a.animateTo(1f,tween(850)) }
    Box(contentAlignment=Alignment.Center){
        Box(Modifier.scale(.52f+.48f*a.value+.2f*sin(a.value*PI.toFloat())).rotate(-12f*(1-a.value))){ Art(g,true) }
        Canvas(Modifier.matchParentSize()){
            repeat(22){i->
                val angle=2*PI*i/22
                val radius=size.minDimension*(.12f+.55f*a.value)*(1+i%3*.25f)
                drawCircle(if(i%2==0)Color(0xFFFFC047) else Color(0xFF67CCFF),5.dp.toPx()*(1-a.value),
                    center+Offset(cos(angle).toFloat(),sin(angle).toFloat())*radius)
            }
        }
    }
}

@Composable
fun showcaseData(vm:Model,op:String,id:String):Obj{
    var data by remember(op,id){mutableStateOf(Obj())}
    LaunchedEffect(op,id){
        try{data=vm.net.showcase(op,obj("id" to id))}
        catch(e:kotlinx.coroutines.CancellationException){throw e}
        catch(e:Exception){data=obj("error" to true)}
    }
    return data
}

val tints=linkedMapOf("Стандарт" to Color.Unspecified,"Океан" to Color(0xFF2488DA),"Сирень" to Color(0xFF905DE2),"Мята" to Color(0xFF12A488),"Коралл" to Color(0xFFEF6076),"Янтарь" to Color(0xFFC78913))
@Composable
fun ShowcaseEditor(vm:Model){
    var version by remember { mutableIntStateOf(0) }
    val data=key(version){showcaseData(vm,"profile",vm.uid)}
    Scroll{
        if(data.b("error")){ Sheet{ Note("Профиль недоступен. Проверьте соединение и версию сервера.");Action("Повторить"){version++} };return@Scroll }
        if(data.length()==0){CircularProgressIndicator();return@Scroll}
        var tint by remember{mutableStateOf(data.s("tint").ifBlank{"Стандарт"})}
        var bg by remember{mutableStateOf(data.s("bg").ifBlank{"Океан"})}
        var channel by remember{mutableStateOf(data.s("channel"))}
        val media=rememberLauncherForActivityResult(OpenDocument()){uri->if(uri!=null)vm.runAction{
            val file=if(vm.net.app.contentResolver.getType(uri)?.startsWith("image/")==true)
                vm.net.uploadPhoto(preparePhoto(vm.net.app.contentResolver,uri,false))
                else vm.net.upload(uri).s("path")
            vm.net.showcase("add",obj("path" to file));version++
        }}
        Sheet{
            Box(Modifier.fillMaxWidth().clip(soft).background(Brush.linearGradient(listOf((tints[bg]?:violet).copy(.3f),Color.Transparent))).padding(18.dp),contentAlignment=Alignment.Center){
                Text(vm.me.s("name"),color=tints[tint]?:Color.Unspecified,fontSize=23.sp)
            }
            Title("Цвет имени")
            Chips(tints.keys.toList(),tint){tint=it}
            Title("Градиент профиля")
            Chips(tints.keys.drop(1),bg){bg=it}
            Title("Личный канал")
            val channels=vm.home.rows("chats").filter{it.s("creator")==vm.uid && it.s("kind")=="channel"}
            Tile("Не показывать",if(channel=="")"Выбрано" else ""){channel=""}
            channels.forEach{c->Tile(c.s("title"),if(channel==c.s("id"))"Выбрано" else ""){channel=c.s("id")}}
            if(channels.isEmpty())Note("Создайте канал через «+» на экране чатов.")
            Action("Сохранить",!vm.busy){vm.runAction{
                vm.net.showcase("save",obj("tint" to tint,"bg" to bg,"channel" to channel));vm.back()
            }}
        }
        Sheet{
            Title("Фото и видео профиля")
            Note("До 8 файлов. Последний станет первым в профиле. Медиа видны всем пользователям.")
            Action("Добавить фото или MP4",!vm.busy && data.rows("photos").size<8){media.launch(arrayOf("image/*","video/mp4"))}
            data.rows("photos").forEach{r->key(r.s("id")){
                Row(verticalAlignment=Alignment.CenterVertically){
                    MediaThumb(vm,r,108)
                    TextButton({vm.runAction{vm.net.showcase("remove",obj("id" to r.s("id")));version++}}){Text("Убрать")}
                }
            }}
        }
    }
}
@Composable
fun MediaThumb(vm:Model,r:Obj,side:Int){
    val path=r.s("path")
    if(r.s("mime")!="video/mp4"){Photo(vm,path,Modifier.size(side.dp).clip(CircleShape));return}
    val ctx=LocalContext.current
    var file by remember(path){mutableStateOf("")}
    LaunchedEffect(path){file=runCatching{vm.net.download(path).path}.getOrDefault("")}
    if(file.isEmpty()){Text("Видео…");return}
    val video=remember(file){VideoView(ctx).apply{
        setVideoPath(file)
        setOnPreparedListener{it.isLooping=true;it.setVolume(0f,0f);if(vm.enabled)start()}
    }}
    LaunchedEffect(vm.enabled){if(vm.enabled)video.start() else video.pause()}
    DisposableEffect(video){onDispose{video.stopPlayback()}}
    AndroidView(factory={video},modifier=Modifier.size(side.dp).clip(CircleShape))
}
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Portrait(vm:Model,p:Obj,data:Obj){
    val files=data.rows("photos")
    if(files.isEmpty()){ Face(vm,p,98);return }
    val pager=rememberPagerState{files.size+1}
    HorizontalPager(pager,Modifier.width(172.dp).height(118.dp)){n->
        Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){
            if(n==files.size)Face(vm,p,112) else MediaThumb(vm,files[n],112)
        }
    }
    Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
        repeat(files.size+1){Box(Modifier.size(6.dp).background(if(it==pager.currentPage)violet else Color.Gray.copy(.4f),CircleShape))}
    }
}

@Composable
fun StoryStrip(vm:Model){
    val stories=plusData(vm,"feed").rows().filterNot{it.b("archived")}.distinctBy{it.s("username")}
    if(stories.isEmpty())return
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(8.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){
        stories.forEach{r-> Column(Modifier.width(76.dp).clickable{vm.go("Истории",r)},horizontalAlignment=Alignment.CenterHorizontally){
            Box(Modifier.border(2.dp,violet,CircleShape).padding(4.dp).size(48.dp).clip(CircleShape).background(violet.copy(.12f)),contentAlignment=Alignment.Center){
                if(r.s("mime").startsWith("image/"))Photo(vm,r.s("path"),Modifier.fillMaxSize())
                else Text(if(r.s("mime")=="video/mp4")"▶" else r.s("username").take(1).uppercase())
            }
            Text(r.s("username"),maxLines=1,fontSize=12.sp)
        }}
    }
}
@Composable
fun Highlights(vm:Model,data:Obj,tab:String){
    val stories=data.rows("posts").filter{tab=="Публикации" || it.s("path")!=""}
    if(stories.isEmpty())Note("Пока нет публикаций")
    stories.forEach{r->key(r.s("id")){Sheet{
        Note(stamp(r.s("created_at")))
        if(r.s("mime")=="video/mp4")CircleClip(vm,r.s("path"))
        else if(r.s("path")!="")Photo(vm,r.s("path"),Modifier.fillMaxWidth().height(246.dp))
        AnimatedBody(r.s("body"))
    }}}
}

@Composable
fun Drift(){
    val t=rememberInfiniteTransition(label="sky")
    val phase=t.animateFloat(0f,6.283185f,infiniteRepeatable(tween(19000,easing=LinearEasing)),label="light")
    Canvas(Modifier.fillMaxSize()){
        val c=Offset(size.width*(.5f+.45f*sin(phase.value)),size.height*(.5f+.35f*cos(phase.value)))
        drawRect(Brush.radialGradient(listOf(Color(0x4449DDFF),Color.Transparent),c,size.width*.86f))
    }
}

@Composable
fun Stickers(vm:Model,chat:String,close:()->Unit){
    val key="stickers/"+vm.uid
    var raw by remember{mutableStateOf(vm.net.vault.read(key))}
    val pack=raw.split("\n").filter{it.isNotBlank()}
    val pick=rememberLauncherForActivityResult(GetMultipleContents()){files->
        vm.runAction{
            for(f in files.take((24-pack.size).coerceAtLeast(0))){
                val path=vm.net.uploadPhoto(preparePhoto(vm.net.app.contentResolver,f,true))
                raw+=path+"\n"
                vm.net.vault.write(key,raw)
            }
        }
    }
    DialogBox("Мои стикеры",close){
        Note("Личный набор на этом устройстве. Нажмите на стикер для отправки.")
        pack.chunked(3).forEach{row->Row{row.forEach{path->
            Photo(vm,path,Modifier.size(78.dp).padding(3.dp).clip(soft).clickable(enabled=!vm.busy){
                vm.runAction{
                    val copy=vm.net.copyAttachment(obj("path" to path,"mime" to "image/jpeg"))
                    vm.enqueue(obj("chat" to chat,"path" to copy,"file" to "Стикер.jpg"));close()
                }
            })
        }}}
        Action("Добавить фото",pack.size<24 && !vm.busy){pick.launch("image/*")}
        if(pack.isNotEmpty())TextButton({raw=pack.dropLast(1).joinToString(""){it+"\n"};vm.net.vault.write(key,raw)}){Text("Убрать последний")}
    }
}

@Composable
fun GiftStats(vm:Model,i:Obj,mine:Boolean,close:()->Unit){
    val data=showcaseData(vm,"gift",i.s("id"))
    if(data.s("model")!="")Note("Среди выпущенных подарков · модель "+data.s("model")+"% · фон "+data.s("bg")+"% · узор "+data.s("pattern")+"%")
    if(mine && i.b("displayed")){
        Action(if(data.b("pinned"))"Открепить" else "Закрепить в профиле · до 3",!vm.busy){
            vm.runAction{vm.net.showcase("pin",obj("id" to i.s("id")));close();vm.refresh()}
        }
        Action(if(data.b("status"))"Снять NFT-статус" else "Сделать NFT-статусом"){
            vm.extra("feature",if(data.b("status"))Obj() else obj("id" to i.s("id"))){close()}
        }
    }
    val ctx=LocalContext.current
    if(i.b("displayed")||i.s("listing")!="")TextButton({
        ctx.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).apply{
            type="text/plain";putExtra(android.content.Intent.EXTRA_TEXT,itemName(i)+"\nblagogram://gift/"+i.s("uid")+"/"+i.s("id"))
        },"Поделиться подарком"))
    }){Text("Поделиться подарком")}
}

@Composable
fun PriceOffers(vm:Model){
    var version by remember{mutableIntStateOf(0)}
    val data=key(version){showcaseData(vm,"bids",vm.uid)}
    Scroll{
        Sheet{
            Title("Предложения цены")
            Note("Предложения действуют сутки. Продавец одобряет цену, затем покупатель подтверждает оплату. Лот остаётся в продаже до оплаты.")
            if(data.b("error"))Note("Не удалось загрузить предложения")
            else if(data.rows().isEmpty())Note("Пока нет предложений")
            TextButton({version++}){Text("Обновить")}
        }
        data.rows().forEach{r->key(r.s("id")){
            fun process(op:String){vm.runAction{
                vm.net.showcase(op,obj("id" to r.s("id"),"amount" to r.s("amount")));version++;vm.refresh()
            }}
            Sheet{
                Title(r.s("title")+" #"+r.s("edition"))
                Text("@"+r.s("username")+" · "+r.s("amount")+" Blago")
                Note("До "+stamp(r.s("expires")))
                when{
                    r.b("mine")&&r.b("approved")->Action("Купить за "+r.s("amount")+" Blago",!vm.busy){process("checkout")}
                    !r.b("mine")&&!r.b("approved")->Action("Одобрить цену · комиссия 5%",!vm.busy){process("agree")}
                    else->Note(if(r.b("mine"))"На рассмотрении" else "Ожидает оплаты")
                }
                TextButton({process("withdraw")}){Text("Отменить предложение")}
            }
        }}
    }
}

@Composable
fun Editions(vm:Model){
    var rev by remember{mutableIntStateOf(0)}
    val state=key(rev){showcaseData(vm,"online",vm.uid)}
    var show by remember{mutableStateOf(false)}
    if(state.s("count").isNotBlank())Text("Активны в новой бете за минуту · "+state.s("count"))
    TextButton({show=true}){Text("Лимитированные серии")}
    if(!show)return
    var search by remember{mutableStateOf("")}
    var model by remember{mutableStateOf("")}
    var count by remember{mutableStateOf("")}
    DialogBox("Лимитированные серии",{show=false}){
        Input("Поиск модели",search){search=it;model=""}
        if(model.isBlank()){
            state.rows().forEach{r->Tile(designs[r.s("model")]?:r.s("model"),r.s("issued")+" / "+r.s("total")){model=r.s("model")}}
            if(search.isNotBlank())designs.filterValues{it.contains(search,true)}.entries.take(8).forEach{(k,v)->Tile(v){model=k}}
        }else{
            Art(obj("art" to model))
            Text(designs[model]?:model)
            val item=state.rows().find{it.s("model")==model}
            if(item==null){
                Input("Размер серии до 5000",count){count=it.filter(Char::isDigit).take(4)}
                Note("Лимит фиксируется для этой серии. Обычные подарки той же модели не учитываются.")
                Action("Создать серию",!vm.busy && (count.toIntOrNull()?:0) in 1..5000){vm.runAction{
                    vm.net.showcase("limit",obj("model" to model,"total" to count));rev++
                }}
            }else{
                Text("Выпущено "+item.s("issued")+" / "+item.s("total"))
                val token=remember(item.s("issued")){nonce()}
                Action("Выпустить в мою коллекцию",!vm.busy && item.optInt("issued")<item.optInt("total")){vm.runAction{
                    vm.net.showcase("release",obj("model" to model,"nonce" to token));rev++
                }}
            }
            TextButton({model=""}){Text("К списку")}
        }
    }
}
