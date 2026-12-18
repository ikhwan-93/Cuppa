package com.cuppa.coffee.core.validation

import com.cuppa.coffee.core.model.Brewer
import com.cuppa.coffee.core.model.Backup
import com.cuppa.coffee.core.model.Category
import com.cuppa.coffee.core.model.CuppaJson
import com.cuppa.coffee.core.model.CuratedRecipe
import com.cuppa.coffee.core.model.CustomRecipe
import com.cuppa.coffee.core.model.Grind
import com.cuppa.coffee.core.model.IssueCode
import com.cuppa.coffee.core.model.MAX_CATALOG_ENTRIES
import com.cuppa.coffee.core.model.MAX_CUSTOM_RECIPES
import com.cuppa.coffee.core.model.MAX_FAVORITE_IDS
import com.cuppa.coffee.core.model.MethodWire
import com.cuppa.coffee.core.model.Provenance
import com.cuppa.coffee.core.model.ProvenanceKind
import com.cuppa.coffee.core.model.RELEASE_MAX_ENTRIES
import com.cuppa.coffee.core.model.RELEASE_MIN_ENTRIES
import com.cuppa.coffee.core.model.RecipeCatalog
import com.cuppa.coffee.core.model.RecipeWire
import com.cuppa.coffee.core.model.Result
import com.cuppa.coffee.core.model.Source
import com.cuppa.coffee.core.model.StageKind
import com.cuppa.coffee.core.model.StageWire
import com.cuppa.coffee.core.model.Temperature
import com.cuppa.coffee.core.model.fail
import com.cuppa.coffee.core.model.hasTenthsQuantum
import com.cuppa.coffee.core.model.ok
import com.cuppa.coffee.core.model.toTenths
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull

private val CATEGORY_TOKENS = listOf("espresso", "pour-over")
private val TEMPERATURE_TOKENS = listOf("hot", "iced")
private val BREWER_TOKENS = listOf("v60", "kalita-wave", "chemex", "other")
private val GRIND_TOKENS = listOf("fine", "medium-fine", "medium", "medium-coarse", "coarse")
private val PROVENANCE_KIND_TOKENS = listOf("published-baseline", "adaptation", "house")
private val STAGE_KIND_TOKENS = listOf("pour", "action")

private val RECIPE_REQUIRED = listOf(
    "id",
    "title",
    "summary",
    "category",
    "temperature",
    "doseGrams",
    "method",
    "preparation",
    "assembly",
)

private val POUR_OVER_REQUIRED = listOf(
    "brewer",
    "hotWaterGrams",
    "waterTempCelsius",
    "grind",
    "durationSeconds",
    "stages",
)

private val ESPRESSO_REQUIRED = listOf("yieldGrams", "waterTempCelsius", "shotTargetSeconds")
private val ESPRESSO_OPTIONAL = listOf(
    "milkMl",
    "milkTempCelsius",
    "iceGrams",
    "condensedMilkGrams",
    "tonicMl",
    "dilutionWaterMl",
    // Flavourings: espresso only, allowed hot or iced, scaled with the dose.
    "cocoaGrams",
    "sugarGrams",
    "syrupMl",
    "caramelMl",
)

private val ACTION_STAGE_KEYS = listOf("atSeconds", "kind", "label", "instruction")
private val POUR_STAGE_KEYS = listOf("atSeconds", "kind", "label", "instruction", "cumulativeWaterGrams")

private fun join(base: String, segment: Any): String = "$base/$segment"

private fun checkKeys(
    value: JsonObject,
    base: String,
    required: List<String>,
    optional: List<String>,
    collector: Collector,
) {
    value.keys.forEach { key ->
        if (key !in required && key !in optional) {
            collector.add(join(base, key), IssueCode.INVALID_FIELD)
        }
    }
    required.forEach { key ->
        if (!value.containsKey(key)) {
            collector.add(join(base, key), IssueCode.REQUIRED)
        }
    }
}

private fun checkText(
    value: JsonElement?,
    path: String,
    min: Int,
    max: Int,
    collector: Collector,
): String? {
    val primitive = value as? JsonPrimitive
    if (primitive == null || !primitive.isString) {
        collector.add(path, IssueCode.INVALID_FIELD)
        return null
    }
    val normalized = normalizeText(primitive.content)
    if (hasControlCharacter(normalized)) {
        collector.add(path, IssueCode.INVALID_FIELD)
        return null
    }
    val length = scalarLength(normalized)
    if (length < min) {
        collector.add(path, if (min <= 1) IssueCode.REQUIRED else IssueCode.OUT_OF_RANGE)
        return null
    }
    if (length > max) {
        collector.add(path, IssueCode.OUT_OF_RANGE)
        return null
    }
    return normalized
}

private fun checkTextList(
    value: JsonElement?,
    path: String,
    minItems: Int,
    maxItems: Int,
    itemMin: Int,
    itemMax: Int,
    collector: Collector,
): List<String>? {
    val array = value as? JsonArray
    if (array == null) {
        collector.add(path, IssueCode.INVALID_FIELD)
        return null
    }
    if (array.size < minItems || array.size > maxItems) {
        collector.add(path, IssueCode.OUT_OF_RANGE)
        return null
    }
    val items = mutableListOf<String>()
    var valid = true
    array.forEachIndexed { index, item ->
        val text = checkText(item, join(path, index), itemMin, itemMax, collector)
        if (text == null) {
            valid = false
        } else {
            items.add(text)
        }
    }
    return if (valid) items else null
}

/** A JSON number, never a quoted string that merely looks like one. */
private fun JsonElement?.numberOrNull(): Double? {
    val primitive = this as? JsonPrimitive ?: return null
    if (primitive.isString) return null
    return primitive.doubleOrNull
}

private fun checkQuantity(
    value: JsonElement?,
    path: String,
    min: Double,
    max: Double,
    collector: Collector,
): Double? {
    val number = value.numberOrNull()
    if (number == null || !number.isFinite()) {
        collector.add(path, IssueCode.INVALID_FIELD)
        return null
    }
    if (!hasTenthsQuantum(number)) {
        collector.add(path, IssueCode.INVALID_FIELD)
        return null
    }
    if (number < min || number > max) {
        collector.add(path, IssueCode.OUT_OF_RANGE)
        return null
    }
    return number
}

private fun checkInteger(
    value: JsonElement?,
    path: String,
    min: Int,
    max: Int,
    collector: Collector,
): Int? {
    val number = value.numberOrNull()
    if (number == null || !number.isFinite() || number % 1.0 != 0.0) {
        collector.add(path, IssueCode.INVALID_FIELD)
        return null
    }
    if (number < min || number > max) {
        collector.add(path, IssueCode.OUT_OF_RANGE)
        return null
    }
    return number.toInt()
}

private fun checkEnum(
    value: JsonElement?,
    path: String,
    allowed: List<String>,
    collector: Collector,
): String? {
    val primitive = value as? JsonPrimitive
    if (primitive == null || !primitive.isString || primitive.content !in allowed) {
        collector.add(path, IssueCode.INVALID_FIELD)
        return null
    }
    return primitive.content
}

private fun categoryOf(token: String): Category =
    if (token == "espresso") Category.ESPRESSO else Category.POUR_OVER

private fun temperatureOf(token: String): Temperature =
    if (token == "hot") Temperature.HOT else Temperature.ICED

private fun brewerOf(token: String): Brewer = when (token) {
    "v60" -> Brewer.V60
    "kalita-wave" -> Brewer.KALITA_WAVE
    "chemex" -> Brewer.CHEMEX
    else -> Brewer.OTHER
}

private fun grindOf(token: String): Grind = when (token) {
    "fine" -> Grind.FINE
    "medium-fine" -> Grind.MEDIUM_FINE
    "medium" -> Grind.MEDIUM
    "medium-coarse" -> Grind.MEDIUM_COARSE
    else -> Grind.COARSE
}

private fun provenanceKindOf(token: String): ProvenanceKind = when (token) {
    "published-baseline" -> ProvenanceKind.PUBLISHED_BASELINE
    "adaptation" -> ProvenanceKind.ADAPTATION
    else -> ProvenanceKind.HOUSE
}

internal fun validateProvenance(
    value: JsonElement?,
    path: String,
    collector: Collector,
): Provenance? {
    val obj = value as? JsonObject
    if (obj == null) {
        collector.add(path, IssueCode.INVALID_FIELD)
        return null
    }
    checkKeys(obj, path, listOf("kind", "note", "sources"), emptyList(), collector)

    val kind = checkEnum(obj["kind"], join(path, "kind"), PROVENANCE_KIND_TOKENS, collector)
    val note = checkText(obj["note"], join(path, "note"), 1, 600, collector)

    var sources: List<Source>? = null
    val sourcesPath = join(path, "sources")
    val array = obj["sources"] as? JsonArray
    if (array == null) {
        collector.add(sourcesPath, IssueCode.INVALID_FIELD)
    } else if (array.size < 1 || array.size > 6) {
        collector.add(sourcesPath, IssueCode.OUT_OF_RANGE)
    } else {
        val collected = mutableListOf<Source>()
        var valid = true
        array.forEachIndexed { index, raw ->
            val sourcePath = join(sourcesPath, index)
            val rawObj = raw as? JsonObject
            if (rawObj == null) {
                collector.add(sourcePath, IssueCode.INVALID_FIELD)
                valid = false
                return@forEachIndexed
            }
            checkKeys(rawObj, sourcePath, listOf("title", "publisher", "url"), emptyList(), collector)
            val title = checkText(rawObj["title"], join(sourcePath, "title"), 1, 130, collector)
            val publisher = checkText(rawObj["publisher"], join(sourcePath, "publisher"), 1, 100, collector)
            val url = checkText(rawObj["url"], join(sourcePath, "url"), 1, 2048, collector)
            if (url != null && !isValidSourceUrl(url)) {
                collector.add(join(sourcePath, "url"), IssueCode.INVALID_FIELD)
                valid = false
                return@forEachIndexed
            }
            if (title == null || publisher == null || url == null) {
                valid = false
                return@forEachIndexed
            }
            collected.add(Source(title, publisher, url))
        }
        sources = if (valid) collected else null
    }

    if (kind == null || note == null || sources == null) return null
    return Provenance(provenanceKindOf(kind), note, sources)
}

internal fun validateStages(
    value: JsonElement?,
    path: String,
    durationSeconds: Int,
    hotWaterGrams: Double,
    collector: Collector,
): List<StageWire>? {
    val array = value as? JsonArray
    if (array == null) {
        collector.add(path, IssueCode.INVALID_FIELD)
        return null
    }
    if (array.size < 1 || array.size > 20) {
        collector.add(path, IssueCode.OUT_OF_RANGE)
        return null
    }

    val hotWaterTenths = toTenths(hotWaterGrams)
    val stages = mutableListOf<StageWire>()
    var previousSeconds = -1
    var previousPourTenths = 0
    var lastPourIndex = -1
    var lastPourTenths = -1
    var valid = true

    array.forEachIndexed { index, raw ->
        val stagePath = join(path, index)
        val obj = raw as? JsonObject
        if (obj == null) {
            collector.add(stagePath, IssueCode.INVALID_FIELD)
            valid = false
            return@forEachIndexed
        }

        val kind = checkEnum(obj["kind"], join(stagePath, "kind"), STAGE_KIND_TOKENS, collector)
        checkKeys(
            obj,
            stagePath,
            if (kind == "action") ACTION_STAGE_KEYS else POUR_STAGE_KEYS,
            emptyList(),
            collector,
        )

        val atSeconds = checkInteger(obj["atSeconds"], join(stagePath, "atSeconds"), 0, 1800, collector)
        val label = checkText(obj["label"], join(stagePath, "label"), 1, 48, collector)
        val instruction = checkText(obj["instruction"], join(stagePath, "instruction"), 1, 280, collector)

        if (atSeconds != null) {
            if (atSeconds >= durationSeconds) {
                collector.add(join(stagePath, "atSeconds"), IssueCode.SCHEDULE_INVALID)
                valid = false
            } else if (atSeconds <= previousSeconds) {
                collector.add(join(stagePath, "atSeconds"), IssueCode.SCHEDULE_INVALID)
                valid = false
            } else {
                previousSeconds = atSeconds
            }
        }

        if (kind == "action") {
            if (obj.containsKey("cumulativeWaterGrams")) {
                collector.add(join(stagePath, "cumulativeWaterGrams"), IssueCode.INVALID_FIELD)
                valid = false
                return@forEachIndexed
            }
            if (atSeconds == null || label == null || instruction == null) {
                valid = false
                return@forEachIndexed
            }
            stages.add(StageWire(atSeconds, StageKind.ACTION, label, instruction, null))
            return@forEachIndexed
        }

        if (kind == null) {
            valid = false
            return@forEachIndexed
        }

        val cumulativePath = join(stagePath, "cumulativeWaterGrams")
        if (!obj.containsKey("cumulativeWaterGrams")) {
            collector.add(cumulativePath, IssueCode.REQUIRED)
            valid = false
            return@forEachIndexed
        }
        val cumulative = checkQuantity(obj["cumulativeWaterGrams"], cumulativePath, 0.1, 2000.0, collector)
        if (cumulative == null || atSeconds == null || label == null || instruction == null) {
            valid = false
            return@forEachIndexed
        }
        val cumulativeTenths = toTenths(cumulative)
        if (cumulativeTenths <= previousPourTenths) {
            collector.add(cumulativePath, IssueCode.SCHEDULE_INVALID)
            valid = false
            return@forEachIndexed
        }
        if (cumulativeTenths > hotWaterTenths) {
            collector.add(cumulativePath, IssueCode.OUT_OF_RANGE)
            valid = false
            return@forEachIndexed
        }
        previousPourTenths = cumulativeTenths
        lastPourIndex = index
        lastPourTenths = cumulativeTenths
        stages.add(StageWire(atSeconds, StageKind.POUR, label, instruction, cumulative))
    }

    if (!valid) return null

    val first = stages.firstOrNull()
    if (first == null || first.kind != StageKind.POUR) {
        collector.add(join(path, 0), IssueCode.SCHEDULE_INVALID)
        return null
    }
    if (first.atSeconds != 0) {
        collector.add("$path/0/atSeconds", IssueCode.SCHEDULE_INVALID)
        return null
    }
    if (lastPourIndex < 0 || lastPourTenths != hotWaterTenths) {
        val target = if (lastPourIndex >= 0) lastPourIndex else 0
        collector.add(join(join(path, target), "cumulativeWaterGrams"), IssueCode.SCHEDULE_INVALID)
        return null
    }

    return stages
}

internal fun validatePourOverMethod(
    value: JsonElement?,
    path: String,
    temperature: Temperature,
    collector: Collector,
): MethodWire? {
    val obj = value as? JsonObject
    if (obj == null) {
        collector.add(path, IssueCode.INVALID_FIELD)
        return null
    }
    checkKeys(obj, path, POUR_OVER_REQUIRED, listOf("iceGrams"), collector)

    val brewer = checkEnum(obj["brewer"], join(path, "brewer"), BREWER_TOKENS, collector)
    val grind = checkEnum(obj["grind"], join(path, "grind"), GRIND_TOKENS, collector)
    val hotWaterGrams = checkQuantity(obj["hotWaterGrams"], join(path, "hotWaterGrams"), 10.0, 2000.0, collector)
    val waterTempCelsius =
        checkInteger(obj["waterTempCelsius"], join(path, "waterTempCelsius"), 75, 100, collector)
    val durationSeconds =
        checkInteger(obj["durationSeconds"], join(path, "durationSeconds"), 15, 1800, collector)

    var iceGrams: Double? = null
    val icePath = join(path, "iceGrams")
    if (temperature == Temperature.ICED) {
        if (!obj.containsKey("iceGrams")) {
            collector.add(icePath, IssueCode.REQUIRED)
        } else {
            iceGrams = checkQuantity(obj["iceGrams"], icePath, 1.0, 1500.0, collector)
        }
    } else if (obj.containsKey("iceGrams")) {
        collector.add(icePath, IssueCode.INVALID_FIELD)
    }

    val stages = if (hotWaterGrams != null && durationSeconds != null) {
        validateStages(obj["stages"], join(path, "stages"), durationSeconds, hotWaterGrams, collector)
    } else {
        collector.add(join(path, "stages"), IssueCode.INVALID_FIELD)
        null
    }

    if (brewer == null || grind == null || hotWaterGrams == null || waterTempCelsius == null) return null
    if (durationSeconds == null || stages == null) return null

    return MethodWire(
        waterTempCelsius = waterTempCelsius,
        brewer = brewerOf(brewer),
        hotWaterGrams = hotWaterGrams,
        iceGrams = iceGrams,
        grind = grindOf(grind),
        durationSeconds = durationSeconds,
        stages = stages,
    )
}

internal fun validateEspressoMethod(
    value: JsonElement?,
    path: String,
    temperature: Temperature,
    collector: Collector,
): MethodWire? {
    val obj = value as? JsonObject
    if (obj == null) {
        collector.add(path, IssueCode.INVALID_FIELD)
        return null
    }
    checkKeys(obj, path, ESPRESSO_REQUIRED, ESPRESSO_OPTIONAL, collector)

    val yieldGrams = checkQuantity(obj["yieldGrams"], join(path, "yieldGrams"), 5.0, 150.0, collector)
    val waterTempCelsius =
        checkInteger(obj["waterTempCelsius"], join(path, "waterTempCelsius"), 80, 100, collector)
    val shotTargetSeconds =
        checkInteger(obj["shotTargetSeconds"], join(path, "shotTargetSeconds"), 5, 120, collector)

    var milkMl: Double? = null
    if (obj.containsKey("milkMl")) {
        milkMl = checkQuantity(obj["milkMl"], join(path, "milkMl"), 1.0, 600.0, collector)
    }

    var milkTempCelsius: Int? = null
    val milkTempPath = join(path, "milkTempCelsius")
    if (obj.containsKey("milkTempCelsius")) {
        if (milkMl == null || temperature != Temperature.HOT) {
            collector.add(milkTempPath, IssueCode.INVALID_FIELD)
        } else {
            milkTempCelsius = checkInteger(obj["milkTempCelsius"], milkTempPath, 40, 75, collector)
        }
    }

    var iceGrams: Double? = null
    val icePath = join(path, "iceGrams")
    if (temperature == Temperature.ICED) {
        if (!obj.containsKey("iceGrams")) {
            collector.add(icePath, IssueCode.REQUIRED)
        } else {
            iceGrams = checkQuantity(obj["iceGrams"], icePath, 1.0, 500.0, collector)
        }
    } else if (obj.containsKey("iceGrams")) {
        collector.add(icePath, IssueCode.INVALID_FIELD)
    }

    var condensedMilkGrams: Double? = null
    if (obj.containsKey("condensedMilkGrams")) {
        condensedMilkGrams =
            checkQuantity(obj["condensedMilkGrams"], join(path, "condensedMilkGrams"), 1.0, 200.0, collector)
    }

    var tonicMl: Double? = null
    val tonicPath = join(path, "tonicMl")
    if (obj.containsKey("tonicMl")) {
        if (temperature != Temperature.ICED) {
            collector.add(tonicPath, IssueCode.INVALID_FIELD)
        } else {
            tonicMl = checkQuantity(obj["tonicMl"], tonicPath, 1.0, 600.0, collector)
        }
    }

    var dilutionWaterMl: Double? = null
    if (obj.containsKey("dilutionWaterMl")) {
        dilutionWaterMl =
            checkQuantity(obj["dilutionWaterMl"], join(path, "dilutionWaterMl"), 1.0, 600.0, collector)
    }

    // Flavourings. No temperature coupling: a hot caramel macchiato is as
    // legitimate as an iced one, so unlike tonic these are allowed either way.
    var cocoaGrams: Double? = null
    if (obj.containsKey("cocoaGrams")) {
        cocoaGrams = checkQuantity(obj["cocoaGrams"], join(path, "cocoaGrams"), 1.0, 200.0, collector)
    }
    var sugarGrams: Double? = null
    if (obj.containsKey("sugarGrams")) {
        sugarGrams = checkQuantity(obj["sugarGrams"], join(path, "sugarGrams"), 1.0, 200.0, collector)
    }
    var syrupMl: Double? = null
    if (obj.containsKey("syrupMl")) {
        syrupMl = checkQuantity(obj["syrupMl"], join(path, "syrupMl"), 1.0, 600.0, collector)
    }
    var caramelMl: Double? = null
    if (obj.containsKey("caramelMl")) {
        caramelMl = checkQuantity(obj["caramelMl"], join(path, "caramelMl"), 1.0, 600.0, collector)
    }

    if (yieldGrams == null || waterTempCelsius == null || shotTargetSeconds == null) return null

    return MethodWire(
        waterTempCelsius = waterTempCelsius,
        yieldGrams = yieldGrams,
        shotTargetSeconds = shotTargetSeconds,
        milkMl = milkMl,
        milkTempCelsius = milkTempCelsius,
        iceGrams = iceGrams,
        condensedMilkGrams = condensedMilkGrams,
        tonicMl = tonicMl,
        dilutionWaterMl = dilutionWaterMl,
        cocoaGrams = cocoaGrams,
        sugarGrams = sugarGrams,
        syrupMl = syrupMl,
        caramelMl = caramelMl,
    )
}

private data class RecipeParts(
    val id: String,
    val title: String,
    val summary: String,
    val category: Category,
    val temperature: Temperature,
    val doseGrams: Double,
    val method: MethodWire,
    val preparation: List<String>,
    val assembly: List<String>,
)

private fun validateRecipeShape(
    input: JsonElement,
    base: String,
    custom: Boolean,
    collector: Collector,
): RecipeParts? {
    val obj = input as? JsonObject
    if (obj == null) {
        collector.add(base, IssueCode.INVALID_FIELD)
        return null
    }

    val required = if (custom) {
        RECIPE_REQUIRED + listOf("createdAt", "updatedAt")
    } else {
        RECIPE_REQUIRED + listOf("provenance")
    }
    checkKeys(obj, base, required, emptyList(), collector)

    val idPath = join(base, "id")
    val idPrimitive = obj["id"] as? JsonPrimitive
    // Web parity: a string id that fails its pattern is reported but still
    // carried, so a caller sees every issue; the caller refuses on `!ok`.
    val id = if (idPrimitive == null || !idPrimitive.isString) {
        collector.add(idPath, IssueCode.INVALID_FIELD)
        null
    } else {
        val candidate = idPrimitive.content
        val patternOk = if (custom) isCustomId(candidate) else isCuratedId(candidate)
        if (!patternOk) collector.add(idPath, IssueCode.INVALID_FIELD)
        candidate
    }

    val title = checkText(obj["title"], join(base, "title"), 1, 80, collector)
    val summary = checkText(obj["summary"], join(base, "summary"), 1, 180, collector)
    val categoryToken = checkEnum(obj["category"], join(base, "category"), CATEGORY_TOKENS, collector)
    val temperatureToken =
        checkEnum(obj["temperature"], join(base, "temperature"), TEMPERATURE_TOKENS, collector)
    val preparation =
        checkTextList(obj["preparation"], join(base, "preparation"), 1, 12, 1, 280, collector)
    val assembly = checkTextList(obj["assembly"], join(base, "assembly"), 1, 12, 1, 280, collector)

    val dosePath = join(base, "doseGrams")
    val doseGrams = if (categoryToken != null) {
        val max = if (categoryToken == "espresso") 30.0 else 100.0
        checkQuantity(obj["doseGrams"], dosePath, 5.0, max, collector)
    } else {
        checkQuantity(obj["doseGrams"], dosePath, 5.0, 100.0, collector)
    }

    var method: MethodWire? = null
    if (categoryToken != null && temperatureToken != null) {
        val methodPath = join(base, "method")
        method = if (categoryToken == "pour-over") {
            validatePourOverMethod(obj["method"], methodPath, temperatureOf(temperatureToken), collector)
        } else {
            validateEspressoMethod(obj["method"], methodPath, temperatureOf(temperatureToken), collector)
        }
    }

    if (id == null || title == null || summary == null || categoryToken == null ||
        temperatureToken == null || doseGrams == null || method == null ||
        preparation == null || assembly == null
    ) {
        return null
    }

    return RecipeParts(
        id = id,
        title = title,
        summary = summary,
        category = categoryOf(categoryToken),
        temperature = temperatureOf(temperatureToken),
        doseGrams = doseGrams,
        method = method,
        preparation = preparation,
        assembly = assembly,
    )
}

private fun validateTimestamps(
    obj: JsonObject,
    base: String,
    collector: Collector,
): Pair<String, String>? {
    val createdPath = join(base, "createdAt")
    val updatedPath = join(base, "updatedAt")
    val createdPrimitive = obj["createdAt"] as? JsonPrimitive
    val updatedPrimitive = obj["updatedAt"] as? JsonPrimitive
    val createdAt = createdPrimitive?.takeIf { it.isString }?.content
    val updatedAt = updatedPrimitive?.takeIf { it.isString }?.content

    var valid = true
    if (createdAt == null || !isCanonicalTimestamp(createdAt)) {
        collector.add(createdPath, IssueCode.INVALID_FIELD)
        valid = false
    }
    if (updatedAt == null || !isCanonicalTimestamp(updatedAt)) {
        collector.add(updatedPath, IssueCode.INVALID_FIELD)
        valid = false
    }
    if (!valid) return null
    if (createdAt!! > updatedAt!!) {
        collector.add(updatedPath, IssueCode.INVALID_FIELD)
        return null
    }
    return createdAt to updatedAt
}

/**
 * Validates a curated record at [base]. Issues go to [collector]; the return
 * value is null when any field the record needs is invalid.
 */
fun validateCuratedRecipe(
    input: JsonElement,
    base: String,
    collector: Collector,
): CuratedRecipe? {
    val parts = validateRecipeShape(input, base, custom = false, collector)
    val provenance = validateProvenance(
        (input as? JsonObject)?.get("provenance"),
        join(base, "provenance"),
        collector,
    )
    if (parts == null || provenance == null) return null
    return CuratedRecipe(
        RecipeWire(
            id = parts.id,
            title = parts.title,
            summary = parts.summary,
            category = parts.category,
            temperature = parts.temperature,
            doseGrams = parts.doseGrams,
            method = parts.method,
            preparation = parts.preparation,
            assembly = parts.assembly,
            provenance = provenance,
        ),
    )
}

/** Validates a custom record at [base]; the caller decides on `collector.ok`. */
internal fun validateCustomRecipeShape(
    input: JsonElement,
    base: String,
    collector: Collector,
): CustomRecipe? {
    val parts = validateRecipeShape(input, base, custom = true, collector)
    val timestamps = (input as? JsonObject)?.let { validateTimestamps(it, base, collector) }
    if (parts == null || timestamps == null) return null
    return CustomRecipe(
        RecipeWire(
            id = parts.id,
            title = parts.title,
            summary = parts.summary,
            category = parts.category,
            temperature = parts.temperature,
            doseGrams = parts.doseGrams,
            method = parts.method,
            preparation = parts.preparation,
            assembly = parts.assembly,
            createdAt = timestamps.first,
            updatedAt = timestamps.second,
        ),
    )
}

/** Validates a custom record at the document root. */
fun validateCustomRecipe(input: JsonElement): Result<CustomRecipe> {
    val collector = Collector()
    val recipe = validateCustomRecipeShape(input, "", collector)
    // The method validators report a cross-field violation and still return a
    // value, so the collector decides — exactly as the web validator does.
    if (recipe == null || !collector.ok) return fail(collector.issues)
    return ok(recipe)
}

data class CatalogOptions(val release: Boolean = false)

/**
 * `schemaVersion` must be an integer; a present-but-wrong value is
 * `INVALID_FIELD` and an absent one is left to `checkKeys` as `REQUIRED`.
 */
private fun checkSchemaVersion(obj: JsonObject, collector: Collector) {
    val number = obj["schemaVersion"].numberOrNull()
    if (number == null || !number.isFinite() || number % 1.0 != 0.0) {
        if (obj.containsKey("schemaVersion")) {
            collector.add("/schemaVersion", IssueCode.INVALID_FIELD)
        }
    } else if (number != 1.0) {
        collector.add("/schemaVersion", IssueCode.UNSUPPORTED_VERSION)
    }
}

fun validateCatalog(
    input: JsonElement,
    options: CatalogOptions = CatalogOptions(),
): Result<RecipeCatalog> {
    val collector = Collector()
    val obj = input as? JsonObject
    if (obj == null) {
        collector.add("", IssueCode.INVALID_FIELD)
        return fail(collector.issues)
    }
    checkKeys(obj, "", listOf("schemaVersion", "recipes"), emptyList(), collector)
    checkSchemaVersion(obj, collector)

    val recipes = mutableListOf<RecipeWire>()
    val array = obj["recipes"] as? JsonArray
    if (array == null) {
        if (obj.containsKey("recipes")) {
            collector.add("/recipes", IssueCode.INVALID_FIELD)
        }
    } else {
        if (array.size < 1 || array.size > MAX_CATALOG_ENTRIES) {
            collector.add("/recipes", IssueCode.LIMIT_EXCEEDED)
        }
        if (options.release &&
            (array.size < RELEASE_MIN_ENTRIES || array.size > RELEASE_MAX_ENTRIES)
        ) {
            collector.add("/recipes", IssueCode.LIMIT_EXCEEDED)
        }
        val seen = HashSet<String>()
        array.forEachIndexed { index, raw ->
            val path = join("/recipes", index)
            val recipe = validateCuratedRecipe(raw, path, collector) ?: return@forEachIndexed
            if (!seen.add(recipe.wire.id)) {
                collector.add(join(path, "id"), IssueCode.DUPLICATE_ID)
                return@forEachIndexed
            }
            recipes.add(recipe.wire)
        }
    }

    if (!collector.ok) return fail(collector.issues)
    return ok(RecipeCatalog(schemaVersion = 1, recipes = recipes))
}

fun validateBackup(input: JsonElement): Result<Backup> {
    val collector = Collector()
    val obj = input as? JsonObject
    if (obj == null) {
        collector.add("", IssueCode.INVALID_FIELD)
        return fail(collector.issues)
    }
    checkKeys(
        obj,
        "",
        listOf("format", "schemaVersion", "exportedAt", "recipes", "favoriteIds"),
        emptyList(),
        collector,
    )

    val formatPrimitive = obj["format"] as? JsonPrimitive
    if (formatPrimitive == null || !formatPrimitive.isString || formatPrimitive.content != "cuppa-backup") {
        if (obj.containsKey("format")) {
            collector.add("/format", IssueCode.INVALID_FIELD)
        }
    }

    checkSchemaVersion(obj, collector)

    // An absent `exportedAt` is already `REQUIRED` from `checkKeys`; adding a
    // second `INVALID_FIELD` here would break the fixture's expectation.
    val exportedPrimitive = obj["exportedAt"] as? JsonPrimitive
    val exportedAt = exportedPrimitive?.takeIf { it.isString }?.content
    if (exportedAt == null || !isCanonicalTimestamp(exportedAt)) {
        if (obj.containsKey("exportedAt")) {
            collector.add("/exportedAt", IssueCode.INVALID_FIELD)
        }
    }

    val recipes = mutableListOf<RecipeWire>()
    val recipesArray = obj["recipes"] as? JsonArray
    if (recipesArray == null) {
        if (obj.containsKey("recipes")) {
            collector.add("/recipes", IssueCode.INVALID_FIELD)
        }
    } else {
        if (recipesArray.size > MAX_CUSTOM_RECIPES) {
            collector.add("/recipes", IssueCode.LIMIT_EXCEEDED)
        }
        val seen = HashSet<String>()
        recipesArray.forEachIndexed { index, raw ->
            val path = join("/recipes", index)
            val recipe = validateCustomRecipeShape(raw, path, collector) ?: return@forEachIndexed
            if (!seen.add(recipe.wire.id)) {
                collector.add(join(path, "id"), IssueCode.DUPLICATE_ID)
                return@forEachIndexed
            }
            recipes.add(recipe.wire)
        }
    }

    val favoriteIds = mutableListOf<String>()
    val favoritesArray = obj["favoriteIds"] as? JsonArray
    if (favoritesArray == null) {
        if (obj.containsKey("favoriteIds")) {
            collector.add("/favoriteIds", IssueCode.INVALID_FIELD)
        }
    } else {
        if (favoritesArray.size > MAX_FAVORITE_IDS) {
            collector.add("/favoriteIds", IssueCode.LIMIT_EXCEEDED)
        }
        val seen = HashSet<String>()
        favoritesArray.forEachIndexed { index, raw ->
            val path = join("/favoriteIds", index)
            val primitive = raw as? JsonPrimitive
            val id = primitive?.takeIf { it.isString }?.content
            if (id == null || (!isCuratedId(id) && !isCustomId(id))) {
                collector.add(path, IssueCode.INVALID_FIELD)
                return@forEachIndexed
            }
            if (!seen.add(id)) {
                collector.add(path, IssueCode.INVALID_FIELD)
                return@forEachIndexed
            }
            favoriteIds.add(id)
        }
    }

    if (!collector.ok) return fail(collector.issues)
    return ok(
        Backup(
            format = "cuppa-backup",
            schemaVersion = 1,
            exportedAt = checkNotNull(exportedAt),
            recipes = recipes,
            favoriteIds = favoriteIds,
        ),
    )
}

/** Framing plus full validation for an imported backup file. */
fun parseImportBytes(bytes: ByteArray): Result<Backup> =
    when (val parsed = parseStrictJson(bytes)) {
        is Result.Fail -> parsed
        is Result.Ok -> validateBackup(parsed.value)
    }

/** Kept next to the validators so a later plan cannot import a different JSON instance. */
internal val validatorJson = CuppaJson
