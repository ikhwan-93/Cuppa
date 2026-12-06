package com.cuppa.coffee.core.model

/**
 * The domain projection of a recipe: category-specialised, with brewing
 * methods that differ per category. Distinct from the wire DTOs, which stay
 * flat supersets so no hidden class discriminator is needed on the wire.
 */
sealed interface Recipe {
    val id: String
    val title: String
    val summary: String
    val category: Category
    val temperature: Temperature
    val doseGrams: Double
    val preparation: List<String>
    val assembly: List<String>
}

data class PourOverRecipe(
    override val id: String,
    override val title: String,
    override val summary: String,
    override val temperature: Temperature,
    override val doseGrams: Double,
    override val preparation: List<String>,
    override val assembly: List<String>,
    val brewer: Brewer,
    val hotWaterGrams: Double,
    val iceGrams: Double?,
    val waterTempCelsius: Int,
    val grind: Grind,
    val durationSeconds: Int,
    val stages: List<Stage>,
) : Recipe {
    override val category: Category get() = Category.POUR_OVER
}

data class EspressoRecipe(
    override val id: String,
    override val title: String,
    override val summary: String,
    override val temperature: Temperature,
    override val doseGrams: Double,
    override val preparation: List<String>,
    override val assembly: List<String>,
    val yieldGrams: Double,
    val waterTempCelsius: Int,
    val shotTargetSeconds: Int,
    val milkMl: Double?,
    val milkTempCelsius: Int?,
    val iceGrams: Double?,
    val condensedMilkGrams: Double?,
    val tonicMl: Double?,
    val dilutionWaterMl: Double?,
) : Recipe {
    override val category: Category get() = Category.ESPRESSO
}

sealed interface Stage {
    val atSeconds: Int
    val label: String
    val instruction: String
}

data class PourStage(
    override val atSeconds: Int,
    override val label: String,
    override val instruction: String,
    val cumulativeWaterGrams: Double,
) : Stage

data class ActionStage(
    override val atSeconds: Int,
    override val label: String,
    override val instruction: String,
) : Stage

/**
 * Projects wire data onto the category-specialised domain model.
 *
 * **Call only on wire data that has already passed validation.** This function
 * is a projection, not a validator: it throws [IllegalStateException] when a
 * field the category requires is absent, which validation is responsible for
 * rejecting first with a proper issue code.
 */
fun RecipeWire.toDomain(): Recipe = when (category) {
    Category.POUR_OVER -> PourOverRecipe(
        id = id,
        title = title,
        summary = summary,
        temperature = temperature,
        doseGrams = doseGrams,
        preparation = preparation,
        assembly = assembly,
        brewer = requireField("method.brewer", method.brewer),
        hotWaterGrams = requireField("method.hotWaterGrams", method.hotWaterGrams),
        iceGrams = method.iceGrams,
        waterTempCelsius = method.waterTempCelsius,
        grind = requireField("method.grind", method.grind),
        durationSeconds = requireField("method.durationSeconds", method.durationSeconds),
        stages = requireField("method.stages", method.stages).map { stage ->
            when (stage.kind) {
                StageKind.POUR -> PourStage(
                    atSeconds = stage.atSeconds,
                    label = stage.label,
                    instruction = stage.instruction,
                    cumulativeWaterGrams = requireField(
                        "method.stages.cumulativeWaterGrams",
                        stage.cumulativeWaterGrams,
                    ),
                )
                StageKind.ACTION -> ActionStage(
                    atSeconds = stage.atSeconds,
                    label = stage.label,
                    instruction = stage.instruction,
                )
            }
        },
    )

    Category.ESPRESSO -> EspressoRecipe(
        id = id,
        title = title,
        summary = summary,
        temperature = temperature,
        doseGrams = doseGrams,
        preparation = preparation,
        assembly = assembly,
        yieldGrams = requireField("method.yieldGrams", method.yieldGrams),
        waterTempCelsius = method.waterTempCelsius,
        shotTargetSeconds = requireField("method.shotTargetSeconds", method.shotTargetSeconds),
        milkMl = method.milkMl,
        milkTempCelsius = method.milkTempCelsius,
        iceGrams = method.iceGrams,
        condensedMilkGrams = method.condensedMilkGrams,
        tonicMl = method.tonicMl,
        dilutionWaterMl = method.dilutionWaterMl,
    )
}

private fun <T : Any> requireField(path: String, value: T?): T =
    value ?: error("$path is required for this category but was absent")
