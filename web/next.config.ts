import type { NextConfig } from 'next';
import path from 'node:path';

// The canonical catalog lives in ../shared, outside this Next.js root.
// Point Turbopack at the repository parent so `shared/recipes.json` resolves
// during development and production builds.
const configDir = __dirname;

const nextConfig: NextConfig = {
  reactStrictMode: true,
  turbopack: {
    root: path.resolve(configDir, '..'),
  },
};

export default nextConfig;
