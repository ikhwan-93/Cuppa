package com.cuppa.coffee.data.room

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * A favourite id. There is deliberately no foreign key: an id may name a
 * bundled catalog record, and a catalog change must never drop the row.
 */
@Entity(tableName = "favorites")
data class FavoriteEntity(
    @PrimaryKey
    @ColumnInfo(name = "recipe_id")
    val recipeId: String,
)
