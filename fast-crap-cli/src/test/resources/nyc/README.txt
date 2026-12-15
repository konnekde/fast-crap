coverage-final.json.template is the real output of one nyc run over src/shapes.js, the shape of a Babel-instrumented
report (istanbul-lib-instrument, as nyc, Jest and Vitest's istanbul provider write it):

  nyc 18.0.0, Node 22 (docker image node:22.24.0), npm ci, then: npx nyc --reporter=json node --test test/shapes.test.js

Unlike the V8 reports of the javascript, typescript and react fixtures, every statement and branch carries its
exact start column, an `if` without an else lists `{"start":{},"end":{}}` as its second location, and a
`a || b ? x : y` is two constructs (cond-expr and binary-expr) that start at the same place. The directory of the
run (/work) is replaced by the placeholder ${root}, which the tests fill in with their temporary directory.

To run it by hand: npm ci, then npx nyc --reporter=json node --test test/shapes.test.js, then give
coverage/coverage-final.json to fast-crap with --coverage-report.
