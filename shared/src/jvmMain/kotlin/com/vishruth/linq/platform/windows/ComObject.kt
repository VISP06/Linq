package com.vishruth.linq.platform.windows

import com.sun.jna.Function
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer

/** A failed COM call: [hresult] is the raw HRESULT. */
internal class ComException(what: String, val hresult: Int) :
    RuntimeException("$what failed: HRESULT 0x${hresult.toUInt().toString(16).uppercase()}")

/**
 * A COM interface pointer, called through its vtable with JNA core (no jna-platform). [call] takes the method's
 * slot in the vtable (IUnknown takes slots 0 to 2) and passes this pointer as the first argument. [close] releases it.
 */
internal class ComObject(val pointer: Pointer) : AutoCloseable {
    fun call(slot: Int, vararg args: Any?): Int {
        val vtable = pointer.getPointer(0)
        val function = Function.getFunction(vtable.getPointer(slot.toLong() * Native.POINTER_SIZE), Function.ALT_CONVENTION)
        return function.invokeInt(arrayOf<Any?>(pointer, *args))
    }

    /** [call], throwing [ComException] for a failure HRESULT (negative). */
    fun check(slot: Int, what: String, vararg args: Any?) {
        val hresult = call(slot, *args)
        if (hresult < 0) throw ComException(what, hresult)
    }

    override fun close() {
        call(SLOT_RELEASE)
    }

    private companion object {
        const val SLOT_RELEASE = 2
    }
}

/** The 16 bytes of a GUID written as text ("C0B4E2F3-BA21-4773-8DBA-335EC946EB8B"), in Windows' memory layout. */
internal fun guidBytes(text: String): ByteArray {
    val parts = text.split('-')
    require(parts.size == 5 && parts.map { it.length } == listOf(8, 4, 4, 4, 12)) { "not a GUID: $text" }
    val data1 = parts[0].toLong(16)
    val data2 = parts[1].toInt(16)
    val data3 = parts[2].toInt(16)
    val data4 = (parts[3] + parts[4]).chunked(2).map { it.toInt(16).toByte() }
    return byteArrayOf(
        data1.toByte(), (data1 shr 8).toByte(), (data1 shr 16).toByte(), (data1 shr 24).toByte(),
        data2.toByte(), (data2 shr 8).toByte(),
        data3.toByte(), (data3 shr 8).toByte(),
    ) + data4
}

/** A GUID in native memory, for passing as `REFCLSID`/`REFIID`. */
internal fun guidMemory(text: String): Memory = Memory(GUID_BYTES).apply { write(0, guidBytes(text), 0, GUID_BYTES.toInt()) }

private const val GUID_BYTES = 16L
