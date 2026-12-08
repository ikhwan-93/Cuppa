package com.cuppa.coffee.core.model

/**
 * Shared limits, kept next to the wire DTOs so every module reads one value.
 * See `docs/02-DATA-SCHEMA.md`.
 */
const val MAX_CATALOG_ENTRIES = 1000
const val MAX_CUSTOM_RECIPES = 500
const val MAX_FAVORITE_IDS = 1500

/** Release builds additionally assert a curated catalog of this size. */
const val RELEASE_MIN_ENTRIES = 16
const val RELEASE_MAX_ENTRIES = 20
