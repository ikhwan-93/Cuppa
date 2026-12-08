package com.cuppa.coffee.core.sync

import com.cuppa.coffee.core.backup.LibraryRecord
import com.cuppa.coffee.core.model.CustomRecipe
import com.cuppa.coffee.core.model.RecipeWire
import com.cuppa.coffee.core.model.Result
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The arrival merge is pure, so every rule in the spec is pinned here: the
 * later `updatedAt` wins, a tie keeps the device copy, a recipe on one side is
 * added, an account-side deletion is honoured only for a record the device has
 * seen, and favourites are the union of both sides.
 */
class MergeTest {

    private fun recipe(id: String, updatedAt: String, title: String = id): CustomRecipe = CustomRecipe(
        RecipeWire(
            id = id,
            title = title,
            summary = "A short note.",
            category = com.cuppa.coffee.core.model.Category.ESPRESSO,
            temperature = com.cuppa.coffee.core.model.Temperature.HOT,
            doseGrams = 18.0,
            method = com.cuppa.coffee.core.model.MethodWire(
                waterTempCelsius = 93,
                yieldGrams = 36.0,
                shotTargetSeconds = 28,
            ),
            preparation = listOf("Prepare."),
            assembly = listOf("Serve."),
            createdAt = "2026-01-01T00:00:00.000Z",
            updatedAt = updatedAt,
        ),
    )

    private fun id(index: Int): String = "custom-" + index.toString(16).padStart(8, '0') +
        "-0000-4000-8000-" + index.toString(16).padStart(12, '0')

    private fun local(recipes: List<CustomRecipe>, favorites: List<String> = emptyList()) =
        LibraryRecord(7, recipes, favorites)

    private fun remote(recipes: List<CustomRecipe>, favorites: List<String> = emptyList()) =
        LibraryRecord(3, recipes, favorites)

    private fun merged(result: Result<ArrivalMerge>): ArrivalMerge {
        assertTrue("the merge must succeed, got $result", result is Result.Ok)
        return (result as Result.Ok).value
    }

    @Test
    fun aRecipePresentOnlyOnTheAccountArrivesOnce() {
        val incoming = recipe(id(1), "2026-02-01T00:00:00.000Z")

        val plan = merged(mergeForArrival(local(emptyList()), remote(listOf(incoming)), emptySet()))

        assertEquals(listOf(incoming.wire.id), plan.preview.added.map { it.wire.id })
        assertEquals(emptyList<String>(), plan.preview.replaced.map { it.wire.id })
        assertEquals(listOf(incoming), plan.preview.merged.recipes)
        assertEquals("the device revision is preserved", 7L, plan.preview.merged.revision)
        assertEquals(1, plan.summary.recipesAdded)
        assertEquals(0, plan.summary.deletionsHonoured)
    }

    @Test
    fun aLocalOnlyRecipeIsKeptWhenTheDeviceHasNeverSyncedIt() {
        val mine = recipe(id(2), "2026-02-01T00:00:00.000Z")

        val plan = merged(mergeForArrival(local(listOf(mine)), remote(emptyList()), emptySet()))

        assertEquals(listOf(mine), plan.preview.merged.recipes)
        assertEquals(emptyList<String>(), plan.preview.added.map { it.wire.id })
        assertEquals(0, plan.summary.deletionsHonoured)
    }

    @Test
    fun theLaterUpdatedAtWins() {
        val olderLocal = recipe(id(3), "2026-02-01T00:00:00.000Z", title = "Device")
        val newerRemote = recipe(id(3), "2026-03-01T00:00:00.000Z", title = "Account")

        val plan = merged(mergeForArrival(local(listOf(olderLocal)), remote(listOf(newerRemote)), emptySet()))

        assertEquals("Account", plan.preview.merged.recipes.single().wire.title)
        assertEquals(listOf(newerRemote.wire.id), plan.preview.replaced.map { it.wire.id })
        assertEquals(1, plan.summary.recipesChanged)
    }

    @Test
    fun aNewerDeviceCopyIsKept() {
        val newerLocal = recipe(id(4), "2026-03-01T00:00:00.000Z", title = "Device")
        val olderRemote = recipe(id(4), "2026-02-01T00:00:00.000Z", title = "Account")

        val plan = merged(mergeForArrival(local(listOf(newerLocal)), remote(listOf(olderRemote)), emptySet()))

        assertEquals("Device", plan.preview.merged.recipes.single().wire.title)
        assertEquals(listOf(olderRemote.wire.id), plan.preview.kept)
        assertEquals(0, plan.summary.recipesChanged)
    }

    @Test
    fun anExactTieKeepsTheDeviceCopy() {
        val stamp = "2026-02-01T00:00:00.000Z"
        val mine = recipe(id(5), stamp, title = "Device")
        val theirs = recipe(id(5), stamp, title = "Account")

        val plan = merged(mergeForArrival(local(listOf(mine)), remote(listOf(theirs)), setOf(mine.wire.id)))

        assertEquals(mine.wire, plan.preview.merged.recipes.single().wire)
        assertEquals(listOf(mine.wire.id), plan.preview.kept)
        assertEquals(0, plan.summary.recipesChanged)
        assertEquals(0, plan.summary.deletionsHonoured)
    }

    @Test
    fun favouritesAreTheUnionOfBothSides() {
        val a = recipe(id(9), "2026-02-01T00:00:00.000Z")
        val b = recipe(id(10), "2026-02-01T00:00:00.000Z")
        val curated = "hoffmann-ultimate-v60"

        val plan = merged(
            mergeForArrival(
                local(listOf(a), favorites = listOf(a.wire.id, curated)),
                remote(listOf(b), favorites = listOf(b.wire.id, curated)),
                emptySet(),
                curatedIds = listOf(curated),
            ),
        )

        assertEquals(setOf(a.wire.id, b.wire.id, curated), plan.preview.merged.favoriteIds.toSet())
        assertEquals(listOf(b.wire.id), plan.preview.favoritesAdded)
        assertEquals(emptyList<String>(), plan.preview.favoritesSkipped)
        assertEquals(1, plan.summary.favoritesAdded)
    }

    @Test
    fun aFavouriteNothingCanResolveIsSkippedNotWritten() {
        val plan = merged(
            mergeForArrival(local(emptyList()), remote(emptyList(), favorites = listOf("ghost-id")), emptySet()),
        )

        assertEquals(emptyList<String>(), plan.preview.merged.favoriteIds)
        assertEquals(listOf("ghost-id"), plan.preview.favoritesSkipped)
    }

    @Test
    fun anAccountDeletionIsHonouredForASeenRecord() {
        val seen = recipe(id(6), "2026-02-01T00:00:00.000Z")

        val plan = merged(
            mergeForArrival(
                local(listOf(seen), favorites = listOf(seen.wire.id)),
                remote(emptyList()),
                setOf(seen.wire.id),
            ),
        )

        assertTrue("the seen record must be removed", plan.preview.merged.recipes.isEmpty())
        assertTrue("its favourite goes with it", plan.preview.merged.favoriteIds.isEmpty())
        assertEquals(1, plan.summary.deletionsHonoured)
    }

    @Test
    fun anAccountDeletionNeverRemovesARecipeTheDeviceHasNotSeen() {
        val unseen = recipe(id(7), "2026-02-01T00:00:00.000Z")

        val plan = merged(mergeForArrival(local(listOf(unseen)), remote(emptyList()), emptySet()))

        assertEquals(listOf(unseen), plan.preview.merged.recipes)
        assertEquals(0, plan.summary.deletionsHonoured)
    }

    @Test
    fun anIdenticalRecordIsKeptAndChangesNothing() {
        val same = recipe(id(11), "2026-02-01T00:00:00.000Z")

        val plan = merged(mergeForArrival(local(listOf(same)), remote(listOf(same)), setOf(same.wire.id)))

        assertEquals(listOf(same.wire.id), plan.preview.kept)
        assertEquals(emptyList<CustomRecipe>(), plan.preview.added)
        assertEquals(emptyList<CustomRecipe>(), plan.preview.replaced)
        assertTrue(plan.summary.isEmpty)
        assertEquals(listOf(same.wire.id), plan.syncedIds.toList())
    }

    @Test
    fun theSyncedIdsCoverEveryRecordTheDeviceNowHolds() {
        val localRecipe = recipe(id(12), "2026-02-01T00:00:00.000Z")
        val remoteRecipe = recipe(id(13), "2026-02-01T00:00:00.000Z")

        val plan = merged(mergeForArrival(local(listOf(localRecipe)), remote(listOf(remoteRecipe)), emptySet()))

        assertEquals(setOf(localRecipe.wire.id, remoteRecipe.wire.id), plan.syncedIds)
    }
}

