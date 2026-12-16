coverage-final.json.template is the real output of one Vitest run over src/:

  Vitest 3.2.7, coverage provider v8 (@vitest/coverage-v8 3.2.7), Node 22 (docker image node:22.24.0),
  React 19.3.1 and react-dom 19.3.1 with @testing-library/react 16.3.3, @testing-library/dom 10.4.2 (its peer
  dependency) and jsdom 31.3.0, JSX compiled by @vitejs/plugin-react 5.2.0, TypeScript 5.9.3,
  npm ci, then: npx vitest run --coverage --coverage.reporter=json

Every dependency is pinned to one exact version in package.json, and package-lock.json pins the rest.

Vitest compiles the .jsx and .tsx files (esbuild through the React plugin) and maps the V8 counts back to the
source through the source map, so statements and functions carry .jsx and .tsx positions. The v8 provider writes
every statement as a whole line (start column 0, end on the same line). The directory of the run is replaced by
the placeholder ${root}, which the tests fill in with their temporary directory.

src/Menu.tsx is a function component with a fragment, two ternaries, two `&&` renderings and inline handlers. The
tests never click, so each handler (one decision, on its own line) stays unrun. src/List.tsx is a generic arrow
component (<T,>), src/Badges.jsx a .jsx component with a .map arrow and a conditional rendering.

To run it by hand: npm ci, then npx vitest run --coverage --coverage.reporter=json, then give
coverage/coverage-final.json to fast-crap with --coverage-report.
