/**
 * Stable issue codes and JSON Pointer paths. Core modules never leak raw JSON,
 * URLs or exceptions; the UI maps codes to localized copy.
 */

export type IssueCode =
  | 'invalid_json'
  | 'too_large'
  | 'unsupported_version'
  | 'invalid_field'
  | 'required'
  | 'out_of_range'
  | 'duplicate_id'
  | 'schedule_invalid'
  | 'limit_exceeded'
  | 'storage_failed';

export interface Issue {
  /** JSON Pointer, e.g. `/method/stages/2/atSeconds`. */
  path: string;
  code: IssueCode;
}

export type Result<T> = { ok: true; value: T } | { ok: false; issues: Issue[] };

export function ok<T>(value: T): Result<T> {
  return { ok: true, value };
}

export function fail<T>(issues: Issue[]): Result<T> {
  return { ok: false, issues };
}

export function issue(path: string, code: IssueCode): Issue {
  return { path, code };
}

export function firstIssue(issues: Issue[]): Issue | undefined {
  return issues[0];
}
