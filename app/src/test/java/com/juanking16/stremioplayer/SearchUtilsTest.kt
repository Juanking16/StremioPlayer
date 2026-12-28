package com.juanking16.stremioplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchUtilsTest {

    @Test
    fun normalizeStripsAccentsAndSymbols() {
        assertEquals("busqueda", SearchUtils.normalize("Búsqueda"))
        assertEquals("onepiece", SearchUtils.normalize("One Piece!"))
    }

    @Test
    fun editDistanceKnownValues() {
        assertEquals(0, SearchUtils.editDistance("abc", "abc"))
        assertEquals(3, SearchUtils.editDistance("", "abc"))
        assertEquals(1, SearchUtils.editDistance("kitten", "sitten"))
        assertEquals(3, SearchUtils.editDistance("saturday", "sunday"))
    }

    @Test
    fun matchesContainsNormalized() {
        assertTrue(SearchUtils.matches("one piece", "One Piece: East Blue"))
        assertFalse(SearchUtils.matches("naruto", "Bleach"))
    }

    @Test
    fun typoToleranceForLongQueries() {
        assertTrue(SearchUtils.matches("breaking bad", "Breaking Bad"))
        assertTrue(SearchUtils.matches("breking bad", "Breaking Bad"))
    }
}
