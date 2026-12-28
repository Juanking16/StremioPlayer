package com.juanking16.stremioplayer

object AnimeClassifier {

    private val catalogMarkers = listOf("anime", "animé", "animeav", "animes")

    fun isAnimeCatalog(catalog: CatalogRef): Boolean =
        catalog.type.contains("anime", ignoreCase = true) ||
            catalogMarkers.any { marker ->
                catalog.name.contains(marker, ignoreCase = true) ||
                    catalog.id.contains(marker, ignoreCase = true)
            }

    fun isAnimeItem(
        type: String,
        genres: List<String>,
        catalogName: String?,
        catalogId: String?
    ): Boolean {
        if (type.equals("anime", ignoreCase = true)) return true
        if (genres.any { it.contains("anime", ignoreCase = true) }) return true
        val name = catalogName.orEmpty()
        val id = catalogId.orEmpty()
        return catalogMarkers.any { marker ->
            name.contains(marker, ignoreCase = true) || id.contains(marker, ignoreCase = true)
        }
    }
}
