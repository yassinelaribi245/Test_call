package com.yassine.test_call

import android.app.Application
import android.util.Log
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.firestore
import com.pedro.library.rtmp.RtmpCamera2
import com.pedro.library.view.OpenGlView
import com.pedro.rtmp.utils.ConnectCheckerRtmp
import com.pedro.rtplibrary.rtmp.RtmpCamera2
import com.pedro.rtplibrary.view.OpenGlView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

class CameraViewModel(application: Application) : AndroidViewModel(application), ConnectCheckerRtmp {

    /* ---------- UI ---------- */
    val allCodes       = mutableListOf<String>()
    var fetchStatus    = "Loading codes…"
    var selectedCode: String? = null
        private set

    /* ---------- RTMP/Camera ---------- */
    private var rtmpCamera: RtmpCamera2? = null
    private var openGlView: OpenGlView? = null
    private var isStreaming = false

    // TODO: Update with your actual RTMP server IP/Domain
    private val RTMP_URL_BASE = "rtmp://10.0.2.2:1935/live/"

    /* ---------- surface life-cycle ---------- */
    fun setSurface(s: OpenGlView) {
        openGlView = s
        // Initialize RtmpCamera2 with the OpenGlView
        rtmpCamera = RtmpCamera2(getApplication(), this, s)
        // Set up camera properties (e.g., use the front camera for a plant monitor)
        rtmpCamera?.setCameraFace(true) // true for front camera, false for back
        // Start camera preview immediately
        if (rtmpCamera?.is and rtmpCamera?.isStreaming == false) {
            rtmpCamera?.startPreview()
        }
    }

    fun clearSurface() {
        rtmpCamera?.stopPreview()
        rtmpCamera?.stopStream()
        openGlView = null
        isStreaming = false
    }

    /* ---------- Firebase: load codes once (Keep this logic) ---------- */
    suspend fun loadAllCameraCodes() {
        // ... (Existing Firebase logic to load codes)
        val codes = mutableListOf<String>()
        try {
            val auth = Firebase.auth
            if (auth.currentUser == null) auth.signInAnonymously().await()

            val store = Firebase.firestore
            val users = store.collection("users").get().await()
            for (user in users) {
                val plants = store.collection("users")
                    .document(user.id)
                    .collection("plants")
                    .get()
                    .await()
                for (plant in plants) {
                    plant.getString("cameraCode")?.trim()?.let { codes.add(it) }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
        withContext(Dispatchers.Main) {
            allCodes.clear()
            allCodes.addAll(codes.distinct())
            fetchStatus = when {
                codes.isEmpty() -> "No camera codes found – check Firestore / network"
                else            -> "Found ${codes.size} codes"
            }
            if (codes.isEmpty()) Toast.makeText(
                getApplication(),
                fetchStatus,
                Toast.LENGTH_LONG
            ).show()
        }
    }

    /* ---------- user picked a code ---------- */
    fun selectCode(code: String) {
        if (code == selectedCode) return
        shutdown()
        selectedCode = code
        // Start Socket.IO connection and register as camera
        SocketManager.connect()
        SocketManager.socket?.emit("camera-register", mapOf("cameraCode" to code, "plantId" to "plant_id_placeholder"))
        setupSocketListeners()
    }

    /* ---------- shutdown ---------- */
    fun shutdown() {
        rtmpCamera?.stopStream()
        rtmpCamera?.stopPreview()
        isStreaming = false
        SocketManager.disconnect()
    }

    /* ---------- RTMP Streaming Control ---------- */
    private fun startStream() {
        if (isStreaming) return
        val code = selectedCode ?: return
        if (rtmpCamera?.prepareVideo(640, 480, 30, 1200 * 1024, 0, 0) == true && rtmpCamera?.prepareAudio() == true) {
            val rtmpUrl = RTMP_URL_BASE + code
            rtmpCamera?.startStream(rtmpUrl)
            isStreaming = true
            Log.d("CAM", "Attempting to start stream to $rtmpUrl")
            SocketManager.socket?.emit("stream-status", mapOf("cameraCode" to code, "status" to "starting"))
        } else {
            Log.e("CAM", "Error preparing video/audio for streaming.")
        }
    }

    private fun stopStream() {
        if (!isStreaming) return
        rtmpCamera?.stopStream()
        isStreaming = false
        val code = selectedCode ?: return
        Log.d("CAM", "Stream stopped for $code")
        SocketManager.socket?.emit("stream-status", mapOf("cameraCode" to code, "status" to "stopped"))
    }

    /* ---------- Socket.IO Listeners for Camera Control ---------- */
    private fun setupSocketListeners() {
        SocketManager.socket?.on("start-stream") {
            Log.d("CAM", "Received start-stream command")
            startStream()
        }
        SocketManager.socket?.on("stop-stream") {
            Log.d("CAM", "Received stop-stream command")
            stopStream()
        }
    }

    /* ---------- ConnectCheckerRtmp Implementation ---------- */
    override fun onConnectionStartedRtmp(rtmpUrl: String) {
        Log.i("RTMP", "Connection started: $rtmpUrl")
        SocketManager.socket?.emit("stream-status", mapOf("cameraCode" to selectedCode, "status" to "streaming"))
    }

    override fun onConnectionSuccessRtmp() {
        Log.i("RTMP", "Connection success")
        SocketManager.socket?.emit("stream-status", mapOf("cameraCode" to selectedCode, "status" to "streaming"))
    }

    override fun onConnectionFailedRtmp(reason: String) {
        Log.e("RTMP", "Connection failed: $reason")
        isStreaming = false
        SocketManager.socket?.emit("stream-status", mapOf("cameraCode" to selectedCode, "status" to "failed"))
        // Optionally, retry connection
        // rtmpCamera?.reTry(5000, reason)
    }

    override fun onNewBitrateRtmp(bitrate: Long) {
        // Log.d("RTMP", "New bitrate: $bitrate")
    }

    override fun onDisconnectRtmp() {
        Log.i("RTMP", "Disconnected")
        isStreaming = false
        SocketManager.socket?.emit("stream-status", mapOf("cameraCode" to selectedCode, "status" to "stopped"))
    }

    override fun onAuthErrorRtmp() {
        Log.e("RTMP", "Auth error")
    }

    override fun onAuthSuccessRtmp() {
        Log.i("RTMP", "Auth success")
    }
}
