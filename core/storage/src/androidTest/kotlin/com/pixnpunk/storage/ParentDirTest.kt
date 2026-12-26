package com.pixnpunk.storage

import android.content.Context
import androidx.documentfile.provider.DocumentFile
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.pixnpunk.storage.FileUtil.parentDir
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class ParentDirTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val roots = listOfNotNull(context.filesDir, context.getExternalFilesDir(null))
        .map { File(it, "parent-test") }

    @After
    fun tearDown() = roots.forEach { it.deleteRecursively() }

    @Test
    fun findsTheParentInInternalAndExternalStorage() {
        for (root in roots) {
            val dir = File(root, "Игра 1").apply { mkdirs() }
            val game = File(dir, "game.qsp").apply { writeText("game") }

            assertEquals(DocumentFile.fromFile(dir).uri, DocumentFile.fromFile(game).parentDir(context)?.uri)
        }
    }
}
