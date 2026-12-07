package com.cuppa.coffee.ui.settings

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cuppa.coffee.AppContainer
import com.cuppa.coffee.CuppaApplication
import com.cuppa.coffee.core.model.Result
import com.cuppa.coffee.data.room.CuppaDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.IOException

@RunWith(AndroidJUnit4::class)
class SettingsTransferTest {
    private lateinit var db: CuppaDatabase
    private lateinit var app: AppContainer
    private lateinit var vm: SettingsViewModel

    @Before fun setup() {
        val context = ApplicationProvider.getApplicationContext<CuppaApplication>()
        db = CuppaDatabase.inMemory(context)
        app = AppContainer(context, db, context.container.settings, context.container.session)
        vm = SettingsViewModel(app)
    }

    @After fun close() = db.close()

    private suspend fun done() = withTimeout(10000) { vm.state.first { !it.busy } }

    @Test fun cancelAndStalePreviewLeaveNewerFavoritesIntact() = runBlocking {
        val ids = (app.catalog.curatedIds() as Result.Ok).value
        val json = """{"format":"cuppa-backup","schemaVersion":1,"exportedAt":"2026-01-01T00:00:00.000Z","recipes":[],"favoriteIds":["${ids[0]}"]}"""
        vm.read { json.byteInputStream() }
        assertEquals(listOf(ids[0]), done().preview!!.favoritesAdded)
        vm.dismiss()
        vm.confirmImport()
        assertEquals(0L, (app.library.readLibrary() as Result.Ok).value.revision)
        vm.read { json.byteInputStream() }
        done()
        assertTrue(app.library.setFavorite(ids[1], true, 0) is Result.Ok)
        vm.confirmImport()
        assertTrue(done().message!!.contains("fresh preview"))
        assertEquals(listOf(ids[1]), (app.library.readLibrary() as Result.Ok).value.favoriteIds)
        vm.read { json.byteInputStream() }
        done()
        vm.confirmImport()
        assertEquals("Backup imported.", done().message)
        assertEquals(ids.take(2).toSet(), (app.library.readLibrary() as Result.Ok).value.favoriteIds.toSet())
    }

    @Test fun streamErrorsAndSuccessfulSaveAreDistinguished() = runBlocking {
        vm.read { throw IOException() }
        assertNull(done().preview)
        vm.prepareExport()
        done()
        vm.write { object : ByteArrayOutputStream() { override fun close() { throw IOException() } } }
        assertTrue(done().message!!.contains("incomplete"))
        val output = ByteArrayOutputStream()
        vm.prepareExport()
        val expected = done().export!!.json
        vm.write { output }
        assertEquals("Backup exported.", done().message)
        assertEquals(expected, output.toString("UTF-8"))
    }
}
