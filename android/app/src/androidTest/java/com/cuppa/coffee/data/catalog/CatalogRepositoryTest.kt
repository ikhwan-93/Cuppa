package com.cuppa.coffee.data.catalog

import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cuppa.coffee.core.model.Issue
import com.cuppa.coffee.core.model.IssueCode
import com.cuppa.coffee.core.model.Result
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CatalogRepositoryTest {

    @Test
    fun theBundledCatalogLoadsWithEighteenRecipes() = runBlocking {
        val repository = CatalogRepository.create(ApplicationProvider.getApplicationContext())

        val result = repository.catalog()
        assertTrue("expected a valid catalog, got $result", result is Result.Ok)
        val catalog = (result as Result.Ok).value
        assertEquals(18, catalog.recipes.size)
        assertEquals(1, catalog.schemaVersion)
    }

    @Test
    fun curatedIdsComeBackInCatalogOrder() = runBlocking {
        val repository = CatalogRepository.create(ApplicationProvider.getApplicationContext())

        val catalog = (repository.catalog() as Result.Ok).value
        val ids = (repository.curatedIds() as Result.Ok).value
        assertEquals(catalog.recipes.map { it.id }, ids)
        assertEquals(18, ids.size)
    }

    @Test
    fun theAssetIsReadOnlyOnce() = runBlocking {
        var reads = 0
        val repository = CatalogRepository(
            readAsset = {
                reads += 1
                ApplicationProvider.getApplicationContext<android.content.Context>()
                    .assets.open("recipes.json").use { it.readBytes() }
            },
            dispatcher = Dispatchers.IO,
        )

        assertTrue(repository.catalog() is Result.Ok)
        assertTrue(repository.catalog() is Result.Ok)
        assertEquals("the catalog must be memoized", 1, reads)
    }

    @Test
    fun aCorruptAssetIsRefused() = runBlocking {
        val repository = CatalogRepository(
            readAsset = { """{"schemaVersion":1,"recipes":[],"extra":true}""".toByteArray(Charsets.UTF_8) },
            dispatcher = Dispatchers.IO,
        )

        val result = repository.catalog()
        assertTrue("expected a refusal, got $result", result is Result.Fail)
        val issues = (result as Result.Fail).issues
        assertTrue("expected the unknown key to be reported, got $issues", issues.contains(Issue("/extra", IssueCode.INVALID_FIELD)))
    }

    @Test
    fun theCatalogIsReadOffTheMainThread() = runBlocking {
        var threadName = ""
        val repository = CatalogRepository(
            readAsset = {
                threadName = Thread.currentThread().name
                ApplicationProvider.getApplicationContext<android.content.Context>()
                    .assets.open("recipes.json").use { it.readBytes() }
            },
            dispatcher = Dispatchers.Default,
        )

        assertTrue(repository.catalog() is Result.Ok)
        assertFalse(
            "the asset must not be read on ${Looper.getMainLooper().thread.name}, was $threadName",
            threadName == Looper.getMainLooper().thread.name,
        )
    }
}
