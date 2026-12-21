package io.github.byoernn.truegames.data.catalog

import kotlinx.serialization.json.Json

/** Forward compatible within major 1: unknown fields are ignored, missing optionals get defaults. */
val CatalogJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    coerceInputValues = true
}
