package com.auratv.launcher

import com.auratv.launcher.util.replaceSafely
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class SafeFileTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun theNewContentReplacesTheOldOneWithNothingLeftBeside() {
        val f = File(folder.root, "apps.tsv")
        f.replaceSafely { it.write("un".toByteArray()) }
        f.replaceSafely { it.write("deux".toByteArray()) }
        assertEquals("deux", f.readText())
        assertArrayEquals(arrayOf("apps.tsv"), folder.root.list())
    }

    @Test fun aWriteCutHalfWayKeepsTheOldContent() {
        val f = File(folder.root, "apps.tsv").apply { writeText("liste entière") }
        assertThrows(IOException::class.java) {
            f.replaceSafely { it.write("liste en".toByteArray()); throw IOException("disque plein") }
        }
        assertEquals("liste entière", f.readText())
        assertArrayEquals(arrayOf("apps.tsv"), folder.root.list())
    }
}
