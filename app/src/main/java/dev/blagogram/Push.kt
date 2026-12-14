package dev.blagogram

import android.Manifest
import android.app.*
import android.content.*
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.runtime.*
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.*
import kotlinx.coroutines.*

@Composable
fun Notifications(vm: Model) {
    if (BuildConfig.FCM_PROJECT.isEmpty()) return
    val scope = rememberCoroutineScope()
    val ask = rememberLauncherForActivityResult(RequestPermission()) {}
    LaunchedEffect(vm.uid) {
        if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        runCatching {
            if (FirebaseApp.getApps(vm.net.app).isEmpty())
                FirebaseApp.initializeApp(
                    vm.net.app,
                    FirebaseOptions.Builder()
                        .setProjectId(BuildConfig.FCM_PROJECT)
                        .setApplicationId(BuildConfig.FCM_APP_ID)
                        .setApiKey(BuildConfig.FCM_API_KEY)
                        .setGcmSenderId(BuildConfig.FCM_SENDER)
                        .build(),
                )
            FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
                scope.launch { runCatching { vm.net.rpc("push", obj("token" to token)) } }
            }
        }
    }
}

class Push : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        val net = Network(applicationContext)
        if (net.uid.isNotBlank())
            CoroutineScope(Dispatchers.IO).launch {
                runCatching { net.rpc("push", obj("token" to token)) }
            }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel("inbox", "Переписка", NotificationManager.IMPORTANCE_HIGH)
        )
        val intent =
            PendingIntent.getActivity(
                this,
                0,
                Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE,
            )
        val text =
            when (message.data["kind"]) {
                "call" -> "Входящий звонок"
                "message" -> "Новое сообщение"
                "freeze" -> "Включён режим чтения"
                "unfreeze" -> "Заморозка снята"
                "gift" -> "Вам отправили подарок"
                else -> "Обновление кошелька"
            }
        manager.notify(
            System.currentTimeMillis().toInt(),
            Notification.Builder(this, "inbox")
                .setSmallIcon(R.drawable.mark)
                .setContentTitle("Blagogram")
                .setContentText(text)
                .setAutoCancel(true)
                .setContentIntent(intent)
                .build(),
        )
    }
}
