# Web Phase 1 release gates — 2026-12-07

Branch `phase-1-release-gates`. Scope: `web/` only (Phase 1).

> This report is being written in two passes: the Node 22 gate is recorded here,
> the full gate, per-gate status and the **Remaining** section follow.

## Node 22 gate

`web/package.json` declares `engines.node: "22.x"`, and the machine's system Node
is v24.19.0, so the declared engine was exercised separately.

- Downloaded `node-v22.23.5-win-x64.zip` from `https://nodejs.org/dist/latest-v22.x/`
  into `C:\Users\Ikhwan\AppData\Local\Temp\opencode\node22` and extracted it there.
  The system install was not touched.
- Ran with `node v22.23.5` and `npm 10.9.9`.
- Evidence the scripts really ran under it: in the environment npm passes to
  scripts, the extracted directory is at index 8 of `PATH` and
  `C:\Program Files\nodejs` is at index 31.
- `npm install` was **not** run; the existing `node_modules` was reused.

| Command | Result on Node v22.23.5 | Result on system Node v24.19.0 |
| --- | --- | --- |
| `npm run lint` | exit 0, no findings | exit 0, no findings |
| `npm run typecheck` | exit 0 | exit 0 |
| `npm test` | 15 files, 329 tests passed | 15 files, 329 tests passed |
| `npm run build` | exit 0, 27 static pages | exit 0, 27 static pages |

Build routes under Node 22: `/`, `/_not-found`, `/brew`, `/my-recipes`,
`/my-recipes/edit`, `/my-recipes/new`, `/my-recipes/view`, `/settings` as static
content, and `/recipes/[id]` prerendered for all 18 catalog recipes.

The only warning in either run is the Vite `configLoader: 'native'` notice about
`vitest.config.ts` being ESM syntax in a CommonJS-loaded file; it appears on both
Node versions and changes no result.
