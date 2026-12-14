package dev.blagogram

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.*

val designs =
    linkedMapOf(
        "EmeraldPlush" to "Plush Pepe · Emerald Plush",
        "Pumpkin" to "Plush Pepe · Pumpkin",
        "AquaPlush" to "Plush Pepe · Aqua Plush",
        "MidasPepe" to "Plush Pepe · Midas Pepe",
        "Classic" to "Durov’s Cap · Classic",
        "Aurora" to "Durov’s Cap · Aurora",
        "Neon" to "Durov’s Cap · Neon",
        "Shadow" to "Durov’s Cap · Shadow",
        "AzureGem" to "Heart Locket · Azure Gem",
        "999Karat" to "Precious Peach · 999 Karat",
        "BlueLagoon" to "Magic Potion · Blue Lagoon",
        "AquaAtoll" to "Loot Bag · Aqua Atoll",
    )
val backdrops =
    linkedMapOf(
        "Black" to 0xFF171819,
        "Onyx_Black" to 0xFF43474A,
        "Midnight_Blue" to 0xFF284979,
        "Dark_Lilac" to 0xFF785294,
        "Gunmetal" to 0xFF536675,
        "Emerald" to 0xFF288968,
        "Sapphire" to 0xFF354D9E,
        "Burgundy" to 0xFF832C47,
        "Cyberpunk" to 0xFFBD2F93,
        "Pure_Gold" to 0xFFAB7E21,
    )
val motifs =
    listOf("Crown", "Diamond", "Planet", "Star", "Sparks", "Heart", "Cap", "All-Seeing_Eye")

fun pretty(s: String) = s.replace('_', ' ')

private object Gallery {
    private const val base =
        "https://raw.githubusercontent.com/sendboc/Gifts-Assets/b17b2072f0d760b29aba2ce5b6ad502e0a4ac44b/"
    private val http = OkHttpClient.Builder().followRedirects(false).build()
    private val bitmaps = LruCache<String, ImageBitmap>(24)
    private val limit = Semaphore(4)
    private val locks = Array(17) { kotlinx.coroutines.sync.Semaphore(1) }
    @Volatile private var manifest: Obj? = null

    suspend fun get(ctx: Context, key: String): ImageBitmap? =
        withContext(Dispatchers.IO) {
            if (key.isBlank()) return@withContext null
            locks[(key.hashCode().ushr(1)) % locks.size].withPermit {
                bitmaps.get(key)?.let {
                    return@withContext it
                }
                val index =
                    manifest
                        ?: Obj(
                                ctx.assets.open("gallery.json").bufferedReader().use {
                                    it.readText()
                                }
                            )
                            .also { manifest = it }
                val row = index.optJSONObject(key) ?: return@withContext null
                val file = File(ctx.cacheDir, "gift-" + row.s("sha256"))
                val bytes =
                    if (file.isFile) file.readBytes()
                    else
                        limit.withPermit {
                            val url = base.toHttpUrlSafe(row.s("path"))
                            http.newCall(Request.Builder().url(url).build()).execute().use { res ->
                                require(res.isSuccessful)
                                val body = requireNotNull(res.body)
                                val n = row.getInt("size")
                                require(n in 1..2000000)
                                val source = body.source()
                                require(!source.request(n.toLong() + 1))
                                source.readByteArray(n.toLong())
                            }
                        }
                val hash =
                    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") {
                        "%02x".format(it)
                    }
                if (hash != row.s("sha256")) {
                    file.delete()
                    return@withContext null
                }
                if (!file.exists()) file.writeBytes(bytes)
                val opts =
                    BitmapFactory.Options().apply {
                        inSampleSize = if (key in motifs) 8 else if (key in designs) 2 else 1
                    }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.asImageBitmap()?.also {
                    bitmaps.put(key, it)
                }
            }
        }

    private fun String.toHttpUrlSafe(path: String) =
        this + path.replace(" ", "%20").replace("'", "%27") + ".png"
}

@Composable
private fun imageLayer(key: String): ImageBitmap? {
    val app = LocalContext.current.applicationContext
    var image by remember(key) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(key) { image = runCatching { Gallery.get(app, key) }.getOrNull() }
    return image
}

@Composable
fun Backdrop(bg: String, pattern: String, chat: Boolean = false) {
    val texture = imageLayer(bg)
    val symbol = imageLayer(pattern)
    val center = Color(backdrops[bg] ?: 0xFF44484B)
    Box(
        Modifier.fillMaxSize().background(Brush.radialGradient(listOf(center, Color(0xFF080910))))
    ) {
        texture?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        Canvas(Modifier.fillMaxSize()) {
            val spacing = if (chat) 68.dp.toPx() else size.minDimension / 3.2f
            if (spacing <= 0f) return@Canvas
            val side = (spacing * 0.49f).toInt().coerceAtLeast(1)
            for (row in 0..(size.height / spacing).toInt() + 1) {
                for (col in -1..(size.width / spacing).toInt() + 1) {
                    val x = spacing * (col + (row % 2) * 0.5f + 0.12f)
                    val y = row * spacing + spacing * 0.12f
                    if (symbol != null)
                        drawImage(
                            symbol,
                            dstOffset = IntOffset(x.toInt(), y.toInt()),
                            dstSize = IntSize(side, side),
                            alpha = if (chat) 0.1f else 0.16f,
                            colorFilter = ColorFilter.tint(Color.White),
                        )
                    else
                        drawCircle(
                            Color.White.copy(alpha = .12f),
                            spacing * .045f,
                            androidx.compose.ui.geometry.Offset(x, y),
                        )
                }
            }
        }
        if (chat) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .18f)))
    }
}

@Composable
fun Art(i: Obj, large: Boolean = false, square: Boolean = false) {
    val code = i.s("art")
    val model = code in designs
    val pic = if (model) imageLayer(code) else null
    Box(
        (if (square) Modifier.fillMaxSize() else Modifier.fillMaxWidth().height(if (large) 214.dp else 144.dp)).clip(soft),
        contentAlignment = Alignment.Center,
    ) {
        Backdrop(i.s("backdrop").ifEmpty { "Onyx_Black" }, i.s("pattern").ifEmpty { "Star" })
        if (pic != null) Image(pic, designs[code], Modifier.fillMaxSize(if (square) .79f else .88f))
        else if (model)
            Text(
                designs.getValue(code).replace(" · ", "\n"),
                Modifier.padding(12.dp),
                fontWeight = FontWeight.Bold,
                color = Color.White,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        else
            Text(
                code,
                Modifier.padding(8.dp),
                fontWeight = FontWeight.Bold,
                fontSize =
                    when {
                        code.length > 10 -> 14.sp
                        code.length > 4 -> 22.sp
                        else -> 34.sp
                    },
                color = Color.White,
            )
        if (i.s("edition") != "")
            Text(
                "#" + i.s("edition"),
                Modifier.align(Alignment.TopEnd).padding(6.dp).background(Color(0x99000000),soft).padding(horizontal=5.dp,vertical=1.dp),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )
    }
}

@Composable
fun WallpaperSettings(vm: Model) {
    Sheet {
        Title("Фон чатов")
        if (vm.wallpaper != "")
            Box(Modifier.fillMaxWidth().height(100.dp).clip(soft)) {
                Backdrop(vm.wallpaper, vm.motif, true)
            }
        val colors = listOf("По теме") + backdrops.keys.map(::pretty)
        Chips(colors, pretty(vm.wallpaper).ifEmpty { "По теме" }) {
            vm.wallpaper = if (it == "По теме") "" else it.replace(' ', '_')
            vm.net.prefs.edit().putString("wallpaper", vm.wallpaper).apply()
        }
        if (vm.wallpaper != "")
            Chips(motifs.map(::pretty), pretty(vm.motif)) {
                vm.motif = it.replace(' ', '_')
                vm.net.prefs.edit().putString("motif", vm.motif).apply()
            }
        Note("Изображения загружаются с GitHub при первом просмотре.")
    }
}
