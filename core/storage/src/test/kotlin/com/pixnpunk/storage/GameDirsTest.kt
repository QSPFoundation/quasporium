package com.pixnpunk.storage

import com.pixnpunk.storage.DirUtil.singleShallowest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GameDirsTest {

    private fun pick(vararg dirs: String): String? = dirs.toList().singleShallowest { it }

    @Test
    fun `the only folder with game files wins`() {
        assertEquals("/files/Game_1/Игра", pick("/files/Game_1/Игра", "/files/Game_1/Игра"))
    }

    @Test
    fun `libraries in subfolders do not hide the game`() {
        assertEquals("/files/Game_1", pick("/files/Game_1/lib", "/files/Game_1", "/files/Game_1/mods/a"))
    }

    @Test
    fun `several games side by side have no single folder`() {
        assertNull(pick("/files/Game_1/one", "/files/Game_1/two"))
        assertNull(pick())
    }
}
