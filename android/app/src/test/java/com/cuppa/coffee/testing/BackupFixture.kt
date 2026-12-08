package com.cuppa.coffee.testing

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/**
 * Test-only shapes for `shared/fixtures/backup.json`. The vectors carry `note`
 * and `conventions` keys no DTO models, so they are decoded with
 * [Fixtures.FixtureJson].
 */
@Serializable
data class BackupVector(val name: String, val input: JsonElement)

@Serializable
data class InvalidBackupVector(
    val name: String,
    val input: JsonElement,
    val code: String,
    val path: String,
)

@Serializable
data class BackupBounds(
    val maxCustomRecipes: Int,
    val maxFavoriteIds: Int,
    val maxBackupBytes: Int,
)

@Serializable
data class LibraryState(
    val revision: Long,
    val recipes: List<String>,
    val favoriteIds: List<String>,
)

@Serializable
data class IncomingState(
    val recipes: List<String>,
    val favoriteIds: List<String>,
)

@Serializable
data class MergeExpect(
    val added: List<String>,
    val replaced: List<String>,
    val kept: List<String>,
    val favoritesAdded: List<String>,
    val favoritesSkipped: List<String>,
    val mergedRecipeNames: List<String>,
    val mergedFavoriteIds: List<String>,
    val mergedRevision: Long,
)

@Serializable
data class MergeCase(
    val name: String,
    val applyTwice: Boolean = false,
    val current: LibraryState,
    val incoming: IncomingState,
    val expect: MergeExpect,
)

@Serializable
data class ExportExpect(
    val fileName: String,
    val recipeIds: List<String>,
    val favoriteIds: List<String>,
)

@Serializable
data class ExportCase(
    val name: String,
    val library: LibraryState,
    val exportedAt: String,
    val expect: ExportExpect,
)

@Serializable
data class BackupFixture(
    val curatedIds: List<String>,
    val bounds: BackupBounds,
    val customRecipes: Map<String, JsonElement>,
    val valid: List<BackupVector>,
    val invalid: List<InvalidBackupVector>,
    val merge: List<MergeCase>,
    val export: List<ExportCase>,
)
