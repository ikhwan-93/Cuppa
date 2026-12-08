package com.cuppa.coffee.data.room

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface LibraryDao {

    @Query("SELECT * FROM custom_recipes ORDER BY updated_at DESC, id ASC")
    fun observeRecipes(): Flow<List<CustomRecipeEntity>>

    @Query("SELECT recipe_id FROM favorites ORDER BY recipe_id ASC")
    fun observeFavoriteIds(): Flow<List<String>>

    @Query("SELECT * FROM custom_recipes ORDER BY updated_at DESC, id ASC")
    suspend fun recipes(): List<CustomRecipeEntity>

    @Query("SELECT recipe_id FROM favorites ORDER BY recipe_id ASC")
    suspend fun favoriteIds(): List<String>

    @Query("SELECT revision FROM library_meta WHERE id = 1")
    suspend fun revision(): Long

    @Query("SELECT * FROM library_meta")
    suspend fun metaRows(): List<LibraryMetaEntity>

    /**
     * Doc 04 allows the repository to initialise the singleton transactionally
     * if it is missing, so a database created by any builder self-heals.
     */
    @Query("INSERT OR IGNORE INTO library_meta (id, revision) VALUES (1, 0)")
    suspend fun ensureMeta()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecipes(rows: List<CustomRecipeEntity>)

    @Query("DELETE FROM custom_recipes WHERE id = :id")
    suspend fun deleteRecipe(id: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFavorites(rows: List<FavoriteEntity>)

    @Query("DELETE FROM favorites WHERE recipe_id = :id")
    suspend fun deleteFavorite(id: String)

    @Query("UPDATE library_meta SET revision = :revision WHERE id = 1")
    suspend fun setRevision(revision: Long)

    @Query("DELETE FROM custom_recipes")
    suspend fun deleteAllRecipes()

    @Query("DELETE FROM favorites")
    suspend fun deleteAllFavorites()
}
