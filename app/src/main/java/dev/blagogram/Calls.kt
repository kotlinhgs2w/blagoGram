package dev.blagogram

import android.Manifest
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import java.time.Instant
import kotlinx.coroutines.*
import org.webrtc.*

@Composable
fun Calls(vm: Model) {
    Scroll {
        Action("Выбрать собеседника") { vm.go("Контакты") }
        if (vm.home.rows("calls").isEmpty()) Note("Вызовов пока нет")
        vm.home.rows("calls").forEach { c ->
            val outgoing = c.s("caller") == vm.uid
            Tile(
                (if (outgoing) "↗ " else "↙ ") + c.s("name"),
                stamp(c.s("created_at")) + if (c.b("video")) " · Видео" else " · Аудио",
                person = c,
            ) {
                vm.go("Профиль", obj("id" to c.s(if (outgoing) "callee" else "caller")))
            }
        }
    }
}

@Composable
private fun permission(vm: Model, ready: () -> Unit): (Boolean) -> Unit {
    val ask =
        rememberLauncherForActivityResult(RequestMultiplePermissions()) { res ->
            if (res.values.all { it }) ready() else vm.error = "Для звонка нужны разрешения"
        }
    return { video ->
        ask.launch(
            if (video) arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
            else arrayOf(Manifest.permission.RECORD_AUDIO)
        )
    }
}

@Composable
fun DialButtons(vm: Model, p: Obj) {
    var video by remember { mutableStateOf(false) }
    val request =
        permission(vm) {
            vm.doOp("dial", obj("id" to p.s("id"), "video" to video)) { vm.call = it }
        }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton({
            video = false
            request(false)
        }) {
            Text("Аудиозвонок")
        }
        OutlinedButton({
            video = true
            request(true)
        }) {
            Text("Видеозвонок")
        }
    }
}

@Composable
fun CallLayer(vm: Model) {
    val active = vm.call
    val incoming =
        vm.home.rows("calls").firstOrNull {
            it.s("callee") == vm.uid &&
                it.s("state") == "ringing" &&
                Instant.parse(it.s("created_at")).plusSeconds(90).isAfter(Instant.now())
        }
    if (active == null && incoming != null) {
        val p = obj("id" to incoming.s("id"))
        val accept = permission(vm) { vm.doOp("accept", p) { vm.call = incoming } }
        DialogBox("Входящий вызов", { vm.doOp("hang", p) }) {
            Text(incoming.s("name") + if (incoming.b("video")) " · Видео" else " · Аудио")
            Action("Принять") { accept(incoming.b("video")) }
            Action("Отклонить") { vm.doOp("hang", p) }
        }
    }
    if (active != null) key(active.s("id")) { LiveCall(vm, active) }
}

@Composable
private fun LiveCall(vm: Model, c: Obj) {
    val scope = rememberCoroutineScope()
    val video = c.b("video")
    var status by remember { mutableStateOf("Соединение…") }
    var peer by remember { mutableStateOf<Rtc?>(null) }
    var muted by remember { mutableStateOf(false) }
    val id = c.s("id")
    fun finish() {
        vm.call = null
        vm.doOp("hang", obj("id" to id))
    }
    DisposableEffect(Unit) {
        onDispose { peer?.close() }
    }
    LaunchedEffect(Unit) {
        try {
            val rtc =
                Rtc(
                    vm.net.app,
                    video,
                    { data ->
                        scope.launch {
                            runCatching { vm.net.rpc("signal", obj("id" to id, "data" to data)) }
                                .onFailure { status = "Ошибка связи" }
                        }
                    },
                    { s -> scope.launch { status = s } },
                )
            peer = rtc
            if (c.s("caller") == vm.uid) rtc.offer()
            var cursor = 0L
            while (isActive) {
                val batch = vm.net.rpc("signals", obj("id" to id, "after" to cursor))
                if (batch.s("state") == "ended") {
                    vm.call = null
                    vm.refresh()
                    break
                }
                if (
                    batch.s("state") == "ringing" &&
                        Instant.parse(c.s("created_at")).plusSeconds(90) < Instant.now()
                ) {
                    finish()
                    break
                }
                batch.rows().forEach {
                    rtc.receive(it.getJSONObject("payload"))
                    cursor = it.getLong("id")
                }
                delay(1200)
            }
        } catch (e: Exception) {
            if (e !is CancellationException) {
                vm.feedback(e)
                finish()
            }
        }
    }
    DialogBox(if (video) "Видеозвонок" else "Аудиозвонок", { finish() }) {
        Text(status)
        peer?.let { rtc ->
            if (video) {
                AndroidView({ rtc.remote }, Modifier.fillMaxWidth().height(242.dp))
                AndroidView({ rtc.local }, Modifier.size(106.dp))
                TextButton({ rtc.camera?.switchCamera(null) }) { Text("Сменить камеру") }
            }
            Action(if (muted) "Включить микрофон" else "Отключить микрофон") {
                muted = !muted
                rtc.audio.setEnabled(!muted)
            }
        }
        Action("Завершить") { finish() }
    }
}

private class Rtc(
    context: Context,
    video: Boolean,
    val send: (Obj) -> Unit,
    val state: (String) -> Unit,
) : PeerConnection.Observer {
    private val egl = EglBase.create()
    val local = SurfaceViewRenderer(context)
    val remote = SurfaceViewRenderer(context)
    private val factory: PeerConnectionFactory
    private val pc: PeerConnection
    private val audioSource: AudioSource
    val audio: AudioTrack
    var camera: CameraVideoCapturer? = null
    private var helper: SurfaceTextureHelper? = null
    private var source: VideoSource? = null
    private var track: VideoTrack? = null
    private val pending = mutableListOf<IceCandidate>()
    private var ready = false
    @Volatile private var closed = false

    init {
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(context)
                .createInitializationOptions()
        )
        factory =
            PeerConnectionFactory.builder()
                .setVideoEncoderFactory(DefaultVideoEncoderFactory(egl.eglBaseContext, true, true))
                .setVideoDecoderFactory(DefaultVideoDecoderFactory(egl.eglBaseContext))
                .createPeerConnectionFactory()
        val config =
            PeerConnection.RTCConfiguration(
                listOf(
                    PeerConnection.IceServer.builder("stun:stun.l.google.com:19302")
                        .createIceServer()
                )
            )
        config.sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
        pc = requireNotNull(factory.createPeerConnection(config, this))
        audioSource = factory.createAudioSource(MediaConstraints())
        audio = factory.createAudioTrack("mic", audioSource)
        pc.addTrack(audio, listOf("media"))
        if (video) {
            remote.init(egl.eglBaseContext, null)
            local.init(egl.eglBaseContext, null)
            local.setMirror(true)
            val cameras = Camera2Enumerator(context)
            val name =
                cameras.deviceNames.firstOrNull { cameras.isFrontFacing(it) }
                    ?: cameras.deviceNames.first()
            camera = requireNotNull(cameras.createCapturer(name, null))
            source = factory.createVideoSource(false)
            helper = SurfaceTextureHelper.create("BGCamera", egl.eglBaseContext)
            camera!!.initialize(helper, context, source!!.capturerObserver)
            camera!!.startCapture(640, 480, 24)
            track = factory.createVideoTrack("cam", source!!)
            track!!.addSink(local)
            pc.addTrack(track, listOf("media"))
        }
    }

    private fun sdp(done: () -> Unit = {}): SdpObserver =
        object : SdpObserver {
            override fun onCreateSuccess(d: SessionDescription) {
                if (!closed)
                    pc.setLocalDescription(
                        sdp { send(obj("type" to d.type.canonicalForm(), "sdp" to d.description)) },
                        d,
                    )
            }

            override fun onSetSuccess() {
                if (!closed) done()
            }

            override fun onCreateFailure(e: String) {
                state("Ошибка согласования")
            }

            override fun onSetFailure(e: String) {
                state("Ошибка описания соединения")
            }
        }

    fun offer() {
        pc.createOffer(sdp(), MediaConstraints())
    }

    @Synchronized
    fun receive(data: Obj) {
        if (data.s("type") == "ice") {
            val ice = IceCandidate(data.s("mid"), data.optInt("index"), data.s("candidate"))
            if (ready) pc.addIceCandidate(ice) else pending.add(ice)
        } else if (data.s("type") in listOf("offer", "answer")) {
            val offer = data.s("type") == "offer"
            pc.setRemoteDescription(
                sdp {
                    synchronized(this) {
                        ready = true
                        pending.forEach { pc.addIceCandidate(it) }
                        pending.clear()
                    }
                    if (offer) pc.createAnswer(sdp(), MediaConstraints())
                },
                SessionDescription(
                    if (offer) SessionDescription.Type.OFFER else SessionDescription.Type.ANSWER,
                    data.s("sdp"),
                ),
            )
        }
    }

    fun close() {
        closed = true
        runCatching { camera?.stopCapture() }
        camera?.dispose()
        pc.dispose()
        audio.dispose()
        audioSource.dispose()
        track?.dispose()
        source?.dispose()
        helper?.dispose()
        local.release()
        remote.release()
        factory.dispose()
        egl.release()
    }

    override fun onIceCandidate(i: IceCandidate) {
        send(
            obj(
                "type" to "ice",
                "mid" to i.sdpMid,
                "index" to i.sdpMLineIndex,
                "candidate" to i.sdp,
            )
        )
    }

    override fun onTrack(t: RtpTransceiver) {
        (t.receiver.track() as? VideoTrack)?.addSink(remote)
    }

    override fun onConnectionChange(s: PeerConnection.PeerConnectionState) {
        state(
            when (s) {
                PeerConnection.PeerConnectionState.CONNECTED -> "На связи"
                PeerConnection.PeerConnectionState.FAILED -> "Нет прямого соединения"
                else -> "Соединение…"
            }
        )
    }

    override fun onSignalingChange(s: PeerConnection.SignalingState) {}

    override fun onIceConnectionChange(s: PeerConnection.IceConnectionState) {}

    override fun onIceConnectionReceivingChange(b: Boolean) {}

    override fun onIceGatheringChange(s: PeerConnection.IceGatheringState) {}

    override fun onIceCandidatesRemoved(a: Array<out IceCandidate>) {}

    override fun onAddStream(s: MediaStream) {}

    override fun onRemoveStream(s: MediaStream) {}

    override fun onDataChannel(c: DataChannel) {}

    override fun onRenegotiationNeeded() {}
}
