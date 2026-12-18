/**
 * Internal-arithmetic audit of the canonical catalog.
 *
 * Reads `shared/recipes.json` and never writes it. Every figure a provenance
 * note claims about its own recipe is checked against that recipe's own data:
 * ratios, temperatures, unit conversions, pour counts, equal pours, bloom
 * multiples and flow claims. Source fidelity is a human job and is not checked
 * here; see `docs/superpowers/reports/2026-12-07-recipe-fidelity.md`.
 *
 * A fast pour is a warning, never an error: Stumptown's Kalita guide prescribes
 * 9.3 g/s for its second pour and the catalog is faithful to it.
 *
 * Usage: node scripts/audit-recipes.mjs
 * Exits 1 when any error is found; warnings never fail the run.
 */
import { readFileSync } from 'node:fs';
import { fileURLToPath, pathToFileURL } from 'node:url';

const FLUID_OUNCE_ML = 29.5735;
const FAHRENHEIT_TOLERANCE_C = 0.6;
const FLUID_OUNCE_TOLERANCE_RATIO = 0.02;
const FLUID_OUNCE_TOLERANCE_FLOOR_ML = 1;
const RATIO_TOLERANCE = 0.05;
const BLOOM_TOLERANCE = 0.01;
const FLOW_WARNING_GRAMS_PER_SECOND = 8;
const NUMBER_WORDS = { two: 2, three: 3, four: 4, five: 5, six: 6, seven: 7, eight: 8, nine: 9, ten: 10 };
const DASH = '[-–—]';

/** @typedef {{id: string, check: string, message: string}} Finding */

function isObject(value) {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function numberOrNull(value) {
  return typeof value === 'number' && Number.isFinite(value) ? value : null;
}

function parseCount(token) {
  const lower = token.toLowerCase();
  if (lower in NUMBER_WORDS) return NUMBER_WORDS[lower];
  const parsed = Number(token);
  return Number.isFinite(parsed) ? parsed : null;
}

function round(value, digits) {
  const factor = 10 ** digits;
  return Math.round(value * factor) / factor;
}

function clock(seconds) {
  return `${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, '0')}`;
}

/**
 * Every match of `pattern` in `text`, with its span, so a later pass can skip
 * the text a earlier pass already claimed.
 *
 * @param {string} text
 * @param {RegExp} pattern
 * @returns {{start: number, end: number, groups: string[]}[]}
 */
function collect(text, pattern) {
  const flags = pattern.flags.includes('g') ? pattern.flags : `${pattern.flags}g`;
  const regex = new RegExp(pattern.source, flags);
  const matches = [];
  let match = regex.exec(text);
  while (match !== null) {
    matches.push({ start: match.index, end: match.index + match[0].length, groups: match.slice(1) });
    if (match[0].length === 0) regex.lastIndex += 1;
    match = regex.exec(text);
  }
  return matches;
}

/**
 * @param {string} text
 * @param {{start: number, end: number}[]} spans
 * @returns {string}
 */
function blank(text, spans) {
  let out = text;
  for (const span of [...spans].sort((a, b) => b.start - a.start)) {
    out = out.slice(0, span.start) + ' '.repeat(span.end - span.start) + out.slice(span.end);
  }
  return out;
}

/**
 * @param {string} id
 * @param {string} check
 * @param {string} message
 * @returns {Finding}
 */
function finding(id, check, message) {
  return { id, check, message };
}

/**
 * Clock spans that are timestamps rather than ratio claims: an `m:ss` span whose
 * value is one of the recipe's own stage times or its duration, and which is
 * introduced by a time word. A note may quote `50 g at 1:10` without the ratio
 * pass reading `1:10` as a brew ratio. Both signals are required, so a ratio
 * claim that merely happens to equal a stage time is still checked.
 *
 * @param {string} note
 * @param {Set<number>} seconds
 * @returns {{start: number, end: number}[]}
 */
function timestampSpans(note, seconds) {
  const spans = [];
  const regex = /\b(\d{1,2}):(\d{2})\b/g;
  let match = regex.exec(note);
  while (match !== null) {
    const value = Number(match[1]) * 60 + Number(match[2]);
    const before = note.slice(0, match.index);
    const introduced = /(?:at|after|until|from|around|about|finishing|finish(?:es|ed)?|starting|start)\s+$/i.test(before);
    if (Number(match[2]) <= 59 && seconds.has(value) && introduced) {
      spans.push({ start: match.index, end: match.index + match[0].length });
    }
    match = regex.exec(note);
  }
  return spans;
}

/**
 * @param {unknown} recipe
 * @returns {{errors: Finding[], warnings: Finding[]}}
 */
function auditRecipe(recipe) {
  /** @type {Finding[]} */
  const errors = [];
  /** @type {Finding[]} */
  const warnings = [];

  const id = isObject(recipe) && typeof recipe.id === 'string' ? recipe.id : '(unknown id)';
  const note =
    isObject(recipe) && isObject(recipe.provenance) && typeof recipe.provenance.note === 'string'
      ? recipe.provenance.note
      : '';
  const method = isObject(recipe) && isObject(recipe.method) ? recipe.method : {};
  const dose = isObject(recipe) ? numberOrNull(recipe.doseGrams) : null;
  const hotWater = numberOrNull(method.hotWaterGrams);
  const ice = numberOrNull(method.iceGrams);
  const duration = numberOrNull(method.durationSeconds);
  const temperatures = [numberOrNull(method.waterTempCelsius), numberOrNull(method.milkTempCelsius)].filter(
    (value) => value !== null,
  );
  const stages = Array.isArray(method.stages) ? method.stages : [];

  /** @type {{at: number, delta: number, seconds: number, rate: number}[]} */
  const pours = [];
  let previousCumulative = 0;
  for (let index = 0; index < stages.length; index += 1) {
    const stage = stages[index];
    if (!isObject(stage) || stage.kind !== 'pour') continue;
    const at = numberOrNull(stage.atSeconds);
    const cumulative = numberOrNull(stage.cumulativeWaterGrams);
    if (at === null || cumulative === null) continue;
    const next = stages[index + 1];
    const nextAt = isObject(next) ? numberOrNull(next.atSeconds) : null;
    const end = nextAt !== null ? nextAt : duration;
    const delta = cumulative - previousCumulative;
    previousCumulative = cumulative;
    if (end === null || end <= at || delta <= 0) continue;
    pours.push({ at, delta, seconds: end - at, rate: delta / (end - at) });
  }

  // Ratio claims: only a recipe that brews with water has a water ratio.
  if (dose !== null && dose > 0 && hotWater !== null) {
    const ratio = (hotWater + (ice ?? 0)) / dose;
    const ownTimes = new Set([duration, ...stages.map((stage) => (isObject(stage) ? numberOrNull(stage.atSeconds) : null))].filter((value) => value !== null));
    const ratioNote = blank(note, timestampSpans(note, ownTimes));
    const ranges = collect(ratioNote, new RegExp(`1\\s*:\\s*(\\d+(?:\\.\\d+)?)\\s*(?:${DASH}|to)\\s*1\\s*:\\s*(\\d+(?:\\.\\d+)?)`, 'gi'));
    for (const span of ranges) {
      const low = Number(span.groups[0]);
      const high = Number(span.groups[1]);
      if (ratio < low - RATIO_TOLERANCE || ratio > high + RATIO_TOLERANCE) {
        errors.push(finding(id, 'ratio', `note claims 1:${low}-1:${high} but the recipe brews 1:${round(ratio, 2)}`));
      }
    }
    const singles = collect(blank(ratioNote, ranges), /1\s*:\s*(\d+(?:\.\d+)?)/g);
    for (const span of singles) {
      const claimed = Number(span.groups[0]);
      if (Math.abs(ratio - claimed) > RATIO_TOLERANCE) {
        errors.push(finding(id, 'ratio', `note claims 1:${claimed} but the recipe brews 1:${round(ratio, 2)}`));
      }
    }
  }

  // Celsius claims: a note may only name a temperature the recipe actually uses.
  const celsiusRanges = collect(note, new RegExp(`(\\d+(?:\\.\\d+)?)\\s*${DASH}\\s*(\\d+(?:\\.\\d+)?)\\s*°C`, 'g'));
  for (const span of celsiusRanges) {
    const low = Number(span.groups[0]);
    const high = Number(span.groups[1]);
    if (!temperatures.some((value) => value >= low && value <= high)) {
      errors.push(finding(id, 'celsius', `note claims ${low}-${high} °C but the recipe uses ${temperatures.join(' or ')} °C`));
    }
  }
  const celsiusSingles = collect(blank(note, celsiusRanges), /(\d+(?:\.\d+)?)\s*°C/g);
  for (const span of celsiusSingles) {
    const claimed = Number(span.groups[0]);
    if (!temperatures.some((value) => Math.abs(value - claimed) < 1e-9)) {
      errors.push(finding(id, 'celsius', `note claims ${claimed} °C but the recipe uses ${temperatures.join(' or ')} °C`));
    }
  }

  // Fahrenheit conversions: only an explicit "N °F rounds to M °C" is arithmetic.
  const conversions = collect(
    note,
    /(\d+(?:\.\d+)?)\s*°F[^.]{0,24}?(?:\brounds\s+to\b|\bis\b|\bequals\b|=)\s*(\d+(?:\.\d+)?)\s*°C/gi,
  );
  for (const span of conversions) {
    const fahrenheit = Number(span.groups[0]);
    const celsius = Number(span.groups[1]);
    const converted = ((fahrenheit - 32) * 5) / 9;
    if (Math.abs(converted - celsius) > FAHRENHEIT_TOLERANCE_C) {
      errors.push(
        finding(id, 'fahrenheit', `note converts ${fahrenheit} °F to ${celsius} °C, which is ${round(converted, 1)} °C`),
      );
    }
  }

  // US fluid ounce claims: paired with the millilitre figure the note states for them.
  const ounceClaims = collect(
    note,
    /(\d+(?:\.\d+)?|two|three|four|five|six|seven|eight|nine|ten)\s+US\s+fl(?:uid)?\s+oz/gi,
  );
  const millilitreClaims = collect(note, /(\d+(?:\.\d+)?)\s*mL/gi);
  for (const claim of ounceClaims) {
    const ounces = parseCount(claim.groups[0] ?? '');
    if (ounces === null) continue;
    const following = millilitreClaims.find((entry) => entry.start >= claim.end);
    const candidate = following ?? millilitreClaims.filter((entry) => entry.end <= claim.start).pop();
    if (!candidate) continue;
    const stated = Number(candidate.groups[0]);
    const converted = ounces * FLUID_OUNCE_ML;
    const allowed = Math.max(FLUID_OUNCE_TOLERANCE_FLOOR_ML, converted * FLUID_OUNCE_TOLERANCE_RATIO);
    if (Math.abs(stated - converted) > allowed) {
      errors.push(
        finding(id, 'fluid-ounces', `note claims ${ounces} US fl oz (${round(converted, 1)} mL) but states ${stated} mL`),
      );
    }
  }

  // Pour-count claims.
  const countClaims = collect(note, /\b(\d+|two|three|four|five|six|seven|eight|nine|ten)\s+(?:equal\s+)?pours\b/gi);
  const pourStageCount = stages.filter((stage) => isObject(stage) && stage.kind === 'pour').length;
  if (pourStageCount > 0) {
    for (const claim of countClaims) {
      const claimed = parseCount(claim.groups[0] ?? '');
      if (claimed !== null && claimed !== pourStageCount) {
        errors.push(finding(id, 'pour-count', `note claims ${claimed} pours but the recipe has ${pourStageCount}`));
      }
    }
  }

  // Equal-pour claims.
  if (/\bequal\s+pours\b/i.test(note) && pours.length > 1) {
    const first = pours[0]?.delta;
    if (pours.some((entry) => Math.abs(entry.delta - first) > 1e-9)) {
      errors.push(finding(id, 'equal-pours', `note claims equal pours but they are ${pours.map((entry) => entry.delta).join(', ')} g`));
    }
  }

  // Bloom-multiple claims: the first pour against the dose.
  const bloomClaims = collect(note, /(\d+(?:\.\d+)?)\s*[×x]\s*bloom\b/gi);
  const firstPour = stages.find((stage) => isObject(stage) && stage.kind === 'pour');
  const bloomWater = isObject(firstPour) ? numberOrNull(firstPour.cumulativeWaterGrams) : null;
  if (dose !== null && dose > 0 && bloomWater !== null) {
    const multiple = bloomWater / dose;
    for (const claim of bloomClaims) {
      const claimed = Number(claim.groups[0]);
      if (Math.abs(multiple - claimed) > BLOOM_TOLERANCE) {
        errors.push(
          finding(
            id,
            'bloom-multiple',
            `note claims a ${claimed}× bloom but the first pour is ${bloomWater} g on a ${dose} g dose (${round(multiple, 2)}×)`,
          ),
        );
      }
    }
  }

  // Flow claims: the claimed range has to contain the recipe's fastest pour.
  const flowClaims = collect(
    note,
    new RegExp(`(\\d+(?:\\.\\d+)?)\\s*${DASH}\\s*(\\d+(?:\\.\\d+)?)\\s*g(?:\\s*/\\s*s|\\s+per\\s+second)`, 'gi'),
  );
  if (pours.length > 0) {
    const fastest = pours.reduce((a, b) => (b.rate > a.rate ? b : a));
    for (const claim of flowClaims) {
      const low = Number(claim.groups[0]);
      const high = Number(claim.groups[1]);
      if (fastest.rate < low - 1e-9 || fastest.rate > high + 1e-9) {
        errors.push(
          finding(id, 'flow-claim', `note claims ${low}-${high} g/s but the fastest pour needs ${round(fastest.rate, 2)} g/s`),
        );
      }
    }
  }

  // Flow-rate warnings: reported for a human, never a failure.
  for (const entry of pours) {
    if (entry.rate > FLOW_WARNING_GRAMS_PER_SECOND) {
      warnings.push(
        finding(
          id,
          'flow-rate',
          `pour at ${clock(entry.at)} needs ${round(entry.rate, 2)} g/s (${entry.delta} g in ${entry.seconds} s), above ${FLOW_WARNING_GRAMS_PER_SECOND} g/s`,
        ),
      );
    }
  }

  return { errors, warnings };
}

/**
 * @param {unknown} catalog
 * @returns {{errors: Finding[], warnings: Finding[]}}
 */
export function auditCatalog(catalog) {
  /** @type {Finding[]} */
  const errors = [];
  /** @type {Finding[]} */
  const warnings = [];
  const recipes = isObject(catalog) && Array.isArray(catalog.recipes) ? catalog.recipes : [];
  for (const recipe of recipes) {
    const result = auditRecipe(recipe);
    errors.push(...result.errors);
    warnings.push(...result.warnings);
  }
  return { errors, warnings };
}

const invokedDirectly = process.argv[1] !== undefined && import.meta.url === pathToFileURL(process.argv[1]).href;
if (invokedDirectly) {
  const catalogPath = fileURLToPath(new URL('../../shared/recipes.json', import.meta.url));
  const catalog = JSON.parse(readFileSync(catalogPath, 'utf8'));
  const { errors, warnings } = auditCatalog(catalog);
  for (const entry of warnings) process.stdout.write(`warning  ${entry.id}  ${entry.check}  ${entry.message}\n`);
  for (const entry of errors) process.stdout.write(`error    ${entry.id}  ${entry.check}  ${entry.message}\n`);
  process.stdout.write(`\n${errors.length} error(s), ${warnings.length} warning(s)\n`);
  process.exit(errors.length > 0 ? 1 : 0);
}
