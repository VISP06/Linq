package com.vishruth.linq.model

enum class FeedFilter { ALL, PHONE, LAPTOP }

fun List<Item>.filteredBy(filter: FeedFilter): List<Item> = when (filter) {
    FeedFilter.ALL -> this
    FeedFilter.PHONE -> filter { it.source == DeviceSource.PHONE }
    FeedFilter.LAPTOP -> filter { it.source == DeviceSource.LAPTOP }
}
