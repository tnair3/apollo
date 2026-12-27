package com.tejasnair.apollo

import com.tejasnair.apollo.data.local.files.ImportFailure
import com.tejasnair.apollo.data.local.files.ImportResult
import com.tejasnair.apollo.data.local.files.UploadBatch
import com.tejasnair.apollo.data.local.files.UploadFile
import com.tejasnair.apollo.data.local.files.UploadStore
import com.tejasnair.apollo.data.local.files.readBatch
import com.tejasnair.apollo.data.local.files.toLines
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class UploadStoreTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val saved get() = File(folder.root, "upload.txt")

    // A new store reads everything back, as the app does after it was closed
    private fun reopen() = UploadStore(saved)

    private fun files(vararg names: String) = names.map { UploadFile("content://$it", "$it.mp3", 100) }

    @Test
    fun anUpload_carriesOnAfterTheAppIsClosed() = runBlocking {
        val store = reopen()
        store.add(files("a", "b", "c", "d"))
        store.start()
        store.finish(0, ImportResult.Added)
        store.finish(1, ImportResult.Failed(ImportFailure.NO_SPACE))

        val later = reopen()
        assertEquals("c.mp3", later.next()?.value?.name)
        assertEquals(store.batch.value, later.batch.value)
        assertTrue(later.batch.value.isUploading)
    }

    @Test
    fun files_waitUntilTheUploadIsStarted() = runBlocking {
        val store = reopen()
        store.add(files("a"))
        assertEquals(null, store.next())
        assertFalse(store.batch.value.isUploading)
        store.start()
        assertEquals(0, store.next()?.index)
    }

    @Test
    fun results_stayUntilTheNextUpload() = runBlocking {
        val store = reopen()
        store.add(files("a"))
        store.start()
        store.finish(0, ImportResult.Duplicate)
        assertEquals(null, store.next())

        val later = reopen().apply { load() }
        assertTrue(later.batch.value.isFinished)
        assertEquals("1 duplicate", later.batch.value.counts().summary())

        later.add(files("a", "b"))
        assertEquals(files("a", "b"), later.batch.value.files)
        assertFalse(reopen().apply { load() }.batch.value.isStarted)
    }

    @Test
    fun filesAddedWhileUploading_joinTheEnd() = runBlocking {
        val store = reopen()
        store.add(files("a", "b"))
        store.start()
        store.finish(0, ImportResult.Added)
        store.add(files("b", "c"))
        assertEquals(listOf("a.mp3", "b.mp3", "c.mp3"), store.batch.value.files.map { it.name })
        assertEquals(store.batch.value, reopen().apply { load() }.batch.value)
    }

    @Test
    fun aLineThatWasCutOff_isIgnored() = runBlocking {
        val store = reopen()
        store.add(files("a", "b"))
        store.start()
        saved.appendText("done\t0\tadd")

        val later = reopen()
        assertEquals(0, later.next()?.index)
        later.finish(0, ImportResult.Added)
        assertEquals(1, reopen().next()?.index)
    }

    @Test
    fun oddNames_areReadBackAsOneLine() {
        val batch = UploadBatch(listOf(UploadFile("content://a", "One\tTwo\nThree.mp3", 5), UploadFile("content://b", "")))
        assertEquals(listOf("One Two Three.mp3", ""), readBatch(batch.toLines()).files.map { it.name })
        assertEquals(UploadBatch(), readBatch(""))
    }
}
