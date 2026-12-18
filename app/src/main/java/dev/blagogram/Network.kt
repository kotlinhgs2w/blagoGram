package dev.blagogram

import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.io.*
import java.security.KeyStore
import java.util.UUID
import javax.crypto.*
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.*
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

typealias Obj = JSONObject

fun obj(vararg pairs: Pair<String, Any?>) =
    Obj().apply { pairs.forEach { put(it.first, it.second) } }

fun Obj.s(k: String) = if (isNull(k)) "" else optString(k)

fun Obj.b(k: String) = optBoolean(k)

fun Obj.rows(k: String = "rows"): List<Obj> {
    val a = optJSONArray(k) ?: return emptyList()
    return List(a.length()) { a.getJSONObject(it) }.filterNot {
        (k == "gifts" || k == "stickers" || it.s("kind") == "gift") && it.s("art") in retiredModels
    }
}

fun nonce() = UUID.randomUUID().toString()

fun validProject(url: String, key: String) =
    Regex("https://[a-z0-9]{20}\\.supabase\\.co").matches(url) &&
        Regex("sb_publishable_[a-zA-Z0-9_-]{12,}").matches(key)

fun validPassword(value: String): Boolean {
    if (value.length !in 12..128) return false
    val points = value.codePoints().toArray()
    return points.any { Character.isLetter(it) } && value.any { it in '0'..'9' } &&
        points.toSet().size >= 6
}

internal fun identityReason(status: Int, code: String, op: String): String = when {
    status == 429 -> "rate"
    status == 409 || code == "username_taken" -> "username_taken"
    code == "password_policy" -> "password_policy"
    code == "signing_unavailable" -> "signing_unavailable"
    status >= 500 -> "backend_unavailable"
    status == 401 -> "auth"
    status == 400 && op == "register" -> "registration_failed"
    else -> "identity_failed"
}

class Vault(context: Context) {
    private val prefs = context.getSharedPreferences("private", 0)
    private val key by lazy {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        ks.getKey("bg", null)
            ?: KeyGenerator.getInstance("AES", "AndroidKeyStore")
                .apply {
                    init(
                        KeyGenParameterSpec.Builder(
                                "bg",
                                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                            )
                            .setBlockModes("GCM")
                            .setEncryptionPaddings("NoPadding")
                            .build()
                    )
                }
                .generateKey()
    }

    fun write(k: String, value: String) {
        if (value.isEmpty()) {
            prefs.edit().remove(k).apply()
            return
        }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key)
        c.updateAAD(k.toByteArray())
        prefs
            .edit()
            .putString(
                k,
                Base64.encodeToString(c.iv + c.doFinal(value.toByteArray()), Base64.NO_WRAP),
            )
            .apply()
    }

    fun read(k: String): String = runCatching {
        val raw = Base64.decode(prefs.getString(k, null) ?: return "", Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, raw, 0, 12))
        c.updateAAD(k.toByteArray())
        String(c.doFinal(raw, 12, raw.size - 12))
    }
        .getOrDefault("")
}

class ApiError(val reason: String) : Exception(reason)

class Network(val app: Context) {
    val vault = Vault(app)
    val prefs = app.getSharedPreferences("config", 0)
    // Optional public settings added when packaging a server-specific debug APK.
    private val defaults = if (BuildConfig.DEBUG && BuildConfig.SUPABASE_URL.isEmpty()) {
        runCatching {
            app.assets.open("connection.json").bufferedReader().use { Obj(it.readText()) }
                .takeIf { validProject(it.s("url"), it.s("key")) }
        }.getOrNull()
    } else null
    var url = prefs.getString("url", defaults?.s("url") ?: BuildConfig.SUPABASE_URL)!!.trimEnd('/')
    var key = prefs.getString("key", defaults?.s("key") ?: BuildConfig.SUPABASE_PUBLISHABLE_KEY)!!
    private val http = OkHttpClient.Builder().followRedirects(false).build()
    @Volatile var session = Obj(vault.read("session").ifBlank { "{}" })
    val uid
        get() = session.s("uid")

    private var socket: WebSocket? = null
    private var seq = 1
    @Volatile private var connected = false

    private fun request(path: String, access: String = "") =
        Request.Builder().url(url + path).header("apikey", key).apply {
            if (access.isNotEmpty()) header("Authorization", "Bearer $access")
        }

    private fun post(path: String, data: Obj, token: String = ""): Obj {
        val req =
            request(path, token)
                .post(data.toString().toRequestBody("application/json".toMediaType()))
                .build()
        return http.newCall(req).execute().use {
            val body = it.body?.string().orEmpty()
            if (!it.isSuccessful && path.endsWith("/identity")) {
                val reason = runCatching { Obj(body).s("error") }.getOrDefault("")
                throw ApiError(identityReason(it.code, reason, data.s("op")))
            }
            if (!it.isSuccessful)
                throw ApiError(
                    when (it.code) {
                        401 -> "session"
                        429 -> "rate"
                        else -> runCatching { Obj(body).s("message") }.getOrDefault("error")
                    }
                )
            Obj(body)
        }
    }

    @Synchronized
    fun clear() {
        close()
        session = Obj()
        vault.write("session", "")
    }

    @Synchronized
    fun login(data: Obj): Obj {
        val result = post("/functions/v1/identity", data.put("device", Build.MODEL))
        val code = result.s("code")
        result.remove("code")
        result.put("renew", System.currentTimeMillis() + 720000)
        vault.write("session", result.toString())
        session = result
        close()
        return obj("code" to code)
    }

    @Synchronized
    private fun access(): String {
        if (uid.isEmpty()) throw ApiError("session")
        if (session.optLong("renew") <= System.currentTimeMillis()) {
            try {
                login(obj("op" to "refresh", "token" to session.s("token")))
            } catch (e: ApiError) {
                if (e.reason == "auth") throw ApiError("session")
                throw e
            }
        }
        return session.s("access")
    }

    suspend fun card(owner: String, style: String? = null, published: Boolean? = null) =
        withContext(Dispatchers.IO) {
            post("/rest/v1/rpc/blago_card",obj("target_id" to owner,"new_style" to style,"show_card" to published),access())
        }

    suspend fun saveStickers(style: String, stickers: JSONArray) =
        withContext(Dispatchers.IO) {
            post("/rest/v1/rpc/blago_save_stickers",
                obj("new_style" to style,"show_card" to true,"stickers" to stickers),access())
        }

    suspend fun available(name: String) =
        withContext(Dispatchers.IO) {
            post("/functions/v1/identity", obj("op" to "available", "username" to name))
                .b("available")
        }

    internal suspend fun buyGift(gift: StandardGift, target: String, requestId: String) =
        withContext(Dispatchers.IO) {
            val result = post("/rest/v1/rpc/blago_regular", obj("model_key" to gift.key,
                "recipient_id" to target, "request_id" to requestId, "quoted_price" to gift.cost), access())
            check(result.b("ok"))
        }

    suspend fun qr(approve: Boolean, args: Obj) = withContext(Dispatchers.IO) {
        val method = if (approve) "approve" else "claim"
        post("/rest/v1/rpc/blago_qr_" + method, args, if (approve) access() else "")
    }

    suspend fun showcase(op:String,p:Obj=Obj()) = withContext(Dispatchers.IO) { post("/rest/v1/rpc/blago_showcase",obj("op" to op,"p" to p),access()) }
    suspend fun plus(op:String,p:Obj=Obj()) = withContext(Dispatchers.IO) { post("/rest/v1/rpc/blago_plus",obj("op" to op,"p" to p),access()) }
    suspend fun rpc(op: String, p: Obj = Obj()) =
        withContext(Dispatchers.IO) {
            post("/rest/v1/rpc/blago", obj("op" to op, "p" to p), access())
        }

    fun close() {
        socket?.cancel()
        socket = null
        connected = false
    }

    fun listen(onChange: () -> Unit) {
        if (socket != null && connected) {
            socket?.send(
                obj(
                        "topic" to "phoenix",
                        "event" to "heartbeat",
                        "payload" to Obj(),
                        "ref" to (++seq).toString(),
                    )
                    .toString()
            )
            return
        }
        close()
        val token = session.s("access")
        val req =
            Request.Builder()
                .url(
                    url.replaceFirst("https", "wss") +
                        "/realtime/v1/websocket?apikey=$key&vsn=1.0.0"
                )
                .build()
        socket =
            http.newWebSocket(
                req,
                object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) {
                        connected = true
                        val filter =
                            obj(
                                "event" to "INSERT",
                                "schema" to "public",
                                "table" to "notifications",
                                "filter" to "uid=eq.$uid",
                            )
                        val config =
                            obj(
                                "postgres_changes" to JSONArray().put(filter),
                                "broadcast" to obj("ack" to false, "self" to false),
                                "presence" to obj("key" to ""),
                            )
                        webSocket.send(
                            obj(
                                    "topic" to "realtime:inbox",
                                    "event" to "phx_join",
                                    "payload" to obj("config" to config, "access_token" to token),
                                    "ref" to "1",
                                )
                                .toString()
                        )
                    }

                    override fun onMessage(webSocket: WebSocket, text: String) {
                        if (runCatching { Obj(text).s("event") }.getOrNull() == "postgres_changes")
                            onChange()
                    }

                    override fun onFailure(
                        webSocket: WebSocket,
                        t: Throwable,
                        response: Response?,
                    ) {
                        connected = false
                    }

                    override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                        connected = false
                    }
                },
            )
    }

    suspend fun upload(uri: Uri?, voice: File? = null): Obj =
        withContext(Dispatchers.IO) {
            val cr = app.contentResolver
            val type =
                if (voice != null) "audio/mp4" else cr.getType(uri!!) ?: throw ApiError("file")
            val filename =
                if (voice != null) "Голосовое.m4a"
                else
                    cr.query(uri!!, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                        if (it.moveToFirst()) it.getString(0) else null
                    } ?: "Файл"
            val stream = voice?.inputStream() ?: cr.openInputStream(uri!!) ?: throw ApiError("file")
            val bytes = stream.use {
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(32768)
                while (true) {
                    val n = it.read(buffer)
                    if (n < 0) break
                    if (out.size() + n > 15728640) throw ApiError("file")
                    out.write(buffer, 0, n)
                }
                out.toByteArray()
            }
            obj("path" to sendMedia(bytes, type), "file" to filename)
        }

    suspend fun copyAttachment(m: Obj): String = withContext(Dispatchers.IO) {
        val f = download(m.s("path"))
        require(f.length() in 1L..15728640L)
        sendMedia(f.readBytes(),m.s("mime"))
    }

    private fun sendMedia(bytes: ByteArray, type: String): String {
        val req = request("/functions/v1/media", access())
            .post(bytes.toRequestBody(type.toMediaType()))
            .build()
        val path = http.newCall(req).execute().use {
            if (!it.isSuccessful) throw ApiError(if (it.code == 429) "rate" else "file")
            Obj(it.body!!.string()).getString("path")
        }
        require(path.matches(Regex("[0-9a-f-]{36}/[0-9a-f-]{36}")))
        if (type.startsWith("image/") || type.startsWith("audio/")) runCatching {
            val file = File(app.cacheDir,"open/" + uid + "/" + path.substringAfter('/'))
            file.parentFile?.mkdirs()
            val temp = File.createTempFile("sent","tmp",app.cacheDir)
            try { temp.writeBytes(bytes); temp.renameTo(file) } finally { temp.delete() }
        }
        return path
    }

    suspend fun uploadPhoto(bitmap: android.graphics.Bitmap): String = withContext(Dispatchers.IO) {
        sendMedia(bitmap.avatarBytes(), "image/jpeg")
    }

    suspend fun uploadAvatar(bitmap: android.graphics.Bitmap): String =
        withContext(Dispatchers.IO) {
            try {
                sendMedia(bitmap.avatarBytes(), "image/jpeg")
            } catch (e: ApiError) {
                if (e.reason == "file") throw ApiError("avatar_upload")
                throw e
            }
        }

    suspend fun download(path: String): File =
        withContext(Dispatchers.IO) {
            require(path.matches(Regex("[0-9a-f-]{36}/[0-9a-f-]{36}")))
            val file = File(app.cacheDir, "open/" + uid + "/" + path.substringAfter('/'))
            if (!file.exists()) {
                file.parentFile?.mkdirs()
                val temp = File.createTempFile("get", "tmp", app.cacheDir)
                try {
                    http
                        .newCall(
                            request("/storage/v1/object/authenticated/media/$path", access())
                                .build()
                        )
                        .execute()
                        .use {
                            if (!it.isSuccessful) throw ApiError("file")
                            temp.outputStream().use { out -> it.body!!.byteStream().copyTo(out) }
                        }
                    check(temp.renameTo(file) || file.exists())
                } finally {
                    temp.delete()
                }
            }
            file
        }
}
