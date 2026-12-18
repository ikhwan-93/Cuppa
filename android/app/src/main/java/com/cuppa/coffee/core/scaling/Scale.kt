package com.cuppa.coffee.core.scaling

import com.cuppa.coffee.core.model.ActionStage
import com.cuppa.coffee.core.model.Category
import com.cuppa.coffee.core.model.EspressoRecipe
import com.cuppa.coffee.core.model.PourOverRecipe
import com.cuppa.coffee.core.model.PourStage
import com.cuppa.coffee.core.model.Recipe
import com.cuppa.coffee.core.model.Stage
import com.cuppa.coffee.core.model.StageKind
import com.cuppa.coffee.core.model.Temperature
import com.cuppa.coffee.core.model.toTenths

/**
 * Nearest integer division, ties up. Requires `n >= 0` and `d > 0`.
 *
 * The arithmetic runs in `Long` so the doubled numerator cannot wrap: the
 * pour-over dose bounds reach `Int.MAX_VALUE / 2`, and a wrapped result would
 * be a negative gram figure on screen.
 */
fun roundDiv(n: Long, d: Long): Long {
    require(n >= 0) { "roundDiv requires a non-negative numerator" }
    require(d > 0) { "roundDiv requires a positive divisor" }
    return (2 * n + d) / (2 * d)
}

/** `Int` form of [roundDiv]; throws when the quotient leaves the `Int` range. */
fun roundDiv(n: Int, d: Int): Int {
    val quotient = roundDiv(n.toLong(), d.toLong())
    require(quotient >= Int.MIN_VALUE.toLong() && quotient <= Int.MAX_VALUE.toLong()) {
        "roundDiv quotient $quotient is outside the Int range"
    }
    return quotient.toInt()
}

/** Calculator input bounds, in tenths of a gram. Mirrors the doc 02 ranges. */
val DOSE_BOUNDS_TENTHS: Map<Category, IntRange> = mapOf(
    Category.ESPRESSO to 50..300,
    Category.POUR_OVER to 50..1000,
)

private val QUANTITY_PATTERN = Regex("^([0-9]+)(?:[.,]([0-9]))?$")

/** Parses a UI quantity field to tenths. Accepts `.` or `,` as decimal separator. */
fun parseQuantity(text: String): Int? {
    val match = QUANTITY_PATTERN.matchEntire(text.trim()) ?: return null
    val whole = match.groupValues[1].toLongOrNull() ?: return null
    // Without this bound the `* 10` below wraps, and a wrapped value can land
    // inside the Int range and look like a small, plausible dose.
    if (whole > Int.MAX_VALUE / 10L) return null
    val fraction = match.groupValues[2].ifEmpty { "0" }.toLong()
    val tenths = whole * 10 + fraction
    if (tenths < Int.MIN_VALUE.toLong() || tenths > Int.MAX_VALUE.toLong()) return null
    return tenths.toInt()
}

data class ScaledStage(
    val atSeconds: Int,
    val kind: StageKind,
    val label: String,
    val instruction: String,
    /** Cumulative hot water after a fresh tare; pour stages only. */
    val cumulativeTenths: Int? = null,
    /** This pour's incremental dose; pour stages only. */
    val incrementTenths: Int? = null,
)

data class ScaledRecipe(
    val recipeId: String,
    val category: Category,
    val temperature: Temperature,
    val doseTenths: Int,
    val baseDoseTenths: Int,
    val waterTempCelsius: Int,
    val hotWaterTenths: Int? = null,
    val iceTenths: Int? = null,
    val totalWaterTenths: Int? = null,
    val yieldTenths: Int? = null,
    val shotTargetSeconds: Int? = null,
    val milkMlTenths: Int? = null,
    val milkTempCelsius: Int? = null,
    val condensedMilkTenths: Int? = null,
    val tonicMlTenths: Int? = null,
    val dilutionWaterMlTenths: Int? = null,
    /** Flavourings, in tenths of a gram or millilitre. */
    val cocoaTenths: Int? = null,
    val sugarTenths: Int? = null,
    val syrupTenths: Int? = null,
    val caramelTenths: Int? = null,
    val stages: List<ScaledStage>? = null,
    /** `1:<value>` numerator in tenths, from unrounded base quantities. */
    val ratioTenths: Int,
    /** Iced pour-over only: coffee : hot water. */
    val secondaryRatioTenths: Int? = null,
    /** Iced pour-over only: whole percent of total brew water that is ice. */
    val iceSharePercent: Int? = null,
    /** Scaling collapsed a target or rounded an ingredient to zero. */
    val tooSmall: Boolean,
)

/**
 * Narrows a `Long` result to `Int`, refusing rather than truncating. Every
 * scaled figure goes through here: a wrapped quantity would show a plausible
 * gram value on screen that no recipe ever had.
 */
private fun checkedInt(value: Long, what: String): Int {
    require(value >= Int.MIN_VALUE.toLong() && value <= Int.MAX_VALUE.toLong()) {
        "$what is outside the tenths range: $value"
    }
    return value.toInt()
}

private fun scaleTenths(baseTenths: Int, doseTenths: Int, baseDoseTenths: Int): Int =
    checkedInt(
        roundDiv(baseTenths.toLong() * doseTenths.toLong(), baseDoseTenths.toLong()),
        "scaled quantity",
    )

private fun scaleStage(
    stage: Stage,
    doseTenths: Int,
    baseDoseTenths: Int,
    previousTenths: Int,
): Pair<ScaledStage, Int?> = when (stage) {
    is ActionStage -> ScaledStage(
        atSeconds = stage.atSeconds,
        kind = StageKind.ACTION,
        label = stage.label,
        instruction = stage.instruction,
    ) to null

    is PourStage -> {
        val cumulativeTenths = scaleTenths(
            toTenths(stage.cumulativeWaterGrams),
            doseTenths,
            baseDoseTenths,
        )
        ScaledStage(
            atSeconds = stage.atSeconds,
            kind = StageKind.POUR,
            label = stage.label,
            instruction = stage.instruction,
            cumulativeTenths = cumulativeTenths,
            incrementTenths = cumulativeTenths - previousTenths,
        ) to cumulativeTenths
    }
}

/**
 * Scales a recipe to a requested dose. All arithmetic is integer tenths; the
 * scale factor is never rounded and displayed values are never fed back.
 *
 * Throws [IllegalArgumentException] when [doseTenths] is outside the category
 * bounds: clamping would show numbers the recipe never had.
 */
fun scaleRecipe(recipe: Recipe, doseTenths: Int): ScaledRecipe {
    val bounds = requireNotNull(DOSE_BOUNDS_TENTHS[recipe.category]) {
        "no dose bounds for ${recipe.category}"
    }
    require(doseTenths >= bounds.first && doseTenths <= bounds.last) {
        "dose $doseTenths is outside the ${recipe.category} bounds ${bounds.first}..${bounds.last}"
    }

    val baseDoseTenths = toTenths(recipe.doseGrams)

    return when (recipe) {
        is PourOverRecipe -> scalePourOver(recipe, doseTenths, baseDoseTenths)
        is EspressoRecipe -> scaleEspresso(recipe, doseTenths, baseDoseTenths)
    }
}

private fun scalePourOver(
    recipe: PourOverRecipe,
    doseTenths: Int,
    baseDoseTenths: Int,
): ScaledRecipe {
    val baseHotTenths = toTenths(recipe.hotWaterGrams)
    val hotWaterTenths = scaleTenths(baseHotTenths, doseTenths, baseDoseTenths)
    var tooSmall = hotWaterTenths <= 0

    var baseIceTenths = 0
    var iceTenths: Int? = null
    recipe.iceGrams?.let { grams ->
        baseIceTenths = toTenths(grams)
        val scaledIce = scaleTenths(baseIceTenths, doseTenths, baseDoseTenths)
        iceTenths = scaledIce
        if (scaledIce <= 0) tooSmall = true
    }

    // Summed in `Long`: an `Int` sum of two valid figures can wrap, and the
    // wrapped value must never reach the ratio arithmetic below.
    val baseTotalTenths = baseHotTenths.toLong() + baseIceTenths.toLong()

    var previousTenths = 0
    val stages = recipe.stages.map { stage ->
        val (scaled, cumulativeTenths) = scaleStage(stage, doseTenths, baseDoseTenths, previousTenths)
        if (cumulativeTenths != null) {
            if (cumulativeTenths <= previousTenths) tooSmall = true
            previousTenths = cumulativeTenths
        }
        scaled
    }

    return ScaledRecipe(
        recipeId = recipe.id,
        category = recipe.category,
        temperature = recipe.temperature,
        doseTenths = doseTenths,
        baseDoseTenths = baseDoseTenths,
        waterTempCelsius = recipe.waterTempCelsius,
        hotWaterTenths = hotWaterTenths,
        iceTenths = iceTenths,
        totalWaterTenths = checkedInt(hotWaterTenths.toLong() + (iceTenths ?: 0).toLong(), "total water"),
        stages = stages,
        ratioTenths = checkedInt(roundDiv(10L * baseTotalTenths, baseDoseTenths.toLong()), "ratio"),
        secondaryRatioTenths = if (baseIceTenths > 0) {
            checkedInt(roundDiv(10L * baseHotTenths.toLong(), baseDoseTenths.toLong()), "secondary ratio")
        } else {
            null
        },
        iceSharePercent = if (baseIceTenths > 0) {
            checkedInt(roundDiv(100L * baseIceTenths.toLong(), baseTotalTenths), "ice share")
        } else {
            null
        },
        tooSmall = tooSmall,
    )
}

private fun scaleEspresso(
    recipe: EspressoRecipe,
    doseTenths: Int,
    baseDoseTenths: Int,
): ScaledRecipe {
    val baseYieldTenths = toTenths(recipe.yieldGrams)
    val yieldTenths = scaleTenths(baseYieldTenths, doseTenths, baseDoseTenths)
    var tooSmall = yieldTenths <= 0

    var milkMlTenths: Int? = null
    var iceTenths: Int? = null
    var condensedMilkTenths: Int? = null
    var tonicMlTenths: Int? = null
    var dilutionWaterMlTenths: Int? = null
    var cocoaTenths: Int? = null
    var sugarTenths: Int? = null
    var syrupTenths: Int? = null
    var caramelTenths: Int? = null

    val optionalQuantities = listOf(
        recipe.milkMl to { value: Int -> milkMlTenths = value },
        recipe.iceGrams to { value: Int -> iceTenths = value },
        recipe.condensedMilkGrams to { value: Int -> condensedMilkTenths = value },
        recipe.tonicMl to { value: Int -> tonicMlTenths = value },
        recipe.dilutionWaterMl to { value: Int -> dilutionWaterMlTenths = value },
        recipe.cocoaGrams to { value: Int -> cocoaTenths = value },
        recipe.sugarGrams to { value: Int -> sugarTenths = value },
        recipe.syrupMl to { value: Int -> syrupTenths = value },
        recipe.caramelMl to { value: Int -> caramelTenths = value },
    )

    optionalQuantities.forEach { (quantity, assign) ->
        if (quantity == null) return@forEach
        val scaled = scaleTenths(toTenths(quantity), doseTenths, baseDoseTenths)
        if (scaled <= 0) tooSmall = true
        assign(scaled)
    }

    return ScaledRecipe(
        recipeId = recipe.id,
        category = recipe.category,
        temperature = recipe.temperature,
        doseTenths = doseTenths,
        baseDoseTenths = baseDoseTenths,
        waterTempCelsius = recipe.waterTempCelsius,
        yieldTenths = yieldTenths,
        shotTargetSeconds = recipe.shotTargetSeconds,
        milkMlTenths = milkMlTenths,
        milkTempCelsius = recipe.milkTempCelsius,
        iceTenths = iceTenths,
        condensedMilkTenths = condensedMilkTenths,
        tonicMlTenths = tonicMlTenths,
        dilutionWaterMlTenths = dilutionWaterMlTenths,
        cocoaTenths = cocoaTenths,
        sugarTenths = sugarTenths,
        syrupTenths = syrupTenths,
        caramelTenths = caramelTenths,
        ratioTenths = checkedInt(roundDiv(10L * baseYieldTenths, baseDoseTenths.toLong()), "ratio"),
        tooSmall = tooSmall,
    )
}
