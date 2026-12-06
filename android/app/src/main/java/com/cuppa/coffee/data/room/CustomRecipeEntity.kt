package com.cuppa.coffee.data.room

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One committed custom recipe. [recipeJson] is the canonical `CustomRecipe`
 * wire JSON; the three columns duplicate the same fields so the screen can
 * order and filter without decoding, and every read asserts they still agree.
 * See `docs/04-ANDROID-SPEC.md` "Room and local storage".
 */
@Entity(
    tableName = "custom_recipes",
    indices = [Index(value = ["updated_at"])],
)
data class CustomRecipeEntity(
    @PrimaryKey
    @ColumnInfo(name = "id")
    val id: String,
    @ColumnInfo(name = "created_at")
    val createdAt: String,
    @ColumnInfo(name = "updated_at")
    val updatedAt: String,
    @ColumnInfo(name = "recipe_json")
    val recipeJson: String,
)
