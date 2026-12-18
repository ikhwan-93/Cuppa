package com.cuppa.coffee.ui.editor

import com.cuppa.coffee.core.model.*
import com.cuppa.coffee.core.scaling.parseQuantity
import com.cuppa.coffee.core.validation.validateCustomRecipe
import java.util.UUID
import kotlinx.serialization.json.*

internal data class StageDraft(val key: UUID = UUID.randomUUID(), val kind: String = "pour", val fields: Map<String,String> = emptyMap())
internal data class StepDraft(val text: String = "", val key: UUID = UUID.randomUUID())

internal fun parseTime(raw: String): Int? {
    val match = Regex("([0-9]+)(?::([0-5][0-9]))?").matchEntire(raw.trim()) ?: return null
    val whole = match.groupValues[1].toIntOrNull() ?: return null
    val seconds = match.groups[2]?.value?.toInt() ?: return whole
    return (whole * 60L + seconds).takeIf { it <= Int.MAX_VALUE }?.toInt()
}

internal data class EditorDraft(
    val category: String = "pour-over", val temperature: String = "hot",
    val common: Map<String,String> = emptyMap(),
    val pour: Map<String,String> = mapOf("waterTempCelsius" to "94", "durationSeconds" to "3:00", "brewer" to "v60", "grind" to "medium-fine"),
    val espresso: Map<String,String> = mapOf("waterTempCelsius" to "93", "shotTargetSeconds" to "0:28"),
    val stages: List<StageDraft> = listOf(StageDraft(fields = mapOf("atSeconds" to "0:00"))),
    val preparation: List<StepDraft> = listOf(StepDraft()), val assembly: List<StepDraft> = listOf(StepDraft()),
) {
    val isPour get() = category == "pour-over"
    val method get() = if (isPour) pour else espresso
    val methodKeys get() = buildList {
        add("waterTempCelsius")
        if (isPour) addAll(listOf("brewer", "grind", "hotWaterGrams", "durationSeconds"))
        else {
            addAll(listOf("yieldGrams", "shotTargetSeconds", "milkMl", "condensedMilkGrams", "dilutionWaterMl", "cocoaGrams", "sugarGrams", "syrupMl", "caramelMl"))
            if (temperature == "hot" && !espresso["milkMl"].isNullOrBlank()) add("milkTempCelsius")
            if (temperature == "iced") add("tonicMl")
        }
        if (temperature == "iced") add("iceGrams")
    }

    fun setMethod(key: String, text: String) = if (isPour) copy(pour = pour + (key to text)) else copy(espresso = espresso + (key to text))

    fun validate(id: String, created: String, updated: String) = validateCustomRecipe(buildJsonObject {
        put("id", id); put("createdAt", created); put("updatedAt", updated)
        put("category", category); put("temperature", temperature)
        put("title", common["title"].orEmpty()); put("summary", common["summary"].orEmpty())
        put("doseGrams", number("doseGrams", common["doseGrams"].orEmpty()))
        put("preparation", JsonArray(preparation.map { JsonPrimitive(it.text) }))
        put("assembly", JsonArray(assembly.map { JsonPrimitive(it.text) }))
        putJsonObject("method") {
            methodKeys.forEach { key ->
                val text = method[key].orEmpty()
                if (key in listOf("brewer", "grind")) put(key,text)
                else if (text.isNotBlank() || key !in optional) put(key,number(key,text))
            }
            if (isPour) putJsonArray("stages") { stages.forEach { stage -> addJsonObject {
                put("kind", stage.kind)
                put("label", stage.fields["label"].orEmpty()); put("instruction", stage.fields["instruction"].orEmpty())
                put("atSeconds", number("atSeconds", stage.fields["atSeconds"].orEmpty()))
                if (stage.kind == "pour") put("cumulativeWaterGrams", number("cumulativeWaterGrams",stage.fields["cumulativeWaterGrams"].orEmpty()))
            } } }
        }
    })

    companion object {
        private val optional = setOf("milkMl", "condensedMilkGrams", "dilutionWaterMl", "milkTempCelsius", "tonicMl", "cocoaGrams", "sugarGrams", "syrupMl", "caramelMl")
        private fun number(key: String, text: String): JsonElement = when {
            key.endsWith("Seconds") -> parseTime(text)?.let(::JsonPrimitive)
            key.endsWith("Celsius") -> text.trim().takeIf { it.matches(Regex("[0-9]+")) }?.toIntOrNull()?.let(::JsonPrimitive)
            else -> parseQuantity(text)?.let { JsonPrimitive(it / 10.0) }
        } ?: JsonPrimitive(text)

        fun from(recipe: RecipeWire): EditorDraft {
            val json = CuppaJson.encodeToJsonElement(recipe).jsonObject
            val method = json.getValue("method").jsonObject.filterValues { it is JsonPrimitive }.mapValues { it.value.jsonPrimitive.content }
            val base = EditorDraft(category = json.getValue("category").jsonPrimitive.content,
                temperature = json.getValue("temperature").jsonPrimitive.content,
                common = listOf("title","summary","doseGrams").associateWith { json.getValue(it).jsonPrimitive.content },
                preparation = recipe.preparation.map { StepDraft(it) }, assembly = recipe.assembly.map { StepDraft(it) })
            if (!base.isPour) return base.copy(espresso = method)
            return base.copy(pour = method, stages = recipe.method.stages.orEmpty().map {
                StageDraft(kind = if (it.kind == StageKind.POUR) "pour" else "action", fields = mapOf(
                    "atSeconds" to it.atSeconds.toString(), "label" to it.label, "instruction" to it.instruction,
                    "cumulativeWaterGrams" to (it.cumulativeWaterGrams?.toString() ?: "")))
            })
        }
    }
}
