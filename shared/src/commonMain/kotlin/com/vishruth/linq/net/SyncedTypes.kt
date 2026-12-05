package com.vishruth.linq.net

import com.vishruth.linq.model.ItemType

/** Item types by how they move: text in the JSON body, files as metadata plus streamed bytes. All types sync. */
object SyncedTypes {
    val TEXT_TYPES: Set<ItemType> = setOf(ItemType.TEXT, ItemType.LINK)
    val FILE_TYPES: Set<ItemType> = setOf(ItemType.IMAGE, ItemType.FILE)
    val ALL: Set<ItemType> = TEXT_TYPES + FILE_TYPES
}
