package com.juanking16.stremioplayer

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AnimeClassifierTest {

    @Test
    fun nativeAnimeTypeIsAnime() {
        assertTrue(AnimeClassifier.isAnimeItem("anime", emptyList(), null, null))
    }

    @Test
    fun animationGenreIsNotAnime() {
        assertFalse(AnimeClassifier.isAnimeItem("series", listOf("Animation", "Comedy"), "Top series", "top"))
    }

    @Test
    fun animeGenreIsAnime() {
        assertTrue(AnimeClassifier.isAnimeItem("series", listOf("Anime"), null, null))
    }

    @Test
    fun catalogMarkersClassifyAnime() {
        assertTrue(AnimeClassifier.isAnimeItem("series", emptyList(), "AnimeAV", null))
        assertTrue(AnimeClassifier.isAnimeCatalog(CatalogRef("series", "anime-list", "Catálogo Anime")))
        assertFalse(AnimeClassifier.isAnimeCatalog(CatalogRef("movie", "top", "Películas")))
    }
}
