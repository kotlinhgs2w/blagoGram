package dev.blagogram

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*

const val freezeText="Этот аккаунт заморожен. Действия с ним недоступны. Нельзя написать, позвонить, отправить подарок или перевести Blago."

@Composable
fun ProfileArt(item:Obj,mod:Modifier,open:(String)->Unit){
    val key=item.s("art")
    val img=imageLayer(key) ?: return
    Image(img,designs[key]?:item.s("title"),mod.clickable(enabled=item.s("id")!=""){open(item.s("id"))},contentScale=ContentScale.Fit)
}

@Composable
fun ProfileHeader(vm:Model,p:Obj,data:Obj,info:Obj,aliases:List<Obj>,onAlias:(String)->Unit,open:(String)->Unit){
    var explain by remember { mutableStateOf(false) }
    val pins=data.rows("pins").take(3)
    val star=info.optJSONObject("star")
    val frozen=p.b("frozen")
    Column(Modifier.fillMaxWidth().padding(vertical=6.dp),horizontalAlignment=Alignment.CenterHorizontally){
        BoxWithConstraints(Modifier.fillMaxWidth().height(166.dp),contentAlignment=Alignment.Center){
            val radius=(maxWidth*.35f).coerceAtMost(144.dp)
            val side=(maxWidth*.145f).coerceIn(34.dp,52.dp)
            Portrait(vm,p,data)
            if(pins.isNotEmpty()){
                val t=rememberInfiniteTransition(label="NFT")
                val drift=t.animateFloat(-3f,3f,infiniteRepeatable(tween(1900),RepeatMode.Reverse),label="float")
                pins.forEachIndexed{idx,item->
                    val dx=if(idx==1)radius else -radius
                    val dy=when{
                        pins.size<3 -> if(idx==0)(-16).dp else 14.dp
                        idx==0 -> (-38).dp
                        idx==1 -> 0.dp
                        else -> 38.dp
                    }
                    ProfileArt(item,Modifier.offset(dx,dy).size(side).graphicsLayer{
                        translationY=drift.value.dp.toPx()*(if(idx==1)-1f else 1f)
                        rotationZ=if(idx==1)7f else -6f
                    },open)
                }
            }
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically){
            AccountLabel(p,p.s("name")+if(p.b("premium")&&star==null)" ✦" else "",
                modifier=Modifier.weight(1f,fill=false),size=23.sp,weight=FontWeight.Bold,lines=2)
            if(star!=null)ProfileArt(star,Modifier.padding(start=5.dp).size(32.dp),open)
            if(frozen)Box(Modifier.size(42.dp).clip(CircleShape).clickable{explain=true},contentAlignment=Alignment.Center){
                Text("❄️",fontSize=22.sp)
            }
        }
        val blue = if (MaterialTheme.colorScheme.surface.luminance() > .5f) Color(0xFF1976AD) else Color(0xFF65B9F5)
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp)) {
            Text("@" + p.s("username").trimStart('@'), color = blue, fontSize = 20.sp, fontWeight = FontWeight.Medium)
            if (aliases.isNotEmpty()) {
                val line = buildAnnotatedString {
                    append("а также ")
                    aliases.forEachIndexed { index, alias ->
                        if (index > 0) append(", ")
                        val id = alias.s("id")
                        withLink(LinkAnnotation.Clickable(id, TextLinkStyles(style = SpanStyle(color = blue))) {
                            onAlias(id)
                        }) { append("@" + alias.s("art").trimStart('@')) }
                    }
                }
                Text(line, Modifier.padding(top = 3.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 16.sp, lineHeight = 23.sp, fontWeight = FontWeight.Medium)
            }
        }
        if(frozen)TextButton({explain=true}){Text("Аккаунт заморожен")}
        if(p.s("status").isNotBlank())Note(p.s("status"))
    }
    if(explain)DialogBox("❄️  Аккаунт заморожен",{explain=false}){Text(freezeText)}
}

@Composable
fun BetaButton(label:String,enabled:Boolean=true,click:()->Unit){
    Button(click,Modifier.fillMaxWidth().heightIn(min=48.dp),enabled=enabled,shape=CircleShape,
        colors=ButtonDefaults.buttonColors(containerColor=Color(0xFF168BD7),contentColor=Color.White)){
        Text(label,fontWeight=FontWeight.SemiBold,fontSize=15.sp)
    }
}
