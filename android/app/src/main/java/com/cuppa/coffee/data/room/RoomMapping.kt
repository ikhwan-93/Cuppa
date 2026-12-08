package com.cuppa.coffee.data.room

import com.cuppa.coffee.core.model.CuppaJson
import com.cuppa.coffee.core.model.CustomRecipe
import com.cuppa.coffee.core.model.IssueCode
import com.cuppa.coffee.core.model.RecipeWire
import com.cuppa.coffee.core.model.Result
import com.cuppa.coffee.core.model.fail
import com.cuppa.coffee.core.model.issue
import com.cuppa.coffee.core.model.ok

/**
 * Reads the canonical record back out of a row. `recipe_json` is the record;
 * the columns duplicate `id`, `created_at` and `updated_at`, so a row whose
 * JSON disagrees with its columns is refused rather than trusted. A refused
 * row is never deleted — the caller reports it and disables writes.
 */
fun CustomRecipeEntity.toCustomRecipe(): Result<CustomRecipe> {
    val wire = try {
        CuppaJson.decodeFromString(RecipeWire.serializer(), recipeJson)
    } catch (invalid: IllegalArgumentException) {
        return fail(listOf(issue("/recipes/$id", IssueCode.STORAGE_FAILED)))
    }
    if (wire.id != id || wire.createdAt != createdAt || wire.updatedAt != updatedAt) {
        return fail(listOf(issue("/recipes/$id", IssueCode.STORAGE_FAILED)))
    }
    return ok(CustomRecipe(wire))
}

/** Writes a validated record, duplicating its three metadata fields as columns. */
fun CustomRecipe.toEntity(): CustomRecipeEntity = CustomRecipeEntity(
    id = wire.id,
    createdAt = requireNotNull(wire.createdAt) { "a custom record always carries createdAt" },
    updatedAt = requireNotNull(wire.updatedAt) { "a custom record always carries updatedAt" },
    recipeJson = CuppaJson.encodeToString(RecipeWire.serializer(), wire),
)
