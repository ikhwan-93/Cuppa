package com.cuppa.coffee.core.model

import kotlinx.serialization.json.Json

/**
 * The single JSON configuration for every production decode and encode in the
 * app, per `docs/02-DATA-SCHEMA.md`.
 */
val CuppaJson: Json = Json {
    encodeDefaults = false
    explicitNulls = false
    isLenient = false
    ignoreUnknownKeys = false
    coerceInputValues = false
    allowSpecialFloatingPointValues = false
}
