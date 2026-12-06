package com.cuppa.coffee.data.backup

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.cuppa.coffee.core.backup.LibraryRecord
import com.cuppa.coffee.core.backup.MAX_BACKUP_BYTES
import com.cuppa.coffee.core.model.Issue
import com.cuppa.coffee.core.model.IssueCode
import com.cuppa.coffee.core.model.Result
import com.cuppa.coffee.data.catalog.CatalogRepository
import com.cuppa.coffee.data.repository.RoomLibraryRepository
import com.cuppa.coffee.data.room.CuppaDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class BackupTransferTest {

    private val emptyBackup = """
        {
          "format": "cuppa-backup",
          "schemaVersion": 1,
          "exportedAt": "2026-01-01T00:00:00.000Z",
          "recipes": [],
          "favoriteIds": []
        }
    """.trimIndent()

    private val expectedEmptyExport = """
        {
          "format": "cuppa-backup",
          "schemaVersion": 1,
          "exportedAt": "2026-01-01T00:00:00.000Z",
          "recipes": [],
          "favoriteIds": []
        }
    """.trimIndent() + "\n"

    private lateinit var database: CuppaDatabase
    private lateinit var transfer: BackupTransfer

    @Before
    fun open() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        database = CuppaDatabase.inMemory(context)
        val catalog = CatalogRepository.create(context)
        val repository = RoomLibraryRepository(
            database,
            runBlocking { (catalog.curatedIds() as Result.Ok).value },
        )
        transfer = BackupTransfer(repository, catalog)
    }

    @After
    fun close() {
        database.close()
    }

    @Test
    fun anEmptyBackupPreviewsAgainstAnEmptyLibrary() = runBlocking {
        val result = transfer.prepareImport(emptyBackup.toByteArray(Charsets.UTF_8))

        assertTrue("expected a preview, got $result", result is Result.Ok)
        val preview = (result as Result.Ok).value
        assertEquals(emptyList<Any>(), preview.added)
        assertEquals(emptyList<Any>(), preview.replaced)
        assertEquals(emptyList<String>(), preview.kept)
        assertEquals(emptyList<String>(), preview.favoritesAdded)
        assertEquals(emptyList<String>(), preview.favoritesSkipped)
        assertEquals(LibraryRecord(0, emptyList(), emptyList()), preview.merged)
    }

    @Test
    fun bytesThatAreNotJsonAreRefused() = runBlocking {
        val result = transfer.prepareImport("not json".toByteArray(Charsets.UTF_8))
        assertEquals(Result.Fail(listOf(Issue("", IssueCode.INVALID_JSON))), result)
    }

    @Test
    fun anOversizedImportIsRefused() = runBlocking {
        val result = transfer.prepareImport(ByteArray(MAX_BACKUP_BYTES + 1))
        assertEquals(Result.Fail(listOf(Issue("", IssueCode.TOO_LARGE))), result)
    }

    @Test
    fun anEmptyLibraryExportsTheExactDocument() = runBlocking {
        val result = transfer.export("2026-01-01T00:00:00.000Z")

        assertTrue("expected an export, got $result", result is Result.Ok)
        val export = (result as Result.Ok).value
        assertEquals(expectedEmptyExport, export.json)
        assertEquals("cuppa-backup-2026-01-01.json", export.fileName)
        assertEquals(export.json.toByteArray(Charsets.UTF_8).size, export.byteLength)
    }

    /** The export survives a real file round trip through the stream helpers. */
    @Test
    fun anExportWrittenToAFileReadsBackAsAValidPreview() = runBlocking {
        val export = (transfer.export("2026-01-01T00:00:00.000Z") as Result.Ok).value
        val file = File(ApplicationProvider.getApplicationContext<android.content.Context>().cacheDir, "round-trip.json")
        file.delete()

        assertTrue(
            "expected the write to succeed",
            writeAll(file.outputStream(), export.json.toByteArray(Charsets.UTF_8)) is Result.Ok,
        )

        val read = readCapped(file.inputStream())
        assertTrue("expected the read to succeed, got $read", read is Result.Ok)

        val preview = transfer.prepareImport((read as Result.Ok).value)
        assertTrue("expected a preview, got $preview", preview is Result.Ok)
        assertEquals(emptyList<Any>(), (preview as Result.Ok).value.added)
    }
}
