import type { ReactNode } from 'react';

export function PreparationList({ items }: { items: readonly string[] }): ReactNode {
  return (
    <section aria-labelledby="preparation-heading">
      <h2 id="preparation-heading" className="type-section">
        Preparation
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
