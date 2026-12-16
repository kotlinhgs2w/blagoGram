package dev.blagogram

import android.graphics.Bitmap
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Instant
import kotlinx.coroutines.*

private fun ByteArray.hexText() = joinToString("") { "%02x".format(it) }
internal fun qrDigest(until: Long, proof: String) = MessageDigest.getInstance("SHA-256")
    .digest("blago-qr-v1/$until/$proof".toByteArray()).hexText()

internal data class PairCode(val until: Long, val hash: String) {
    val label get() = hash.take(8).uppercase().chunked(4).joinToString(" ")
    fun payload() = "blagogram:pair:v1:$until:$hash"
}

internal fun parsePair(text: String, now: Long): PairCode? {
    val match = Regex("blagogram:pair:v1:([0-9]{10}):([a-f0-9]{64})").matchEntire(text) ?: return null
    val deadline = match.groupValues[1].toLong()
    if (deadline - now !in 1L..120L) return null
    return PairCode(deadline,match.groupValues[2])
}

private fun drawCode(code: PairCode): ImageBitmap = renderQR(code.payload())
internal fun renderQR(value:String): ImageBitmap {
    val grid = QRCodeWriter().encode(value, BarcodeFormat.QR_CODE, 600, 600)
    val pixels = IntArray(600*600) {
        val x=it%600
        val y=it/600
        val t=(x+y)/1200f
        if (grid[x,y]) android.graphics.Color.rgb((73+126*t).toInt(),35,(195-103*t).toInt()) else -1
    }
    return Bitmap.createBitmap(pixels,600,600,Bitmap.Config.ARGB_8888).asImageBitmap()
}

@Composable
internal fun LoginQr(vm: Model) {
    var generation by remember { mutableIntStateOf(0) }
    key(generation) {
        val secret = remember { ByteArray(32).also { SecureRandom().nextBytes(it) }.hexText() }
        val code = remember {
            val end = Instant.now().epochSecond + 100
            PairCode(end,qrDigest(end,secret))
        }
        var status by remember { mutableStateOf("") }
        var left by remember { mutableLongStateOf(100L) }
        val image = remember { drawCode(code) }
        LaunchedEffect(code) {
            val args = obj("proof" to secret,"valid_until" to code.until,"device_name" to Build.MODEL)
            while (true) {
                left = code.until - Instant.now().epochSecond
                if (left <= 0) { status = "Срок действия кода истёк"; break }
                try {
                    val response = vm.net.qr(false,args)
                    val token = response.s("token")
                    if (token.isNotEmpty()) {
                        status = "Вход подтверждён"
                        vm.login(obj("op" to "refresh","token" to token))
                        break
                    }
                    if (response.has("error")) {
                        status = "Проверьте время на обоих телефонах и обновите код"
                        break
                    }
                } catch (e: ApiError) {
                    status = "QR-вход недоступен. Проверьте обновление сервера 014."
                    break
                } catch (e: java.io.IOException) {
                    status = "Нет связи с сервером"
                    break
                }
                delay(2400)
            }
        }
        Column(Modifier.fillMaxWidth().padding(vertical=12.dp),horizontalAlignment=Alignment.CenterHorizontally) {
            if (status.isEmpty()) {
                Image(image,"QR-код входа",Modifier.size(198.dp).clip(RoundedCornerShape(26.dp)))
                Spacer(Modifier.height(18.dp))
                Text("Войти по QR-коду",fontSize=19.sp,fontWeight=FontWeight.Bold,color=Color.White)
                Text("На первом телефоне откройте Настройки → Активные сессии → Сканировать QR-код",
                    modifier=Modifier.padding(vertical=8.dp),color=Color(0xFFB2AEC5),textAlign=TextAlign.Center,
                    fontSize=14.sp,lineHeight=19.sp)
                Text(code.label+"  ·  "+left+" с",color=Color.White,letterSpacing=1.sp)
            } else {
                Text(status,color=Color.White,textAlign=TextAlign.Center)
                TextButton({ generation++ }, enabled = !vm.busy) { Text("Обновить код",color=Color(0xFFA595FF)) }
            }
        }
    }
}

@Composable
internal fun ApproveQr(vm: Model) {
    var pending by remember { mutableStateOf<PairCode?>(null) }
    var message by remember { mutableStateOf("") }
    val scanner = rememberLauncherForActivityResult(ScanContract()) { scan ->
        scan.contents?.let {
            pending = parsePair(it,Instant.now().epochSecond)
            if (pending == null) message = "Код не подходит или устарел. Обновите его на втором телефоне."
        }
    }
    Action("Сканировать QR-код",!vm.busy) {
        message = ""
        scanner.launch(ScanOptions().setDesiredBarcodeFormats(ScanOptions.QR_CODE)
            .setBeepEnabled(false).setOrientationLocked(false).setPrompt("Наведите камеру на QR-код Blagogram"))
    }
    if (message.isNotEmpty()) Note(message)
    pending?.let { code ->
        DialogBox("Разрешить вход?",{ pending = null }) {
            Text("Аккаунт @" + vm.me.s("username"))
            Text(code.label,fontSize=26.sp,fontWeight=FontWeight.Bold)
            Text("Подтверждайте только на своём втором телефоне, если символы совпадают. Новый телефон получит доступ к перепискам и балансу.")
            Action("Подтвердить вход",!vm.busy) {
                pending = null
                vm.runAction {
                    val r = vm.net.qr(true,obj("challenge_id" to code.hash,"valid_until" to code.until))
                    message = when {
                        r.b("ok") -> "Вход разрешён. Проверьте второй телефон."
                        r.s("error")=="rate" -> "Повторите через минуту"
                        else -> "Код устарел или уже использован"
                    }
                }
            }
        }
    }
}
