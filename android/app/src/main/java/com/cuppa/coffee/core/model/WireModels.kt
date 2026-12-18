package com.cuppa.coffee.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable enum class Category {
    @SerialName("espresso") ESPRESSO, @SerialName("pour-over") POUR_OVER
}

@Serializable enum class Temperature {
    @SerialName("hot") HOT, @SerialName("iced") ICED
}

@Serializable enum class Brewer {
    @SerialName("v60") V60, @SerialName("kalita-wave") KALITA_WAVE,
    @SerialName("chemex") CHEMEX, @SerialName("other") OTHER
}

@Serializable enum class Grind {
    @SerialName("fine") FINE, @SerialName("medium-fine") MEDIUM_FINE,
    @SerialName("medium") MEDIUM, @SerialName("medium-coarse") MEDIUM_COARSE,
    @SerialName("coarse") COARSE
}

@Serializable enum class StageKind {
    @SerialName("pour") POUR, @SerialName("action") ACTION
}

@Serializable enum class ProvenanceKind {
    @SerialName("published-baseline") PUBLISHED_BASELINE,
    @SerialName("adaptation") ADAPTATION, @SerialName("house") HOUSE
}

@Serializable data class Source(val title: String, val publisher: String, val url: String)

@Serializable data class Provenance(
    val kind: ProvenanceKind,
    val note: String,
    val sources: List<Source>,
)

@Serializable data class StageWire(
    val atSeconds: Int,
    val kind: StageKind,
    val label: String,
    val instruction: String,
    val cumulativeWaterGrams: Double? = null,
)

@Serializable data class MethodWire(
    val waterTempCelsius: Int,
    val brewer: Brewer? = null,
    val hotWaterGrams: Double? = null,
    val iceGrams: Double? = null,
    val grind: Grind? = null,
    val durationSeconds: Int? = null,
    val stages: List<StageWire>? = null,
    val yieldGrams: Double? = null,
    val shotTargetSeconds: Int? = null,
    val milkMl: Double? = null,
    val milkTempCelsius: Int? = null,
    val condensedMilkGrams: Double? = null,
    val tonicMl: Double? = null,
    val dilutionWaterMl: Double? = null,
    // Flavourings: espresso only, allowed hot or iced, scaled with the dose.
    val cocoaGrams: Double? = null,
    val sugarGrams: Double? = null,
    val syrupMl: Double? = null,
    val caramelMl: Double? = null,
)

@Serializable data class RecipeWire(
    val id: String,
    val title: String,
    val summary: String,
    val category: Category,
    val temperature: Temperature,
    val doseGrams: Double,
    val method: MethodWire,
    val preparation: List<String>,
    val assembly: List<String>,
    val provenance: Provenance? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null,
)

@Serializable data class RecipeCatalog(val schemaVersion: Int, val recipes: List<RecipeWire>)

@Serializable data class Backup(
    val format: String,
    val schemaVersion: Int,
    val exportedAt: String,
    val recipes: List<RecipeWire>,
    val favoriteIds: List<String>,
)

// Not wire wrappers: create only from corresponding validated decode paths.
@JvmInline value class CuratedRecipe internal constructor(val wire: RecipeWire)
@JvmInline value class CustomRecipe internal constructor(val wire: RecipeWire)
