coverage-final.json.template is the real output of one Vitest run over src/:

  Vitest 3.2.7, coverage provider v8 (@vitest/coverage-v8 3.2.7), Node 22 (docker image node:22.24.0),
  npm ci, then: npx vitest run --coverage --coverage.reporter=json

Vitest compiles the .ts files with esbuild and maps the V8 counts back to the .ts source through the source
map, so statements and functions carry .ts positions. The v8 provider writes every statement as a whole line
(start column 0, end on the same line). The directory of the run (/work) is replaced by the placeholder
${root}, which the tests fill in with their temporary directory.

To run it by hand: npm ci, then npx vitest run --coverage --coverage.reporter=json, then give
coverage/coverage-final.json to fast-crap with --coverage-report.
