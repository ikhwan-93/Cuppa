import { fail, issue, ok, type Result } from './errors';

const MAX_BYTES = 2 * 1024 * 1024;
const MAX_DEPTH = 12;

export interface StrictJsonOptions {
  maxBytes?: number;
  maxDepth?: number;
}

/**
 * Token-level strict reader. `JSON.parse` silently collapses duplicate keys and
 * accepts non-JSON literals in some runtimes, so framing is validated here
 * before the value is produced. See docs/02-DATA-SCHEMA.md §1.
 */
export function parseStrictJson(bytes: Uint8Array, options: StrictJsonOptions = {}): Result<unknown> {
  const maxBytes = options.maxBytes ?? MAX_BYTES;
  const maxDepth = options.maxDepth ?? MAX_DEPTH;

  if (bytes.byteLength > maxBytes) {
    return fail([issue('', 'too_large')]);
  }

  let text: string;
  try {
    // The default `ignoreBOM: false` strips a single leading BOM; a second one
    // survives in the output and is rejected by the scanner.
    text = new TextDecoder('utf-8', { fatal: true }).decode(bytes);
  } catch {
    return fail([issue('', 'invalid_json')]);
  }

  const scanner = new Scanner(text, maxDepth);
  if (!scanner.validate()) {
    return fail([issue('', 'invalid_json')]);
  }

  try {
    return ok(JSON.parse(text) as unknown);
  } catch {
    return fail([issue('', 'invalid_json')]);
  }
}

const WHITESPACE = new Set([' ', '\t', '\n', '\r']);
const SIMPLE_ESCAPES = new Set(['"', '\\', '/', 'b', 'f', 'n', 'r', 't']);

class Scanner {
  private index = 0;

  constructor(
    private readonly text: string,
    private readonly maxDepth: number,
  ) {}

  validate(): boolean {
    this.skipWhitespace();
    if (!this.value(1)) return false;
    this.skipWhitespace();
    return this.index === this.text.length;
  }

  private peek(): string | undefined {
    return this.text[this.index];
  }

  private skipWhitespace(): void {
    while (this.index < this.text.length) {
      const char = this.text[this.index];
      if (char === undefined || !WHITESPACE.has(char)) return;
      this.index += 1;
    }
  }

  private value(depth: number): boolean {
    const char = this.peek();
    if (char === undefined) return false;
    if (char === '{') return this.object(depth);
    if (char === '[') return this.array(depth);
    if (char === '"') return this.string() !== null;
    if (char === 't') return this.literal('true');
    if (char === 'f') return this.literal('false');
    if (char === 'n') return this.literal('null');
    return this.number();
  }

  private literal(word: string): boolean {
    if (this.text.startsWith(word, this.index)) {
      this.index += word.length;
      return true;
    }
    return false;
  }

  private object(depth: number): boolean {
    if (depth > this.maxDepth) return false;
    this.index += 1;
    this.skipWhitespace();
    if (this.peek() === '}') {
      this.index += 1;
      return true;
    }

    const keys = new Set<string>();
    for (;;) {
      this.skipWhitespace();
      if (this.peek() !== '"') return false;
      const key = this.string();
      if (key === null) return false;
      if (keys.has(key)) return false;
      keys.add(key);

      this.skipWhitespace();
      if (this.peek() !== ':') return false;
      this.index += 1;
      this.skipWhitespace();
      if (!this.value(depth + 1)) return false;

      this.skipWhitespace();
      const next = this.peek();
      if (next === ',') {
        this.index += 1;
        continue;
      }
      if (next === '}') {
        this.index += 1;
        return true;
      }
      return false;
    }
  }

  private array(depth: number): boolean {
    if (depth > this.maxDepth) return false;
    this.index += 1;
    this.skipWhitespace();
    if (this.peek() === ']') {
      this.index += 1;
      return true;
    }

    for (;;) {
      this.skipWhitespace();
      if (!this.value(depth + 1)) return false;
      this.skipWhitespace();
      const next = this.peek();
      if (next === ',') {
        this.index += 1;
        continue;
      }
      if (next === ']') {
        this.index += 1;
        return true;
      }
      return false;
    }
  }

  /** Reads a JSON string, returning its decoded value. */
  private string(): string | null {
    if (this.peek() !== '"') return null;
    this.index += 1;
    let decoded = '';

    for (;;) {
      const char = this.peek();
      if (char === undefined) return null;
      if (char === '"') {
        this.index += 1;
        return decoded;
      }
      if (char === '\\') {
        const escape = this.text[this.index + 1];
        if (escape === undefined) return null;
        if (escape === 'u') {
          const unit = this.readHex(this.index + 2);
          if (unit === null) return null;
          if (unit >= 0xd800 && unit <= 0xdbff) {
            const low = this.text.startsWith('\\u', this.index + 6) ? this.readHex(this.index + 8) : null;
            if (low === null || low < 0xdc00 || low > 0xdfff) return null;
            decoded += String.fromCharCode(unit, low);
            this.index += 12;
            continue;
          }
          if (unit >= 0xdc00 && unit <= 0xdfff) return null;
          decoded += String.fromCharCode(unit);
          this.index += 6;
          continue;
        }
        if (!SIMPLE_ESCAPES.has(escape)) return null;
        decoded += unescapeSimple(escape);
        this.index += 2;
        continue;
      }
      const code = char.charCodeAt(0);
      if (code < 0x20) return null;
      decoded += char;
      this.index += 1;
    }
  }

  private readHex(start: number): number | null {
    const hex = this.text.slice(start, start + 4);
    if (!/^[0-9a-fA-F]{4}$/.test(hex)) return null;
    return Number.parseInt(hex, 16);
  }

  private number(): boolean {
    const start = this.index;
    if (this.peek() === '-') this.index += 1;

    const first = this.peek();
    if (first === '0') {
      this.index += 1;
    } else if (first !== undefined && first >= '1' && first <= '9') {
      while (this.isDigit(this.peek())) this.index += 1;
    } else {
      return false;
    }

    if (this.peek() === '.') {
      this.index += 1;
      if (!this.isDigit(this.peek())) return false;
      while (this.isDigit(this.peek())) this.index += 1;
    }

    const exponent = this.peek();
    if (exponent === 'e' || exponent === 'E') {
      this.index += 1;
      const sign = this.peek();
      if (sign === '+' || sign === '-') this.index += 1;
      if (!this.isDigit(this.peek())) return false;
      while (this.isDigit(this.peek())) this.index += 1;
    }

    const after = this.peek();
    if (after !== undefined && /[A-Za-z_$]/.test(after)) return false;
    return this.index > start;
  }

  private isDigit(char: string | undefined): boolean {
    return char !== undefined && char >= '0' && char <= '9';
  }
}

function unescapeSimple(escape: string): string {
  switch (escape) {
    case 'b':
      return '\b';
    case 'f':
      return '\f';
    case 'n':
      return '\n';
    case 'r':
      return '\r';
    case 't':
      return '\t';
    default:
      return escape;
  }
}
