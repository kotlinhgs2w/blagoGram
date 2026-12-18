package dev.blagogram

import android.content.ContentValues
import android.content.Intent
import android.media.MediaPlayer
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import kotlinx.coroutines.*

private fun mediaName(m: Obj): String {
    val ext = android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(m.s("mime")) ?: "bin"
    return "Blagogram-" + m.s("id").take(12) + "." + ext
}

fun shareMessage(vm: Model,m: Obj) = vm.runAction {
    val intent = Intent(Intent.ACTION_SEND)
    intent.type = m.s("mime").ifBlank { "text/plain" }
    intent.putExtra(Intent.EXTRA_TEXT,m.s("body"))
    if (m.s("path").isNotEmpty()) {
        val uri = FileProvider.getUriForFile(vm.net.app,vm.net.app.packageName+".files",vm.net.download(m.s("path")))
        intent.putExtra(Intent.EXTRA_STREAM,uri)
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    vm.net.app.startActivity(Intent.createChooser(intent,"Поделиться").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

@Composable
fun FileActions(vm: Model,m: Obj,close: () -> Unit) {
    val app = vm.net.app
    fun save(gallery: Boolean, destination: android.net.Uri? = null) = vm.runAction {
        val file = vm.net.download(m.s("path"))
        withContext(Dispatchers.IO) {
            val cr = app.contentResolver
            val uri = if (destination != null) destination else if (Build.VERSION.SDK_INT >= 29) {
                val table = when {
                    !gallery -> MediaStore.Downloads.EXTERNAL_CONTENT_URI
                    m.s("mime").startsWith("video/") -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                    else -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                }
                checkNotNull(cr.insert(table,ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME,mediaName(m))
                    put(MediaStore.MediaColumns.MIME_TYPE,m.s("mime"))
                    put(MediaStore.MediaColumns.IS_PENDING,1)
                }))
            } else error("destination")
            try {
                checkNotNull(cr.openOutputStream(uri)).use { output -> file.inputStream().use { it.copyTo(output) } }
                if (destination == null && Build.VERSION.SDK_INT >= 29)
                    cr.update(uri,ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING,0) },null,null)
            } catch (e: Exception) {
                if (destination == null) cr.delete(uri,null,null)
                throw e
            }
        }
        Toast.makeText(app,"Сохранено",Toast.LENGTH_SHORT).show()
        close()
    }
    val picker = rememberLauncherForActivityResult(CreateDocument(m.s("mime"))) { if (it != null) save(false,it) }
    if (Build.VERSION.SDK_INT < 29) MenuLine("Сохранить как…") { picker.launch(mediaName(m)) }
    else {
        if (m.s("mime").startsWith("image/") || m.s("mime").startsWith("video/"))
            MenuLine("Сохранить в галерею") { save(true) }
        MenuLine("Сохранить в загрузки") { save(false) }
    }
}

@Composable
fun MenuLine(text: String, danger: Boolean = false, click: () -> Unit) {
    TextButton(onClick = click,modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp)) {
        val ink = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
        Box(Modifier.size(24.dp),contentAlignment = Alignment.Center) {
            when {
                text == "Поделиться" -> Icon(Icons.Default.Share,null,tint = ink)
                text == "Изменить" -> Icon(Icons.Default.Edit,null,tint = ink)
                danger -> Icon(Icons.Default.Delete,null,tint = ink)
                text == "Сохранить в галерею" -> PhotoGlyph(text)
                else -> Canvas(Modifier.size(22.dp)) {
                    scale(size.width/24f,size.height/24f,Offset.Zero) {
                        val pen = Stroke(1.7f,cap=StrokeCap.Round,join=StrokeJoin.Round)
                        fun line(x:Float,y:Float,u:Float,v:Float) =
                            drawLine(ink,Offset(x,y),Offset(u,v),1.7f,StrokeCap.Round)
                        when {
                            text == "Копировать" -> {
                                drawRoundRect(ink,Offset(8f,8f),Size(13f,13f),CornerRadius(3f),style=pen)
                                drawPath(Path().apply { moveTo(5f,16f);lineTo(3f,16f);lineTo(3f,3f);lineTo(16f,3f);lineTo(16f,5f) },ink,style=pen)
                            }
                            text == "Копировать ссылку" -> rotate(-42f, Offset(12f,12f)) {
                                for (x in listOf(0f,14f)) drawRoundRect(ink,Offset(x,8f),Size(10f,8f),CornerRadius(4f),style=pen)
                                line(7f,12f,17f,12f)
                            }
                            text.startsWith("Сохранить") -> {
                                line(12f,2f,12f,16f);line(7f,11f,12f,16f);line(17f,11f,12f,16f);line(3f,21f,21f,21f)
                            }
                            text == "Ответить" || text == "Переслать" -> {
                                val left = text == "Ответить"
                                val x = if (left) 3f else 21f
                                val d = if (left) 1f else -1f
                                line(x,9f,x+5f*d,4f);line(x,9f,x+5f*d,14f)
                                drawPath(Path().apply { moveTo(x,9f);lineTo(12f,9f);quadraticBezierTo(24f-x,9f,24f-x,20f) },ink,style=pen)
                            }
                            else -> rotate(36f,Offset(12f,12f)) {
                                drawPath(Path().apply { moveTo(6f,3f);lineTo(18f,3f);lineTo(16f,10f);lineTo(20f,14f);lineTo(4f,14f);lineTo(8f,10f);close() },ink,style=pen)
                                line(12f,14f,12f,22f)
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.width(14.dp))
        Text(text,Modifier.weight(1f),color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            fontSize = 16.sp)
    }
}

@Composable
fun CopyOptions(vm: Model,m: Obj,close: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    fun copy(s: String) {
        clipboard.setText(AnnotatedString(s))
        Toast.makeText(vm.net.app,"Скопировано",Toast.LENGTH_SHORT).show()
        close()
    }
    if (m.s("body").isNotEmpty()) MenuLine("Копировать") { copy(m.s("body")) }
    MenuLine("Копировать ссылку") { copy(messageLink(m.s("chat"),m.s("id"),m.s("created_at"))) }
    if (m.s("path").isNotEmpty()) FileActions(vm,m,close)
    MenuLine("Поделиться") { shareMessage(vm,m); close() }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatImage(vm: Model,m: Obj,compact:Boolean=false,menu: () -> Unit) {
    var full by remember { mutableStateOf(false) }
    val path = m.s("path")
    Box(Modifier.size(if(compact)106.dp else 215.dp).combinedClickable(onClick = { full = true },onLongClick = menu),
        contentAlignment = Alignment.Center) {
        Text("Открыть фото")
        Photo(vm,path,Modifier.fillMaxSize(),false)
    }
    if (full) Dialog({ full = false }, DialogProperties(usePlatformDefaultWidth = false)) {
        var zoom by remember { mutableFloatStateOf(1f) }
        var offset by remember { mutableStateOf(Offset.Zero) }
        val gestures = rememberTransformableState { scale,pan,_ ->
            zoom = (zoom * scale).coerceIn(1f,5f)
            offset = if (zoom == 1f) Offset.Zero else offset + pan
        }
        Box(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding()) {
            Photo(vm,path,Modifier.fillMaxSize().transformable(gestures).graphicsLayer {
                scaleX = zoom; scaleY = zoom; translationX = offset.x; translationY = offset.y
            },false)
            IconButton({ full = false }) { Icon(Icons.Default.Close,"Закрыть",tint = Color.White) }
            if (!vm.frozen) IconButton({ full = false; menu() },Modifier.align(Alignment.TopEnd)) {
                Icon(Icons.Default.MoreVert,"Действия",tint = Color.White)
            }
        }
    }
}

@Composable
fun AudioBubble(vm: Model,m: Obj) {
    val path = m.s("path")
    val player = remember(path) { MediaPlayer() }
    var wave by remember(path){mutableStateOf<FloatArray?>(null)}
    var ready by remember(path) { mutableStateOf(false) }
    var failed by remember(path) { mutableStateOf(false) }
    var playing by remember(path) { mutableStateOf(false) }
    var position by remember(path) { mutableFloatStateOf(0f) }
    var duration by remember(path) { mutableIntStateOf(1) }
    DisposableEffect(player) { onDispose { player.release() } }
    LaunchedEffect(player) {
        try {
            val file = vm.net.download(path)
            player.setOnPreparedListener { duration = it.duration.coerceAtLeast(1); ready = true }
            player.setOnCompletionListener { playing = false; position = 0f; it.seekTo(0) }
            player.setOnErrorListener { _,_,_ -> failed = true; playing = false; true }
            player.setDataSource(file.path)
            player.prepareAsync()
            if(m.s("mime")=="audio/mp4") wave=runCatching{audioPeaks(file.path)}.getOrNull()
        } catch (e: CancellationException) { throw e } catch (_: Exception) { failed = true }
    }
    LaunchedEffect(playing,vm.enabled) {
        if (playing && !vm.enabled) { player.pause(); playing = false }
        while (playing && vm.enabled) { position = player.currentPosition.toFloat(); delay(200) }
    }
    if (failed) TextButton({ vm.openFile(m) }) { Text("Открыть аудио") }
    else Row(Modifier.width(235.dp),verticalAlignment = Alignment.CenterVertically) {
        FilledIconButton({
            if (playing) player.pause() else player.start()
            playing = !playing
        },enabled = ready) {
            if (playing) Text("Ⅱ") else Icon(Icons.Default.PlayArrow,"Слушать")
        }
        Column(Modifier.weight(1f)) {
            if (ready) {
                wave?.let{heights->
                    val ink=MaterialTheme.colorScheme.primary
                    Canvas(Modifier.fillMaxWidth().height(22.dp)){
                        val dx=size.width/heights.size
                        heights.forEachIndexed{i,h->
                            val x=(i+.5f)*dx
                            val y=maxOf(1f,center.y*h)
                            drawLine(ink.copy(if(i<position/duration*heights.size)1f else .38f),Offset(x,center.y-y),Offset(x,center.y+y),dx*.6f,StrokeCap.Round)
                        }
                    }
                }
                Slider(position.coerceIn(0f,duration.toFloat()),{ player.seekTo(it.toInt());position = it },
                    Modifier.height(32.dp),valueRange = 0f..duration.toFloat())
                val seconds = (if (position > 0) position.toInt() else duration) / 1000
                Note("%d:%02d".format(seconds/60,seconds%60))
            } else LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }
}

@Composable
fun PhotoGlyph(label: String) {
    val ink = MaterialTheme.colorScheme.onSurface
    Canvas(Modifier.size(22.dp).semantics { contentDescription = label }) {
        drawRoundRect(ink,cornerRadius = CornerRadius(5.dp.toPx()),style=Stroke(1.7.dp.toPx()))
        drawCircle(ink,2.dp.toPx(),Offset(size.width*.7f,size.height*.28f))
        drawPath(Path().apply {
            moveTo(0f,size.height*.75f)
            lineTo(size.width*.35f,size.height*.42f)
            lineTo(size.width*.83f,size.height*.98f)
        },ink,style=Stroke(1.7.dp.toPx()))
    }
}

// Sample decoded PCM peaks rather than drawing a random pattern.
private suspend fun audioPeaks(path:String):FloatArray = withContext(Dispatchers.IO){
    val extractor=android.media.MediaExtractor()
    try {
        extractor.setDataSource(path)
        val track=(0 until extractor.trackCount).first{extractor.getTrackFormat(it).getString("mime")?.startsWith("audio/")==true}
        extractor.selectTrack(track)
        val fmt=extractor.getTrackFormat(track)
        val duration=fmt.getLong(android.media.MediaFormat.KEY_DURATION)
        require(duration in 1..300000000L)
        val decoder=android.media.MediaCodec.createDecoderByType(requireNotNull(fmt.getString("mime")))
        val bins=FloatArray(42)
        try{
            decoder.configure(fmt,null,null,0)
            decoder.start()
            var end=false
            val info=android.media.MediaCodec.BufferInfo()
            val eos=android.media.MediaCodec.BUFFER_FLAG_END_OF_STREAM
            val until=android.os.SystemClock.elapsedRealtime()+5000L
            while(android.os.SystemClock.elapsedRealtime()<until){
                ensureActive()
                if(!end){
                    val k=decoder.dequeueInputBuffer(5000L)
                    if(k>=0){
                        val n=extractor.readSampleData(requireNotNull(decoder.getInputBuffer(k)),0)
                        end=n<0
                        decoder.queueInputBuffer(k,0,n.coerceAtLeast(0),extractor.sampleTime.coerceAtLeast(0),if(end)eos else 0)
                        if(!end)extractor.advance()
                    }
                }
                val k=decoder.dequeueOutputBuffer(info,5000L)
                if(k>=0){
                    val pos=(info.presentationTimeUs*bins.size/duration).toInt().coerceIn(bins.indices)
                    val b=decoder.getOutputBuffer(k)?.order(java.nio.ByteOrder.nativeOrder())?.asShortBuffer()
                    if(b!=null)while(b.hasRemaining())bins[pos]=maxOf(bins[pos],kotlin.math.abs(b.get().toFloat()))
                    decoder.releaseOutputBuffer(k,false)
                    if((info.flags and eos)!=0)break
                }
            }
        }finally{decoder.release()}
        val max=bins.max().coerceAtLeast(1f)
        for(i in bins.indices)bins[i]=kotlin.math.sqrt(bins[i]/max)
        bins
    } finally { extractor.release() }
}
