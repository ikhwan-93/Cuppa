package com.cuppa.coffee.core.validation

import com.cuppa.coffee.core.model.RecipeCatalog
import com.cuppa.coffee.core.model.Result

/**
 * The pure half of doc 04's catalog load: strict framing, then the release
 * catalog rules. Plan C adds the asset read, the off-main-thread dispatch and
 * the memoization.
 */
fun validateCatalogSeed(text: String): Result<RecipeCatalog> =
    when (val parsed = parseStrictJson(text.toByteArray(Charsets.UTF_8))) {
        is Result.Fail -> parsed
        is Result.Ok -> validateCatalog(parsed.value, CatalogOptions(release = true))
    }
