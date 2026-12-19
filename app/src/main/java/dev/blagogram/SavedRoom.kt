package dev.blagogram

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*

@Composable
fun SavedRow(vm:Model){
    Row(Modifier.fillMaxWidth().clickable{vm.go("Избранное")}.padding(12.dp,7.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(11.dp)){
        Box(Modifier.size(54.dp).background(Brush.verticalGradient(listOf(Color(0xFF63C6FF),Color(0xFF057FD2))),CircleShape),contentAlignment=Alignment.Center){
            Canvas(Modifier.size(21.dp,26.dp)){
                drawPath(Path().apply{
                    moveTo(0f,0f);lineTo(size.width,0f);lineTo(size.width,size.height)
                    lineTo(size.width/2,size.height*.73f);lineTo(0f,size.height);close()
                },Color.White)
            }
        }
        Column{
            Text("Избранное",fontWeight=FontWeight.Bold,fontSize=16.sp)
            Text("Личные заметки и сообщения",color=MaterialTheme.colorScheme.onSurfaceVariant,fontSize=14.sp)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SavedRoom(vm:Model){
    val k="draft/"+vm.uid+"/saved"
    var draft by remember(k){mutableStateOf(vm.net.vault.read(k))}
    var token by remember(k){mutableStateOf(nonce())}
    var selected by remember{mutableStateOf<Obj?>(null)}
    val list=key(vm.before){rememberLazyListState()}
    val pages=remember(k){mutableStateListOf<String>()}
    fun moveTo(cursor:String){
        vm.before=cursor
        vm.other=Obj()
        vm.refresh()
    }
    val clipboard=LocalClipboardManager.current
    val rows=vm.other.rows()
    val c=MaterialTheme.colorScheme
    var jump by remember{mutableStateOf(false)}
    LaunchedEffect(jump,rows.firstOrNull()?.s("id")){
        if(jump){list.scrollToItem(0);jump=false}
    }
    Column(Modifier.fillMaxSize().imePadding()){
        if(vm.before.isNotBlank())Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly){
            if(pages.size>1)TextButton({moveTo(pages.removeAt(pages.lastIndex))}){Text("К более новым")}
            TextButton({pages.clear();moveTo("")}){Text("К последним сообщениям")}
        }
        Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center){
            if(vm.wallpaper!="")Backdrop(vm.wallpaper,vm.motif,true)
            if(!vm.other.has("rows")){
                if(vm.offline)TextButton({vm.refresh()}){Text("Повторить")} else CircularProgressIndicator()
            }else if(rows.isEmpty()){
                if(vm.before.isNotBlank())TextButton({pages.clear();moveTo("")}){Text("Начало истории · К последним")}
                else Column(Modifier.padding(26.dp).background(c.surface.copy(.92f),soft).padding(18.dp),horizontalAlignment=Alignment.CenterHorizontally){
                    Text("Чат с собой",fontWeight=FontWeight.Bold)
                    Text("Пишите сюда заметки или выбирайте «В избранное» в меню сообщения.")
                }
            }else LazyColumn(Modifier.fillMaxSize(),state=list,reverseLayout=true,contentPadding=PaddingValues(10.dp),verticalArrangement=Arrangement.spacedBy(6.dp),horizontalAlignment=Alignment.End){
                items(rows,key={it.s("id")+"/"+it.s("path")}){r->
                    Column(Modifier.widthIn(max=310.dp).clip(RoundedCornerShape(18.dp,18.dp,4.dp,18.dp))
                        .background(c.primaryContainer).combinedClickable(onClick={selected=r},onLongClick={selected=r}).padding(12.dp,8.dp)){
                        if(r.s("path").isNotBlank())when{
                            r.s("mime").startsWith("image/")->ChatImage(vm,r){selected=r}
                            r.s("mime").startsWith("audio/")->AudioBubble(vm,r)
                            r.s("mime").startsWith("video/")->CircleClip(vm,r.s("path"))
                            else->TextButton({vm.openFile(r)}){Text(r.s("filename").ifBlank{"Открыть файл"})}
                        }
                        if(r.s("body").isNotEmpty())Text(r.s("body"),color=c.onPrimaryContainer)
                        Text(stamp(r.s("created_at")),Modifier.align(Alignment.End),fontSize=11.sp,color=c.onPrimaryContainer.copy(.65f))
                    }
                }
                if(vm.other.b("more"))item(key="older"){
                    Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center){
                        TextButton({
                            val last=rows.last()
                            pages.add(vm.before)
                            moveTo(obj("before_time" to last.s("created_at"),"before_id" to last.s("id")).toString())
                        },modifier=Modifier.background(c.surface,CircleShape)){Text("Показать более ранние сообщения")}
                    }
                }
            }
        }
        if(!vm.frozen)Row(Modifier.fillMaxWidth().padding(8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
            OutlinedTextField(draft,{draft=it.take(4096);token=nonce();vm.net.vault.write(k,draft)},Modifier.weight(1f),
                placeholder={Text("Сообщение")},shape=RoundedCornerShape(26.dp),maxLines=5)
            FilledIconButton({
                val body=draft.trim()
                val request=token
                vm.runAction{
                    vm.net.plus("save",obj("body" to body,"nonce" to request))
                    if(request==token){draft="";vm.net.vault.write(k,"");token=nonce()}
                    if(vm.page=="Избранное" && k=="draft/"+vm.uid+"/saved"){
                        pages.clear()
                        if(vm.before.isNotBlank())moveTo("") else vm.refresh()
                        jump=true
                    }
                }
            },enabled=draft.isNotBlank() && !vm.busy){Icon(Icons.Default.Send,"Отправить")}
        }
    }
    selected?.let{r->
        DialogBox("Избранное",{selected=null}){
            if(r.s("body").isNotEmpty())TextButton({clipboard.setText(AnnotatedString(r.s("body")));selected=null}){Text("Копировать")}
            if(r.s("path").isNotBlank())TextButton({vm.openFile(r);selected=null}){Text("Открыть файл")}
            if(!vm.frozen)TextButton({vm.extra("forget",obj("id" to r.s("id"))){selected=null}},enabled=!vm.busy){Text("Удалить из избранного",color=c.error)}
        }
    }
}
