package com.yassine.test_call

import io.socket.client.IO
import io.socket.client.Socket
import org.json.JSONObject

object SocketManager {

    private const val SIGNAL_URL = "http://100.107.65.109:3000"   // ← space removed

    var socket: Socket? = null
        private set

    fun joinRoom(code: String, vm: CameraViewModel) {
        socket = socket ?: IO.socket(SIGNAL_URL).also { it.connect() }

        socket?.apply {
            on(Socket.EVENT_CONNECT) {
                println("📡 transport connected – now emitting camera-join")
                emit("camera-join", JSONObject().apply {
                    put("cameraCode", code)
                    put("plantId", "phone-camera")
                })
            }

            on("viewer-connected") {
                println("📡 viewer-connected received – calling onViewerJoin")
                vm.onViewerJoin()
            }
            on("answer") { args ->
                println("📡 answer received")
                vm.onAnswerReceived(args[0] as String)
            }
            on("ice") { args ->
                println("📡 ice received")
                vm.onIceReceived(JSONObject(args[0] as String))
            }
        }
    }

    fun leaveRoom(code: String) {
        socket?.emit("camera-leave", JSONObject().apply { put("cameraCode", code) })
        socket?.off("viewer-connected")
        socket?.off("answer")
        socket?.off("ice")
    }

    fun disconnect() {
        socket?.disconnect()
        socket = null
    }
}