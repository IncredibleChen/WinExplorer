package com.example.winexplorer

import org.junit.Assert.assertEquals
import org.junit.Test

class TerminalPathLogicTest {

    @Test
    fun resolvesAbsoluteRelativeHomeAndParentPaths() {
        assertEquals("/storage/emulated/0/Download", TerminalPathLogic.resolveCwd("/storage/emulated/0", "Download"))
        assertEquals("/storage/emulated/0", TerminalPathLogic.resolveCwd("/storage/emulated/0/Download", ".."))
        assertEquals("/data/local/tmp", TerminalPathLogic.resolveCwd("/storage/emulated/0", "/data/local/tmp/./"))
        assertEquals(ExplorerUiState.DEFAULT_ROOT_PATH, TerminalPathLogic.resolveCwd("/data", "~"))
        assertEquals("/storage/emulated/0/Documents", TerminalPathLogic.resolveCwd("/data", "~/Documents"))
        assertEquals("/", TerminalPathLogic.resolveCwd("/", ".."))
        assertEquals("/", TerminalPathLogic.resolveCwd("/a/b", "../.."))
        assertEquals("/sdcard/My Folder", TerminalPathLogic.resolveCwd("/sdcard", "\"My Folder\""))
    }

    @Test
    fun shellQuoteEscapesSingleQuotesAndSpaces() {
        assertEquals("'abc'", TerminalPathLogic.shellQuote("abc"))
        assertEquals("'My Folder'", TerminalPathLogic.shellQuote("My Folder"))
        assertEquals("'it'\\''s'", TerminalPathLogic.shellQuote("it's"))
    }
}
