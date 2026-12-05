package com.vishruth.linq.net.server

import com.vishruth.linq.net.ErrorCodes
import com.vishruth.linq.net.ErrorResponse
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCallPipeline
import io.ktor.server.application.call
import io.ktor.server.application.createApplicationPlugin
import io.ktor.server.plugins.origin
import io.ktor.server.response.respond

class NetworkGuardConfig {
    /** Decides from the connection's source address whether a request may be served. */
    var isAllowed: (String) -> Boolean = ::isPrivateAddress
}

/** Answers 403 `forbidden_network` to every request whose source address is not allowed, before routing. */
val NetworkGuard = createApplicationPlugin("LinqNetworkGuard", ::NetworkGuardConfig) {
    val isAllowed = pluginConfig.isAllowed
    application.intercept(ApplicationCallPipeline.Plugins) {
        if (!isAllowed(call.request.origin.remoteAddress)) {
            call.respond(HttpStatusCode.Forbidden, ErrorResponse(ErrorCodes.FORBIDDEN_NETWORK))
            finish()
        }
    }
}
