package com.example.livetv.backend

import org.json.JSONObject

/** Keeps the backend-issued pass in memory only. Persist only if your security design requires it. */
class BlackoutServiceSession(private val transport: BlackoutTransport) {
    @Volatile private var pass: String? = null

    val isAuthenticated: Boolean
        get() = !pass.isNullOrBlank()

    fun requireServicePass(): String = pass ?: error("Authenticate this service first")

    fun authenticate(serviceId: String, username: String, password: String) {
        pass = transport.requestServicePass(serviceId, username, password)
    }

    fun authorizedRequest(method: String, apiPath: String, body: String? = null): JSONObject {
        val current = pass ?: error("Authenticate this service first")
        return transport.proxyRequest(method, apiPath, current, body)
    }

    fun clear() {
        pass = null
    }
}
