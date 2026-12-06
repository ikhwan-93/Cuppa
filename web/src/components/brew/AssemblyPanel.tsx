import type { ReactNode } from 'react';

export function AssemblyPanel({ items }: { items: readonly string[] }): ReactNode {
  return (
    <section aria-labelledby="brew-assembly-heading">
      <h2 id="brew-assembly-heading" className="type-section">
        Assembly
      </h2>
      <ol className="mt-4 flex flex-col gap-3">
        {items.map((item, index) => (
          <li key={`${index}-${item}`} className="flex gap-3">
            <span className="figure shrink-0 text-mutedInk">{index + 1}</span>
            <span className="text-secondaryInk">{item}</span>
          </li>
        ))}
      </ol>
    </section>
  );
}
