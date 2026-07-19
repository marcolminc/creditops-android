package com.marcolminc.creditopsv2

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

object NetworkConnectionMonitor {
    private val _connectionLostEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val connectionLostEvents = _connectionLostEvents.asSharedFlow()

    private val _connectionRestoredEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val connectionRestoredEvents = _connectionRestoredEvents.asSharedFlow()

    @Volatile
    private var hasReportedLostConnection: Boolean = false

    fun reportIfConnectionFailure(throwable: Throwable) {
        if (isConnectionFailure(throwable)) {
            hasReportedLostConnection = true
            _connectionLostEvents.tryEmit(Unit)
        }
    }

    fun reportConnectionRestored() {
        if (hasReportedLostConnection) {
            hasReportedLostConnection = false
            _connectionRestoredEvents.tryEmit(Unit)
        }
    }

    fun isConnectionFailure(throwable: Throwable): Boolean {
        var current: Throwable? = throwable
        while (current != null) {
            when (current) {
                is UnknownHostException,
                is ConnectException,
                is NoRouteToHostException,
                is SocketTimeoutException -> return true
                is IOException -> {
                    val message = current.message.orEmpty().lowercase()
                    if (
                        message.contains("failed to connect") ||
                        message.contains("unable to resolve host") ||
                        message.contains("connection refused") ||
                        message.contains("connection reset") ||
                        message.contains("timeout") ||
                        message.contains("timed out") ||
                        message.contains("network is unreachable")
                    ) {
                        return true
                    }
                }
            }
            current = current.cause
        }
        return false
    }
}
