coverage-final.json.template is the real output of one Vitest run over src/:

  Vitest 3.2.7, coverage provider v8 (@vitest/coverage-v8 3.2.7), Node 22 (docker image node:22.24.0),
  npm install, then: npx vitest run --coverage --coverage.reporter=json

The v8 provider writes every statement as a whole line (start column 0, end on the same line) and lists only
the functions V8 reports, so the arrow callbacks inside Cart.total are not in fnMap. The directory of the run
(/work) is replaced by the placeholder ${root}, which the tests fill in with their temporary directory.

To run it by hand: npm install, then npx vitest run --coverage --coverage.reporter=json, then give
coverage/coverage-final.json to fast-crap with --coverage-report.
