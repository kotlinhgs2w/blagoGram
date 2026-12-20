package dev.blagogram

import android.content.Context
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.airbnb.lottie.*
import com.airbnb.lottie.compose.*
import java.io.File
import java.util.zip.GZIPInputStream
import java.util.concurrent.TimeUnit
import kotlin.math.*
import kotlinx.coroutines.*
import okhttp3.*

private object ModelMotion {
    private val http=OkHttpClient.Builder().callTimeout(7,TimeUnit.SECONDS).followRedirects(false).build()
    private fun parse(bytes:ByteArray,key:String):LottieComposition? = runCatching {
        require(bytes.size in 10..4194304)
        val streamIn=if(bytes[0].toInt()==31 && bytes[1].toInt()==-117) GZIPInputStream(bytes.inputStream()) else bytes.inputStream()
        val json=streamIn.use { stream ->
            val out=java.io.ByteArrayOutputStream()
            val block=ByteArray(8192)
            while(true){
                val n=stream.read(block)
                if(n<0)break
                require(out.size()+n<=4194304)
                out.write(block,0,n)
            }
            out.toString("UTF-8")
        }
        LottieCompositionFactory.fromJsonStringSync(json,key).value?.takeIf {
            it.images.isEmpty() && it.duration in 50f..15000f && it.layers.size<=512
        }
    }.getOrNull()
    suspend fun get(ctx:Context,key:String):LottieComposition?=withContext(Dispatchers.IO){
        if(key in specialKeys){
            if(key=="RegularFigurine")return@withContext null
            return@withContext parse(ctx.assets.open("special23/$key.tgs").use{it.readBytes()},"original-$key")
        }
        val label=designs[key]?:return@withContext null
        val row=ctx.assets.open("gallery.json").bufferedReader().use{Obj(it.readText())}.getJSONObject(key)
        val cacheKey="motion-"+row.s("sha256")
        val file=File(ctx.cacheDir,cacheKey)
        if(file.isFile && file.length() in 10L..4194304L){
            runCatching { parse(file.readBytes(),cacheKey) }.getOrNull()?.let{return@withContext it}
        }
        val doc=row.s("document")
        val collection=row.s("path").substringBefore('/')
        val modelName=when(key){
            "RideDeLorean" -> "DeLorean"
            else -> label.substringAfter(" · ").replace("’","'")
        }
        val urls=mutableListOf<HttpUrl>()
        if(doc.isNotBlank() && doc.all{it.isDigit()})urls+=HttpUrl.Builder().scheme("https").host("api.changes.tg")
            .addPathSegment("document").addPathSegment(doc+".tgs").build()
        urls+=HttpUrl.Builder().scheme("https").host("cdn.changes.tg")
            .addPathSegments("gifts/models").addPathSegment(collection).addPathSegment(modelName+".tgs").build()
        urls+=HttpUrl.Builder().scheme("https").host("cdn.changes.tg")
            .addPathSegments("gifts/models").addPathSegment(collection).addPathSegment("lottie")
            .addPathSegment(modelName+".json").build()
        for(url in urls){
            ensureActive()
            val bytes=runCatching {
                http.newCall(Request.Builder().url(url).build()).execute().use { res ->
                    require(res.isSuccessful)
                    val source=requireNotNull(res.body).source()
                    require(!source.request(4194305L))
                    source.readByteArray()
                }
            }.getOrNull()?:continue
            val result=parse(bytes,cacheKey)?:continue
            runCatching {
                val temp=File.createTempFile("motion-", ".part",ctx.cacheDir)
                try{temp.writeBytes(bytes);temp.renameTo(file)}finally{temp.delete()}
            }
            return@withContext result
        }
        null
    }
}

@Composable
private fun MotionArt(i:Obj){
    val key=i.s("art")
    val ctx=LocalContext.current.applicationContext
    val image=imageLayer(key)
    var replay by remember(key){mutableIntStateOf(0)}
    var motion by remember(key){mutableStateOf<LottieComposition?>(null)}
    var unavailable by remember(key){mutableStateOf(false)}
    LaunchedEffect(key,replay){
        unavailable=false
        if(motion==null) motion=try{ModelMotion.get(ctx,key)}catch(e:CancellationException){throw e}catch(e:Exception){null}
        unavailable=motion==null
    }
    val start=remember(key){Animatable(0f)}
    LaunchedEffect(key,replay){start.snapTo(0f);start.animateTo(1f,tween(1250,easing=LinearEasing))}
    Box(Modifier.fillMaxSize().clickable(onClickLabel="Повторить анимацию"){replay++},contentAlignment=Alignment.Center){
        val art=Modifier.fillMaxHeight(.92f).aspectRatio(1f).graphicsLayer{
            val p=if(key.startsWith("B8"))1f else start.value
            val t=(p*2.7f).coerceAtMost(1f)
            scaleX=.56f+.44f*t+.23f*sin(t*PI.toFloat())
            scaleY=scaleX
            rotationZ=(1-t)*if(key.hashCode()%2==0) -14f else 14f
            translationY=(1-t)*size.height*.25f
        }
        val model=motion
        if(model!=null)androidx.compose.runtime.key(replay,model){
            val progress by animateLottieCompositionAsState(model,iterations=1)
            LottieAnimation(composition=model,progress={progress},modifier=art)
        }else if(image!=null) Image(image,designs[key],art)
        else Text(designs[key].orEmpty(),color=Color.White,modifier=Modifier.padding(12.dp))
        if(unavailable && key in designs)Text("Повторить загрузку",Modifier.align(Alignment.BottomCenter).background(Color.Black.copy(.45f),CircleShape).padding(10.dp,4.dp),color=Color.White,fontSize=12.sp)
        Canvas(Modifier.matchParentSize()){
            val t=start.value
            if(t>=1f || key.startsWith("B8"))return@Canvas
            repeat(17){j->
                val a=j*2.4f+t*1.7f
                val at=center+Offset(cos(a),sin(a))*size.minDimension*(.13f+.34f*t)*(1+j%4*.13f)
                val r=sin(PI.toFloat()*t)*(3+j%5).dp.toPx()
                val c=if(j%2==0)Color.White else Color(0xFFFFDD76)
                drawCircle(c.copy(.16f),r*1.55f,at)
                drawLine(c,at-Offset(r,0f),at+Offset(r,0f),r*.3f)
                drawLine(c,at-Offset(0f,r),at+Offset(0f,r),r*.3f)
            }
        }
    }
}

@Composable
fun NftHero(i:Obj,details:Boolean=false){
    Box(Modifier.fillMaxWidth().height(if(details)255.dp else 206.dp).clip(if(details)RectangleShape else soft)){
        Backdrop(i.s("backdrop").ifEmpty{"Onyx_Black"},i.s("pattern").ifEmpty{"Star"})
        Column(Modifier.fillMaxSize().padding(bottom=12.dp),horizontalAlignment=Alignment.CenterHorizontally){
            Box(Modifier.weight(1f)){MotionArt(i)}
            if(details){
                val label=designs[i.s("art")]?:i.s("title")
                Text(label.substringBefore(" · ")+i.s("edition").let{if(it.isEmpty())"" else " #$it"},
                    color=Color.White,fontWeight=FontWeight.Bold,fontSize=21.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
                Text(if(i.s("listing").isNotEmpty())"В продаже за ◆ "+i.s("price")+" Blago" else "Коллекционный подарок",
                    Modifier.padding(top=4.dp).background(Color.Black.copy(.24f),CircleShape).padding(12.dp,3.dp),
                    color=Color.White,fontSize=13.sp)
            }
        }
    }
}

@Composable
private fun Property(label:String,value:String,tag:String="",open:(()->Unit)?=null){
    val c=MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().then(if(open!=null) Modifier.clickable{open()} else Modifier).heightIn(min=40.dp).height(IntrinsicSize.Min),
        verticalAlignment=Alignment.CenterVertically){
        Text(label,Modifier.weight(.39f).fillMaxHeight().background(c.onSurface.copy(.04f)).padding(10.dp,9.dp),fontSize=14.sp)
        Row(Modifier.weight(.61f).padding(9.dp,8.dp),verticalAlignment=Alignment.CenterVertically){
            Text(value,Modifier.weight(1f,fill=false),fontSize=14.sp,color=if(open!=null)c.primary else c.onSurface)
            if(tag.isNotBlank())Text(tag,Modifier.padding(start=5.dp).background(c.primary.copy(.1f),CircleShape).padding(6.dp,1.dp),color=c.primary,fontSize=12.sp)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ItemFrame(vm:Model,i:Obj,data:Obj,close:()->Unit,content:@Composable ColumnScope.()->Unit){
    val name=designs[i.s("art")]
    if(name==null){
        DialogBox(itemName(i),close){ Reveal(i);Text(i.s("description"));content() }
        return
    }
    val c=MaterialTheme.colorScheme
    val edge=c.onSurface.copy(.11f)
    val shape=RoundedCornerShape(14.dp)
    var details by remember{mutableStateOf(false)}
    fun rate(k:String)=data.s(k).let{if(it.isBlank())"" else "$it%"}
    ModalBottomSheet(onDismissRequest=close,dragHandle=null,containerColor=c.surface,
        shape=RoundedCornerShape(topStart=26.dp,topEnd=26.dp),
        sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)){
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding()){
            NftHero(i,true)
            Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
                Column(Modifier.clip(shape).border(1.dp,edge,shape)){
                    Property("Владелец","@"+i.s("username")){close();vm.go("Профиль",obj("id" to i.s("uid")))}
                    HorizontalDivider(color=edge)
                    Property("Модель",name.substringAfter(" · "),rate("model"))
                    HorizontalDivider(color=edge)
                    Property("Узор",pretty(i.s("pattern")).ifBlank{"—"},rate("pattern"))
                    HorizontalDivider(color=edge)
                    Property("Фон",pretty(i.s("backdrop")).ifBlank{"—"},rate("bg"))
                    HorizontalDivider(color=edge)
                    Property("Количество",when{
                        data.s("limited").isNotBlank()->data.s("limited")+" выпущено"
                        data.has("minted")->data.s("minted")+" выпущено"
                        else->"—"
                    })
                    HorizontalDivider(color=edge)
                    Property("Ценность",when{
                        data.optInt("sample")>0->"≈ "+data.s("valuation")+" Blago"
                        data.has("sample")->"Нет продаж"
                        else->"—"
                    },if(details)"Скрыть" else "Подробнее"){details=!details}
                }
                if(data.b("error")) Note("Не удалось загрузить статистику. Откройте подарок ещё раз.")
                if(details)Note("Оценка в Blago по медиане последних пяти продаж этого экземпляра. Если их нет, берём продажи той же модели. Учитываются только покупки. Сделок в расчёте — "+data.optInt("sample")+
                    (if(data.b("comparable"))" по модели." else ".")+" Проценты показывают долю среди подарков Blagogram.")
                content()
            }
        }
    }
}

@Composable
fun SpecialPreview(code:String){
    if(code=="RegularFigurine"){Art(obj("art" to code),true);return}
    Box(Modifier.fillMaxWidth().height(188.dp)){
        MotionArt(obj("art" to code))
    }
}
