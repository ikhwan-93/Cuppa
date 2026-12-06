import nextCoreWebVitals from 'eslint-config-next/core-web-vitals';
import nextTypescript from 'eslint-config-next/typescript';

/** Flat config: Next.js core-web-vitals plus the TypeScript rules. */
const config = [
  {
    ignores: ['.next/**', 'node_modules/**', 'playwright-report/**', 'test-results/**', 'next-env.d.ts'],
  },
  ...nextCoreWebVitals,
  ...nextTypescript,
  {
    rules: {
      // App Router only: the rule's Pages Router lookup is not applicable.
      '@next/next/no-html-link-for-pages': 'off',
    },
  },
];

export default config;
