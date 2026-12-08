package com.cuppa.coffee.data.catalog

import android.content.Context
import com.cuppa.coffee.core.model.RecipeCatalog
import com.cuppa.coffee.core.model.Result
import com.cuppa.coffee.core.model.ok
import com.cuppa.coffee.core.validation.validateCatalogSeed
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Loads the bundled catalog off the main thread, validates it under the
 * release rules, and memoizes the outcome — including a refusal, so a broken
 * asset is not re-read on every call.
 */
class CatalogRepository(
    private val readAsset: suspend () -> ByteArray,
    private val dispatcher: CoroutineDispatcher,
) {

    private val mutex = Mutex()
    private var cached: Result<RecipeCatalog>? = null

    suspend fun catalog(): Result<RecipeCatalog> = withContext(dispatcher) {
        mutex.withLock {
            cached ?: validateCatalogSeed(String(readAsset(), Charsets.UTF_8)).also { cached = it }
        }
    }

    /** The catalog ids in catalog order; the favourites check depends on them. */
    suspend fun curatedIds(): Result<List<String>> = when (val result = catalog()) {
        is Result.Ok -> ok(result.value.recipes.map { it.id })
        is Result.Fail -> result
    }

    companion object {

        const val ASSET = "recipes.json"

        fun create(context: Context): CatalogRepository = CatalogRepository(
            readAsset = { context.assets.open(ASSET).use { it.readBytes() } },
            dispatcher = Dispatchers.IO,
        )
    }
}
