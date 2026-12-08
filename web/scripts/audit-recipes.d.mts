export interface AuditFinding {
  id: string;
  check: string;
  message: string;
}

export interface AuditResult {
  errors: AuditFinding[];
  warnings: AuditFinding[];
}

/** Audits every figure a provenance note claims about its own recipe. */
export function auditCatalog(catalog: unknown): AuditResult;
