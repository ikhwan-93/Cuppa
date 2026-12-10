package com.cuppa.coffee.ui.explorer

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.cuppa.coffee.R
import com.cuppa.coffee.core.model.Category
import com.cuppa.coffee.core.model.RecipeWire
import com.cuppa.coffee.core.model.formatTenths
import com.cuppa.coffee.core.model.toTenths
import com.cuppa.coffee.ui.recipe.Labels

/**
 * The figures the Explorer shows for a recipe, derived from its own data. The
 * featured card and the list cards read the same derivation, so the arithmetic
 * exists once. Nothing here invents a value: an absent figure stays `null` and
 * the caller decides what to draw.
 */
internal data class RecipeFacts(
    val dose: String,
    val water: String?,
    val ice: String?,
    val time: String?,
    val shotYield: String?,
    val ratio: String?,
    val temperature: String,
    val grind: String?,
    val brewer: String?,
) {
    /** `V60 · Medium` — the featured card's chip. */
    val chip: String get() = listOfNotNull(brewer, grind).joinToString(" · ")

    /** `1:16.7 ratio · 92°C` — the line beside the start action. */
    val summaryLine: String
        get() = listOfNotNull(ratio?.let { "$it ratio" }, temperature).joinToString(" · ")

    /** `18g · 36g yield · 1:2 ratio · 65°C` — a list card's figure line. */
    val figureLine: String
        get() = listOfNotNull(
            dose,
            water,
            ice?.let { "$it ice" },
            shotYield?.let { "$it yield" },
            ratio?.let { "$it ratio" },
            temperature,
        ).joinToString(" · ")
}

private fun grams(value: Double): String = "${formatTenths(toTenths(value))}g"

/** `2:45`, the sample's clock form (no leading zero on the minutes). */
private fun clock(seconds: Int): String {
    val whole = maxOf(0, seconds)
    return "${whole / 60}:${(whole % 60).toString().padStart(2, '0')}"
}

@Composable
internal fun recipeFacts(recipe: RecipeWire): RecipeFacts {
    val method = recipe.method
    val pourOver = recipe.category == Category.POUR_OVER
    val total = if (pourOver) method.hotWaterGrams else method.yieldGrams

    val ratio = if (recipe.doseGrams > 0 && total != null && total > 0) {
        "1:${formatTenths(Math.round(total / recipe.doseGrams * 10).toInt())}"
    } else {
        null
    }

    return RecipeFacts(
        dose = grams(recipe.doseGrams),
        water = method.hotWaterGrams?.let(::grams),
        ice = method.iceGrams?.let(::grams),
        time = (if (pourOver) method.durationSeconds else method.shotTargetSeconds)?.let(::clock),
        shotYield = method.yieldGrams?.let(::grams),
        ratio = ratio,
        temperature = "${method.waterTempCelsius}°C",
        // An espresso method has no grind field, so its chip carries no grind.
        grind = method.grind?.let { Labels.grind(it) },
        brewer = method.brewer?.let { Labels.brewer(it) },
    )
}

/** The four figures across the featured card, divided by hairlines. */
@Composable
internal fun featuredFigures(facts: RecipeFacts): List<Pair<String, String>> = listOf(
    facts.dose to stringResource(R.string.explorer_figure_coffee),
    (facts.water ?: "—") to stringResource(R.string.explorer_figure_water),
    (facts.ice ?: "—") to stringResource(R.string.explorer_figure_ice),
    (facts.time ?: "—") to stringResource(R.string.explorer_figure_time),
)
