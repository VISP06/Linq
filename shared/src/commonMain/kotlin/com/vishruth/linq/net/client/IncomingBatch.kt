package com.vishruth.linq.net.client

import com.vishruth.linq.model.Item

/** TEXT/LINK items from the laptop that were new on the phone, from one pull page or one live event. */
data class IncomingBatch(val items: List<Item>)
