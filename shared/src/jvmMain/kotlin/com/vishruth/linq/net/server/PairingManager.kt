package com.vishruth.linq.net.server

import com.vishruth.linq.core.Clock
import com.vishruth.linq.core.Logger
import com.vishruth.linq.core.info
import com.vishruth.linq.data.PairedDeviceRepository
import com.vishruth.linq.net.PairingEvent
import com.vishruth.linq.net.PairingSession
import java.security.MessageDigest
import java.security.SecureRandom
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface PairResult {
    /** [token] is the raw token. It is returned exactly once and only its hash is stored. */
    data class Success(val token: String) : PairResult {
        override fun toString(): String = "Success"
    }

    data object WrongPin : PairResult

    /** There is no active PIN, or it has expired. */
    data object PinExpired : PairResult

    data class LockedOut(val retryAfterSeconds: Int) : PairResult
}

/**
 * Creates pairing PINs and turns a correct PIN into a token.
 *
 * A PIN has 6 digits, is valid for [PIN_VALIDITY_MILLIS], works once, and a new [startPairing] replaces it.
 * After [MAX_FAILED_ATTEMPTS] wrong PINs, every attempt is refused for [LOCKOUT_MILLIS] and the PIN is dropped.
 * PINs and tokens are never logged.
 */
class PairingManager(
    private val clock: Clock,
    private val devices: PairedDeviceRepository,
    private val logger: Logger,
    private val random: SecureRandom = SecureRandom(),
) {
    private val lock = Any()
    private val mutableSession = MutableStateFlow<PairingSession?>(null)
    private val mutableEvents = MutableSharedFlow<PairingEvent>(extraBufferCapacity = EVENT_BUFFER)
    private var failedAttempts = 0
    private var lockedUntilMillis = 0L

    val session: StateFlow<PairingSession?> = mutableSession.asStateFlow()
    val events: SharedFlow<PairingEvent> = mutableEvents.asSharedFlow()

    /** Creates a new PIN. Any earlier PIN stops working. A running lockout is not reset. */
    fun startPairing(): PairingSession = synchronized(lock) {
        val pin = random.nextInt(PIN_SPACE).toString().padStart(PIN_LENGTH, '0')
        PairingSession(pin, clock.nowMillis() + PIN_VALIDITY_MILLIS).also { mutableSession.value = it }
    }

    fun cancel() {
        synchronized(lock) { mutableSession.value = null }
    }

    /** Checks [pin] and, if it is correct, pairs the device and returns its new token. */
    suspend fun pair(pin: String, deviceId: String, deviceName: String): PairResult {
        val decision = synchronized(lock) { decide(pin) }
        if (decision !is Decision.Accepted) return decision.toResult()

        val token = TokenHasher.newToken(random)
        devices.pair(deviceId, deviceName, TokenHasher.sha256Hex(token), clock.nowMillis())
        logger.info(TAG, "Paired device id=$deviceId")
        mutableEvents.tryEmit(PairingEvent.Paired(deviceName))
        return PairResult.Success(token)
    }

    private sealed interface Decision {
        data object Accepted : Decision

        data object Wrong : Decision

        data object Expired : Decision

        data class Locked(val retryAfterSeconds: Int) : Decision
    }

    private fun Decision.toResult(): PairResult = when (this) {
        Decision.Accepted -> error("accepted decisions are handled by the caller")
        Decision.Wrong -> PairResult.WrongPin
        Decision.Expired -> PairResult.PinExpired
        is Decision.Locked -> PairResult.LockedOut(retryAfterSeconds)
    }

    private fun decide(pin: String): Decision {
        val now = clock.nowMillis()
        if (now < lockedUntilMillis) return Decision.Locked(secondsUntil(lockedUntilMillis, now))
        val active = mutableSession.value
        if (active == null || now >= active.expiresAtMillis) {
            mutableSession.value = null
            return Decision.Expired
        }
        if (!MessageDigest.isEqual(pin.encodeToByteArray(), active.pin.encodeToByteArray())) {
            failedAttempts++
            if (failedAttempts >= MAX_FAILED_ATTEMPTS) {
                failedAttempts = 0
                lockedUntilMillis = now + LOCKOUT_MILLIS
                mutableSession.value = null
                logger.info(TAG, "Pairing locked for ${LOCKOUT_MILLIS / MILLIS_PER_SECOND} s after repeated wrong PINs")
            }
            return Decision.Wrong
        }
        mutableSession.value = null
        failedAttempts = 0
        return Decision.Accepted
    }

    private fun secondsUntil(target: Long, now: Long): Int = ((target - now + MILLIS_PER_SECOND - 1) / MILLIS_PER_SECOND).toInt()

    companion object {
        const val PIN_LENGTH = 6
        const val PIN_VALIDITY_MILLIS = 2 * 60_000L
        const val MAX_FAILED_ATTEMPTS = 5
        const val LOCKOUT_MILLIS = 60_000L
        private const val PIN_SPACE = 1_000_000
        private const val MILLIS_PER_SECOND = 1000L
        private const val EVENT_BUFFER = 8
        private const val TAG = "Pairing"
    }
}
