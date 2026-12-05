package com.vishruth.linq.app

import com.vishruth.linq.model.DeviceSource

/** Which side of the bridge this app is. The phone is the client, the laptop runs the server. */
enum class AppRole(val source: DeviceSource) {
    PHONE(DeviceSource.PHONE),
    LAPTOP(DeviceSource.LAPTOP),
}
