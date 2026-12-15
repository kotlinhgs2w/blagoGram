package dev.blagogram

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.*
import kotlin.math.*
import org.json.JSONArray

internal data class Decal(
    val id: String, val art: String, val x: Int, val y: Int,
    val scale: Int = 24, val angle: Int = 0,
) {
    fun payload() = obj("id" to id, "x" to x, "y" to y, "scale" to scale, "angle" to angle)

    fun move(dx: Float, dy: Float, width: Float, height: Float) = copy(
        x = (x + dx * 1000f / width.coerceAtLeast(1f)).roundToInt().coerceIn(0,1000),
        y = (y + dy * 1000f / height.coerceAtLeast(1f)).roundToInt().coerceIn(0,1000),
    )
}

internal fun Obj.decals() = rows("stickers").map {
    Decal(it.s("id"),it.s("art"),it.getInt("x"),it.getInt("y"),it.getInt("scale"),it.getInt("angle"))
}

@Stable
internal class StickerEditor(initial: List<Decal>) {
    var layers by mutableStateOf(initial)
        private set
    var focus by mutableStateOf("")
    fun update(next: Decal) {
        layers = layers.map { if (it.id == next.id) next else it }
    }
    fun add(id: String, art: String) {
        if (layers.size >= 8 || layers.any { it.id == id }) return
        val positions = listOf(935 to 80, 820 to 850, 580 to 900, 970 to 540,
            345 to 920, 95 to 920, 675 to 490, 475 to 530)
        val (x,y) = positions.firstOrNull { (a,b) -> layers.none { it.x == a && it.y == b } }
            ?: positions[layers.size]
        layers = layers + Decal(id,art,x,y,angle = if (layers.size % 2 == 0) 10 else -9)
        focus = id
    }
    fun remove() {
        layers = layers.filterNot { it.id == focus }
        focus = ""
    }
    fun payload() = JSONArray(layers.map { it.payload() })
}

@Composable
private fun StickerImage(art: String) {
    val bitmap = imageLayer(art)
    if (bitmap == null) {
        Text(designs[art]?.substringAfter(" · ") ?: art,fontSize = 10.sp,maxLines = 2)
        return
    }
    val outline = ColorFilter.tint(Color.White)
    // Offset copies of the alpha silhouette create a die-cut paper edge.
    for (i in 0..7) {
        val angle = PI * i / 4
        Image(bitmap,null,Modifier.fillMaxSize().offset(
            (cos(angle)*1.45).dp,(sin(angle)*1.45).dp),colorFilter = outline)
    }
    Image(bitmap,designs[art],Modifier.fillMaxSize())
}

@Composable
internal fun StickerCanvas(layers: List<Decal>, editor: StickerEditor?, modifier: Modifier) {
    BoxWithConstraints(modifier) {
        val density = LocalDensity.current
        layers.forEachIndexed { index,layer ->
            key(layer.id.ifEmpty { index.toString() }) {
                val side = minOf(maxWidth * (layer.scale / 100f),maxHeight*.65f)
                val width = with(density) { (maxWidth-side).toPx() }
                val height = with(density) { (maxHeight-side).toPx() }
                val current by rememberUpdatedState(layer)
                val controls = if (editor == null) Modifier else Modifier
                    .pointerInput(layer.id,width,height) {
                        detectDragGestures(onDragStart = { editor.focus = layer.id }) { change, delta ->
                            change.consume()
                            editor.update(current.move(delta.x,delta.y,width,height))
                        }
                    }
                    .clickable { editor.focus = layer.id }
                Box(Modifier.offset {
                    IntOffset((width*layer.x/1000).roundToInt(),(height*layer.y/1000).roundToInt())
                }.size(side).then(controls).rotate(layer.angle.toFloat()).padding(3.dp)) {
                    StickerImage(layer.art)
                }
            }
        }
    }
}

@Composable
internal fun StickerTools(editor: StickerEditor, gifts: List<Obj>) {
    val available = gifts.filter { it.s("kind") == "gift" && it.s("art") in designs }
    val current = editor.layers.firstOrNull { it.id == editor.focus }
    Text("Наклейки   " + editor.layers.size + " / 8",style = MaterialTheme.typography.titleMedium)
    Note("Нажмите на подарок, затем перетащите его на карте. На опубликованной карте видны и наклейки из скрытых подарков.")
    if (available.isEmpty() && editor.layers.isEmpty()) Note("В коллекции пока нет подходящих подарков.")
    LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        items(available,key = { it.s("id") }) { gift ->
            val id = gift.s("id")
            val active = editor.layers.any { it.id == id }
            val shape = RoundedCornerShape(14.dp)
            Column(Modifier.width(68.dp).clip(shape).background(MaterialTheme.colorScheme.surfaceVariant)
                .border(2.dp,if (editor.focus == id) MaterialTheme.colorScheme.primary else Color.Transparent,shape)
                .clickable(enabled = active || editor.layers.size < 8) {
                    if (active) editor.focus = id else editor.add(id,gift.s("art"))
                }.padding(5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(54.dp)) { StickerImage(gift.s("art")) }
                Text((if (active) "✓ " else "")+"#"+gift.s("edition"),fontSize=10.sp,maxLines=1)
            }
        }
    }
    if (current != null) {
        Text(designs[current.art].orEmpty(),style = MaterialTheme.typography.labelLarge)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Note("Размер")
            Slider(current.scale.toFloat(),{ editor.update(current.copy(scale=it.roundToInt())) },
                Modifier.weight(1f),valueRange = 14f..36f)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Note("Поворот")
            Slider(current.angle.toFloat(),{ editor.update(current.copy(angle=it.roundToInt())) },
                Modifier.weight(1f),valueRange = -45f..45f)
        }
        TextButton({ editor.remove() }) { Text("Снять наклейку",color = MaterialTheme.colorScheme.error) }
    }
}
