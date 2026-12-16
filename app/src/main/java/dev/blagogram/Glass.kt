package dev.blagogram

import android.os.Build
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.layer.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*

val mainTabs = listOf("Чаты", "Контакты", "Настройки", "Я")
private val tabTitles = listOf("Чаты", "Контакты", "Настройки", "Профиль")
val dockSpace = 94.dp

internal fun unreadLabel(total: Int) = when {
    total <= 0 -> ""
    total > 99 -> "99+"
    else -> total.toString()
}

// Sample just the strip behind the dock. Text, controls and icons stay on a sharp layer.
@Composable
fun GlassFrame(vm: Model, visible: Boolean, body: @Composable () -> Unit) {
    val live = visible && vm.glass && Build.VERSION.SDK_INT >= 31
    val scene = rememberGraphicsLayer()
    Box(Modifier.fillMaxSize()) {
        Box(if (!live) Modifier.fillMaxSize() else Modifier.fillMaxSize().drawWithContent {
            scene.record { this@drawWithContent.drawContent() }
            drawLayer(scene)
        }) { body() }
        if (visible) {
            val density = LocalDensity.current
            val radius = with(density) { 12.dp.toPx() }
            var bounds by remember { mutableStateOf(IntSize.Zero) }
            val effect = remember(live, radius, bounds) {
                when {
                    !live -> null
                    Build.VERSION.SDK_INT >= 33 && bounds.width > 0 && bounds.height > 0 ->
                        runCatching { liquidLens(bounds, radius) }
                            .getOrElse { BlurEffect(radius, radius, TileMode.Clamp) }
                    else -> BlurEffect(radius, radius, TileMode.Clamp)
                }
            }
            val tint = MaterialTheme.colorScheme.surface
            val selected = mainTabs.indexOf(vm.page).coerceAtLeast(0)
            var finger by remember { mutableStateOf<Float?>(null) }
            val index by animateFloatAsState(finger ?: selected.toFloat(),
                spring(dampingRatio = .77f, stiffness = if (finger == null) 450f else 1400f), label = "tab")
            val stretch by animateFloatAsState(if (finger != null) 1.34f else if (absDistance(index,selected) > .09f) 1.13f else 1f,
                tween(130), label = "lens")
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp)
                .widthIn(max = 480.dp).fillMaxWidth(.92f).height(66.dp)
                .shadow(10.dp, CircleShape, ambientColor = Color(0x55283950),
                    spotColor = Color(0x55283950)).clip(CircleShape)) {
                if (live) Spacer(Modifier.matchParentSize().onSizeChanged { bounds = it }.graphicsLayer { renderEffect = effect }
                    .drawBehind {
                        translate((size.width - scene.size.width) / 2f,
                            size.height + 10.dp.toPx() - scene.size.height) { drawLayer(scene) }
                    })
                val alpha = if (!live) .97f else vm.opacity
                Box(Modifier.matchParentSize()
                    .background(Brush.verticalGradient(listOf(tint.copy(alpha = alpha + .025f),
                        tint.copy(alpha = alpha - .08f), tint.copy(alpha = alpha))))
                    .border(1.dp, Brush.linearGradient(listOf(Color.White.copy(.65f),
                        Color.Gray.copy(.16f), Color.White.copy(.46f))), CircleShape))
                val accent = MaterialTheme.colorScheme.primary
                BoxWithConstraints(Modifier.fillMaxSize().padding(4.dp).pointerInput(vm.glass) {
                    if (vm.glass) detectHorizontalDragGestures(
                        onDragStart = { finger = tabPosition(it.x,size.width) },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            finger = tabPosition(change.position.x,size.width)
                        },
                        onDragCancel = { finger = null },
                        onDragEnd = {
                            val page = mainTabs[finger?.roundToInt() ?: mainTabs.indexOf(vm.page).coerceAtLeast(0)]
                            finger = null
                            if (vm.page != page) vm.go(page,root = true)
                        }
                    )
                }) {
                    val cell = maxWidth / 4
                    Box(Modifier.offset(x = cell * index).width(cell).fillMaxHeight()
                        .graphicsLayer { scaleX = stretch; scaleY = 1f + (stretch - 1f) * .32f }
                        .background(Brush.verticalGradient(listOf(accent.copy(.19f),accent.copy(.09f))),CircleShape)
                        .border(1.dp, Brush.linearGradient(listOf(Color.White.copy(.76f),
                            Color(0x883FE4D7), Color.White.copy(.24f), Color(0x99978DFF))),CircleShape))
                    Row(Modifier.fillMaxSize().selectableGroup()) {
                        mainTabs.forEachIndexed { i, page ->
                            val active = i == (finger?.roundToInt() ?: selected)
                            val ink = if (active) accent else MaterialTheme.colorScheme.onSurface
                            Column(Modifier.weight(1f).fillMaxHeight().clip(CircleShape)
                                .selectable(active, role = Role.Tab) {
                                    if (!active) vm.go(page, root = true)
                                }, verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(Modifier.size(25.dp).graphicsLayer {
                                    val zoom = if (finger == null) 1f else 1f + .18f * (1f - absDistance(index,i)).coerceAtLeast(0f)
                                    scaleX = zoom
                                    scaleY = zoom
                                }, contentAlignment = Alignment.Center) {
                                    when (i) {
                                        0 -> {
                                            ChatMark(ink,active)
                                            val count = unreadLabel(vm.home.rows("chats")
                                                .filterNot { it.b("archived") }.sumOf { it.optInt("unread") })
                                            if (count != "") Text(count,
                                                Modifier.align(Alignment.TopEnd).offset(11.dp,(-5).dp)
                                                    .background(accent,CircleShape).padding(horizontal = 4.dp),
                                                color = MaterialTheme.colorScheme.onPrimary, fontSize = 10.sp,
                                                lineHeight = 14.sp, fontWeight = FontWeight.Bold)
                                        }
                                        1 -> Icon(Icons.Default.AccountCircle,null,tint = ink)
                                        2 -> Icon(Icons.Default.Settings,null,tint = ink)
                                        else -> Face(vm,vm.me,23)
                                    }
                                }
                                Text(tabTitles[i], color = ink, maxLines = 1,
                                    fontSize = if (cell < 78.dp) 10.sp else 11.sp,
                                    lineHeight = 16.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun absDistance(x: Float, y: Int) = kotlin.math.abs(x - y)

@Composable
private fun ChatMark(ink: Color, active: Boolean) {
    Canvas(Modifier.size(23.dp)) {
        scale(size.width / 24f, size.height / 24f, pivot = androidx.compose.ui.geometry.Offset.Zero) {
            val bubble = Path().apply {
                moveTo(4f,16f)
                cubicTo(-2f,9f,4f,2f,12f,2f)
                cubicTo(25f,2f,26f,19f,12f,19f)
                lineTo(9f,18.7f)
                lineTo(3f,21f)
                close()
            }
            drawPath(bubble,ink,style = if (active) Fill else Stroke(2f,join = StrokeJoin.Round))
        }
    }
}

// Bend the sampled backdrop towards the curved rim, leaving the foreground untouched.
@androidx.annotation.RequiresApi(33)
private fun liquidLens(bounds: IntSize, radius: Float): RenderEffect {
    val lens = android.graphics.RuntimeShader("""
        uniform shader content;
        uniform float2 bounds;
        half4 main(float2 p) {
            float2 c = bounds * 0.5;
            float2 d = p - c;
            float axis = max(0.0, c.x - c.y);
            float2 normal = d - float2(clamp(d.x, -axis, axis), 0.0);
            float t = clamp(length(normal) / c.y, 0.0, 1.0);
            float bend = 0.21 * smoothstep(0.53, 1.0, t);
            return content.eval(p - normal * bend);
        }
    """)
    lens.setFloatUniform("bounds",bounds.width.toFloat(),bounds.height.toFloat())
    val refraction = android.graphics.RenderEffect.createRuntimeShaderEffect(lens,"content")
    val blur = android.graphics.RenderEffect.createBlurEffect(radius * .65f,radius * .65f,
        android.graphics.Shader.TileMode.CLAMP)
    return android.graphics.RenderEffect.createChainEffect(refraction,blur).asComposeRenderEffect()
}


internal fun tabPosition(x: Float, width: Int): Float =
    (x * mainTabs.size / width.coerceAtLeast(1) - .5f).coerceIn(0f, mainTabs.lastIndex.toFloat())
