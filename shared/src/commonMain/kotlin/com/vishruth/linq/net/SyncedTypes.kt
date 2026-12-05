package com.vishruth.linq.net

import com.vishruth.linq.model.ItemType

/**
 * Which item types are synced. FILE is switched on in M9; everything that moves file bytes is already generic,
 * so this set is the feature flag.
 */
object SyncedTypes {
    val TEXT_TYPES: Set<ItemType> = setOf(ItemType.TEXT, ItemType.LINK)
    val FILE_TYPES: Set<ItemType> = setOf(ItemType.IMAGE)
    val ALL: Set<ItemType> = TEXT_TYPES + FILE_TYPES
}
