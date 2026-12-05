package com.vishruth.linq.net.server

import com.vishruth.linq.model.Item
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** Items a phone created that the server stored for the first time (idempotent repeats are not emitted). */
class PhoneItemEvents {
    private val mutable = MutableSharedFlow<List<Item>>(extraBufferCapacity = BUFFER)

    val incomingFromPhone: SharedFlow<List<Item>> = mutable.asSharedFlow()

    fun emit(items: List<Item>) {
        if (items.isNotEmpty()) mutable.tryEmit(items)
    }

    private companion object {
        const val BUFFER = 64
    }
}
