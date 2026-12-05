# Frontend setup research

## 1. Repo root
Folders: .claude/ (launch.json), .lead/ (plan.md, research/), backend/ (Spring Boot: HELP.md, mvnw, pom.xml, src/), docs/ (EMPTY), frontend/.
No root CLAUDE.md, no root README, no git repo (not a git repository).
frontend/ has its own CLAUDE.md (2340 B) and README.md (stock Vite template README).
frontend/CLAUDE.md: "lazy senior dev" / YAGNI conventions: smallest complete change, no speculative abstractions/config, reuse existing code, one-line "why" comments, shortcut comments as `shortcut: <limit>, <when to upgrade>`; never cut validation at trust boundaries, error handling, security, accessibility.
.claude/launch.json: config "frontend": `npm --prefix frontend run dev -- --port 5173 --strictPort`, port 5173.

## 2. frontend/ stack
- Vite 8.4.1 (installed), @vitejs/plugin-react ^6.3.0 (Oxc-based), vite.config.ts only has react() plugin; no proxy, no alias, no port set.
- React / react-dom 19.3.1, TypeScript ~7.0.2 (installed 7.0.2). "type": "module".
- Package manager: npm (package-lock.json, lockfileVersion presumably 3, 54 KB).
- dependencies: react ^19.3.1, react-dom ^19.3.1
- devDependencies: @types/node ^26.6.6, @types/react ^19.3.0, @types/react-dom ^19.3.0, @vitejs/plugin-react ^6.3.0, oxlint ^1.94.0, typescript ~7.0.2, vite ^8.4.0
- Scripts: dev=`vite`, build=`tsc -b && vite build`, lint=`oxlint`, preview=`vite preview`. NO test script, NO separate type-check script (tsc -b in build serves).
- node_modules: installed (present, incl. @oxlint, @rolldown, oxlint, tsc, vite bins). No vitest/jest/eslint/testing-library installed. No test runner configured.
- Linter: Oxlint (not ESLint). .oxlintrc.json: plugins react, typescript, oxc; rules react/rules-of-hooks=error, react/only-export-components=warn (allowConstantExport). typeAware not enabled.
- tsconfig: tsconfig.json is solution file referencing tsconfig.app.json (include src) and tsconfig.node.json (vite.config.ts). App config: target es2023, lib ES2023+DOM, module esnext, moduleResolution bundler, jsx react-jsx, verbatimModuleSyntax, erasableSyntaxOnly (no enums/namespaces/param properties), noUnusedLocals/Parameters, noFallthroughCasesInSwitch, types ["vite/client"], noEmit. NOTE: `strict` is NOT set explicitly (in TS 7 strict is likely default-on; unverified) -- recommend adding "strict": true explicitly. No path alias (`paths`) configured.
- No routing, state, data-fetching, chart, or CSS-framework libraries installed.

## 3. src/
App.tsx (122 lines, default counter/Vite+React hero template), App.css (184), index.css (111), main.tsx (StrictMode + createRoot, imports App.tsx), assets/{hero.png,react.svg,vite.svg}; public/{favicon.svg,icons.svg}. index.html title is "frontend". All default template, nothing custom.

## 4. Machine
node v22.23.1, npm 10.9.8.

## 5. Build/lint
`npm run build` exit 0 (tsc -b clean; vite built 20 modules in ~317ms; JS 221.92 kB / 69.16 kB gzip). `npm run lint` exit 0, no warnings.
Side effect: build created frontend/dist/ (gitignored by frontend/.gitignore). Safe to delete.

## 6. Constraints / notes
- Repo path contains spaces ("Phone Myint") -- quote paths in scripts/commands.
- Windows 11; Git Bash and PowerShell both available.
- Dev port 5173 strictPort set only in .claude/launch.json, not vite.config.ts. Spring Boot default 8080 -> will need a proxy or CORS later (not needed for mocked API).
- Docs vs code: docs/ is empty so no disagreements. README says "Oxlint" and code matches. Root has no top-level CLAUDE.md; only frontend/CLAUDE.md.
- Backend dir exists (Spring Boot) already; frontend mock API should plan to match future backend contract.
