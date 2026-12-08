package com.cuppa.coffee.ui.navigation

import java.net.URLEncoder

/**
 * Doc 04's routes. Only the id crosses a route boundary, and it is validated
 * before any lookup, so a malformed id shows the not-found copy instead of
 * reaching a repository.
 */
object Routes {

    const val EXPLORE = "explore"
    const val LIBRARY = "library"
    const val RECIPE = "recipe/{id}"
    const val SETTINGS = "settings"
    const val NEW = "editor/new?from={slug}"
    const val EDIT = "editor/edit/{id}"
    const val EDITOR_DIRTY = "editorDirty"
    fun newRecipe(from: String? = null) = if (from == null) "editor/new" else "editor/new?from=${android.net.Uri.encode(from)}"
    fun edit(id: String) = "editor/edit/${android.net.Uri.encode(id)}"
    const val RECIPE_ID = "id"

    /**
     * Curated ids are lowercase words and hyphens; custom ids are
     * `custom-<uuid>`. Anything else cannot name a record.
     */
    private val ID_PATTERN = Regex("^[A-Za-z0-9][A-Za-z0-9._-]{0,127}$")

    fun recipe(id: String): String = "recipe/${URLEncoder.encode(id, "UTF-8")}"

    fun isValidId(id: String): Boolean = ID_PATTERN.matches(id)
}
