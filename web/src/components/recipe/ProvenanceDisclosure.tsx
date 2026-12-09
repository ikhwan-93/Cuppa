import type { ReactNode } from 'react';
import { PROVENANCE_LABEL } from '@/components/labels';
import type { Provenance } from '@/core/model';

export function ProvenanceDisclosure({ provenance }: { provenance: Provenance }): ReactNode {
  return (
    <section aria-labelledby="attribution-heading">
      <h2 id="attribution-heading" className="type-section">
        Attribution
      </h2>
      <details className="glass-card mt-4 p-4 sm:p-5 lg:p-6">
        <summary className="control-target flex cursor-pointer items-center gap-2 type-control text-secondaryInk">
          {PROVENANCE_LABEL[provenance.kind]}
        </summary>
        <p className="mt-4 text-secondaryInk">{provenance.note}</p>
        <ul className="mt-4 flex flex-col gap-3">
          {provenance.sources.map((source) => (
            <li key={source.url}>
              <a
                href={source.url}
                target="_blank"
                rel="noopener noreferrer"
                className="text-link text-ink underline decoration-accentInk underline-offset-2"
              >
                {source.title}
              </a>
              <span className="type-meta block text-mutedInk">{source.publisher}</span>
            </li>
          ))}
        </ul>
        <p className="type-meta mt-4 text-mutedInk">Source links open in a new tab.</p>
      </details>
    </section>
  );
}
