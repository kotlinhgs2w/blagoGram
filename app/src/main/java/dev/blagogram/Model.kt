package dev.blagogram

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.*
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray

class Model(app: Application) : AndroidViewModel(app) {
    val net = Network(app)
    val uid
        get() = net.uid

    var authenticated by mutableStateOf(uid.isNotEmpty())
    var configured by mutableStateOf(validProject(net.url, net.key))
    var glass by mutableStateOf(net.prefs.getBoolean("glass", true))
    var theme by mutableStateOf(net.prefs.getInt("theme", 0))
    var wallpaper by mutableStateOf(net.prefs.getString("wallpaper", "").orEmpty())
    var motif by mutableStateOf(net.prefs.getString("motif", "Star").orEmpty())
    val frozen
        get() = me.b("frozen")

    var page by mutableStateOf("Чаты")
    var stack = listOf<Pair<String, Obj>>()
    var target by mutableStateOf(Obj())
    var home by mutableStateOf(Obj())
    var room by mutableStateOf(Obj())
    var other by mutableStateOf(Obj())
    var query by mutableStateOf("")
    var before by mutableStateOf("")
    var recovery by mutableStateOf("")
    var busy by mutableStateOf(false)
    var decorVersion by mutableIntStateOf(0)
    var error by mutableStateOf("")
    var offline by mutableStateOf(false)
    var out by mutableStateOf(emptyList<Obj>())
    var call by mutableStateOf<Obj?>(null)
    var enabled by mutableStateOf(true)
    private var updating = Mutex()
    private var searchJob: Job? = null
    private var lastTyped = 0L
    val me
        get() = home.optJSONObject("me") ?: Obj()

    val id
        get() = target.s("id")

    init {
        if (authenticated) loadQueue()
        viewModelScope.launch {
            var nextBeat = 0L
            while (isActive) {
                if (authenticated && enabled) {
                    if (System.currentTimeMillis() >= nextBeat) {
                        net.listen { refresh() }
                        if(!frozen)viewModelScope.launch{runCatching{net.showcase("pulse")}}
                        nextBeat = System.currentTimeMillis() + 22000
                    }
                    sync()
                }
                delay(if (page == "room") 3200 else 12000)
            }
        }
    }

    fun setStyle(i: Int) {
        theme = i
        net.prefs.edit().putInt("theme", i).apply()
    }

    private var pendingLink by mutableStateOf<MessageLocation?>(null)
    var highlight by mutableStateOf("")

    fun follow(url: String) {
        val gift=Regex("blagogram://gift/([a-f0-9-]{36})/([a-f0-9-]{36})").matchEntire(url)
        if(gift!=null && authenticated){go("Профиль",obj("id" to gift.groupValues[1],"gift" to gift.groupValues[2]));return}
        pendingLink = parseMessage(url) ?: return
        if (authenticated) refresh()
    }

    fun forwardTo(chat: String, message: Obj) = runAction {
        val outgoing = obj("chat" to chat,"forward" to message.s("id"))
        if (message.s("path").isNotEmpty()) {
            outgoing.put("path",net.copyAttachment(message)).put("file",message.s("filename"))
        }
        enqueue(outgoing)
    }

    fun go(dest: String, item: Obj = Obj(), root: Boolean = false) {
        if (frozen && dest !in listOf("room", "Чаты", "Избранное")) return
        stack = if (root) emptyList() else stack + Pair(page, target)
        open(dest, item)
    }

    private fun open(dest: String, item: Obj) {
        searchJob?.cancel()
        page = dest
        target = item
        query = if (dest in peoplePages || dest == "Отправить подарок") item.s("peopleQuery") else ""
        before = ""
        highlight = ""
        room = Obj()
        other = Obj()
        refresh()
    }

    fun back() {
        if (stack.isEmpty()) {
            go("Чаты", root = true)
            return
        }
        val (dest, item) = stack.last()
        stack = stack.dropLast(1)
        open(dest, item)
    }

    fun search(s: String) {
        if (page in peoplePages || page == "Отправить подарок") {
            target.put("peopleQuery", s)
            other = Obj()
        }
        query = s
        before = ""
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(350)
            sync(false)
        }
    }

    fun feedback(t: Throwable) {
        if (t is CancellationException) throw t
        if (t is ApiError && t.reason == "session") {
            localLogout()
            error = "Сессия истекла. Войдите снова."
            return
        }
        error =
            when ((t as? ApiError)?.reason) {
                "sticker" -> "Подарок больше не принадлежит вам. Откройте карту заново."
                "badge" -> "Недопустимый или зарезервированный текст бейджа."
                "design" -> "Сервер не знает эту модель. Владельцу нужно обновить каталог подарков в Supabase."
                "frozen" -> "Ваш аккаунт был заморожен. Доступен только режим чтения."
                "taken" -> "Имя или номер уже заняты. Проверьте список, ничего не выдано."
                "amount" -> "Допустимая сумма от 1 до 1 000 000 000 Blago."
                "rate" -> "Слишком часто. Подождите минуту."
                "avatar_upload" -> "Сервер отклонил загрузку фото. Проверьте функцию media и хранилище Supabase."
                "avatar" -> "Сервер не подтвердил новое фото профиля. Обновите профиль и проверьте аватар."
                "file" -> "Файл недоступен. Проверьте формат и размер до 15 МБ."
                "auth" -> "Проверьте имя пользователя, пароль или код восстановления."
                "username_taken" -> "Имя занято. Если вы уже создавали этот аккаунт, откройте «Вход» и введите прежний пароль."
                "password_policy" -> "Нужны 12–128 символов, буква, цифра и минимум 6 разных символов."
                "signing_unavailable" -> "Сервер не может подписать вход. Администратору нужно проверить функцию identity."
                "backend_unavailable" -> "Сервис входа временно недоступен. Повторите вход позже."
                "registration_failed" -> "Сервер не подтвердил регистрацию. Нажмите «Проверить имя». Если вы уже регистрировались, попробуйте «Вход»."
                "identity_failed" -> "Сервис входа не подтвердил запрос. Проверьте подключение к серверу Blagogram."
                "peer_frozen" -> freezeText
                "coupon_exists" -> "Такой промокод уже есть. Выберите другой."
                "coupon_used" -> "Этот промокод уже использован."
                "coupon_invalid" -> "Промокод не найден. Проверьте написание."
                "asset_changed" -> "Данные изменились. Обновите список и проверьте действие ещё раз."
                "asset_done" -> "Возврат уже выполнен или недоступен. Обновите архив."
                "upgrade_disabled" -> "Владелец отключил улучшение этой категории."
                "upgrade_price" -> "Обновите приложение. Улучшение стоит 1 000 Blago."
                "config_save" -> "Настройки не сохранены. Обновите панель и повторите."
                "balance" -> "Недостаточно Blago."
                "stale",
                "listed",
                "owner" -> "Условия продажи изменились. Обновите витрину."
                "unavailable",
                "denied" -> "Пользователь недоступен или действие запрещено."
                "premium",
                "limit" -> "Проверьте статус Premium и лимит коллекции."
                else ->
                    if (t is java.io.IOException) "Нет связи. Проверьте подключение."
                    else "Операция не выполнена. Проверьте данные и настройки сервера."
            }
    }

    fun runAction(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try {
                block()
            } catch (t: Exception) {
                feedback(t)
            } finally {
                busy = false
            }
        }
    }

    fun login(data: Obj) = runAction {
        recovery = withContext(Dispatchers.IO) { net.login(data) }.s("code")
        loadQueue()
        authenticated = true
        go("Чаты", root = true)
        net.listen { refresh() }
                        if(!frozen)viewModelScope.launch{runCatching{net.showcase("pulse")}}
    }

    fun localLogout() {
        authenticated = false
        pendingLink = null
        call = null
        home = Obj()
        room = Obj()
        other = Obj()
        out = emptyList()
        net.clear()
        recovery = ""
        stack = emptyList()
        page = "Чаты"
        target = Obj()
        File(net.app.cacheDir, "open").deleteRecursively()
    }

    fun logout() = runAction {
        try {
            net.rpc("revoke", obj("id" to net.session.s("sid")))
        } finally {
            localLogout()
        }
    }

    fun refresh() {
        viewModelScope.launch { sync() }
    }

    private fun loadQueue() {
        out = obj("list" to JSONArray(net.vault.read("queue/$uid").ifBlank { "[]" })).rows("list")
    }

    private fun saveQueue(list: List<Obj>) {
        net.vault.write("queue/$uid", JSONArray(list).toString())
        out = list
    }

    fun enqueue(item: Obj) {
        if (frozen) return
        if (out.size >= 100) {
            error = "Очередь заполнена"
            return
        }
        saveQueue(out + item.put("nonce", nonce()))
        refresh()
    }

    fun discard(item: Obj) {
        saveQueue(out - item)
    }

    fun typing() {
        if (frozen) return
        val now = System.currentTimeMillis()
        if (now - lastTyped < 3000) return
        lastTyped = now
        val chat = id
        viewModelScope.launch { runCatching { net.rpc("typing", obj("chat" to chat)) } }
    }

    private suspend fun sync(full: Boolean = true) = updating.withLock {
        if (!authenticated) return@withLock
        val user = uid
        val (dest, key, q) = Triple(page, id, query)
        val cursor = before
        try {
            if (full) {
                val data = net.rpc("home")
                if (user != uid) return@withLock
                home = data
                pendingLink?.let { link ->
                    pendingLink = null
                    val entry = home.rows("chats").find { it.s("id") == link.chat }
                    if (entry == null) error = "Чат недоступен для этого аккаунта."
                    else {
                        go("room",entry,root = true)
                        before = link.before
                        highlight = link.id
                        return@withLock
                    }
                }
                if (frozen) {
                    call = null
                    if(page!="Избранное") other = Obj()
                    if (out.isNotEmpty()) saveQueue(emptyList())
                    stack = emptyList()
                    if (page != "room" && page != "Избранное") {
                        page = "Чаты"
                        target = Obj()
                        room = Obj()
                    }
                    if (dest != "room" && dest != "Избранное") return@withLock
                } else {
                    for (item in out) {
                        if (user != uid) return@withLock
                        try {
                            net.rpc("send", item)
                            if (user == uid) discard(item)
                        } catch (e: ApiError) {
                            if(e.reason=="peer_frozen"){discard(item);error=freezeText}
                            if (e.reason == "session" || e.reason == "frozen") throw e
                        }
                    }
                }
            }
            if (frozen && dest != "room" && dest != "Избранное") return@withLock
            val param = obj("id" to key.ifEmpty { null }, "q" to q)
            val res =
                when (dest) {
                    "room" ->
                        net.rpc(
                            "room",
                            obj("chat" to key, "q" to q, "before" to before.ifEmpty { null }),
                        )
                    "Управление" -> net.rpc("ownerLog")
                    "Контакты" -> net.rpc("people", param)
                    "Поиск людей" -> if (q.isBlank()) Obj() else net.rpc("people", param)
                    "Новое сообщение", "Новая группа", "Новый канал" -> net.rpc("people")
                    "Я", "Профиль" -> {
                        val profileId = if (dest == "Я") user else key
                        val profile = if (profileId == user) Obj() else net.rpc("person", param)
                        val owned = net.rpc("market", obj("id" to profileId, "q" to ""))
                        try {
                            profile.put("card",net.card(profileId))
                        } catch (e: ApiError) {
                            if (e.reason == "session") throw e
                        } catch (_: java.io.IOException) { /* Optional on older servers. */ }
                        profile.put("collection", owned.optJSONArray("rows") ?: JSONArray())
                    }
                    "Отправить подарок" -> net.rpc("people", param)
                    "Купить подарок" -> net.rpc("market", obj("id" to user))
                    "Маркет",
                    "Коллекция" -> net.rpc("market", param)
                    "Blago" -> net.rpc("ledger")
                    "Сессии" -> net.rpc("sessions")
                    "Избранное" -> net.plus("saved", if(cursor.isEmpty()) Obj() else Obj(cursor))
                    "История" -> net.rpc("history", param)
                    else -> Obj()
                }
            if (user == uid && dest == page && key == id && query == q && (dest!="Избранное" || before==cursor)) {
                if (dest == "room") {
                    room = res
                    if (highlight != "" && before != "" && res.rows("messages").none { it.s("id") == highlight }) {
                        error = "Сообщение удалено или недоступно."
                        highlight = ""
                    }
                } else other = res
            }
            offline = false
        } catch (e: Exception) {
            if (user != uid) return@withLock
            if (e is java.io.IOException) offline = true else feedback(e)
        }
    }

    fun doOp(op: String, p: Obj = Obj(), done: (Obj) -> Unit = {}) = runAction {
        if (frozen) throw ApiError("frozen")
        if (!p.has("nonce")) p.put("nonce", nonce())
        val result = net.rpc(op, p)
        done(result)
        sync()
    }

    fun create(op: String, p: Obj) = runAction {
        val chat = net.rpc(op, p).s("id")
        home = net.rpc("home")
        go("room", home.rows("chats").first { it.s("id") == chat })
    }

    fun upload(chat: String, uri: Uri?, voice: File? = null) = runAction {
        val item = net.upload(uri, voice)
        voice?.delete()
        enqueue(item.put("chat", chat))
    }

    fun openFile(m: Obj) = runAction {
        val uri =
            FileProvider.getUriForFile(net.app, net.app.packageName + ".files", net.download(m.s("path")))
        val intent =
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, m.s("mime"))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        net.app.startActivity(
            Intent.createChooser(intent, m.s("filename")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    override fun onCleared() {
        net.close()
    }
}
