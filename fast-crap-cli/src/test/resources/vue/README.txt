coverage-final.json.template is the real output of one Vitest run over src/:

  Vitest 3.2.7, coverage provider v8 (@vitest/coverage-v8 3.2.7), Node 22 (docker image node:22.24.0),
  Vue 3.5.48 with @vue/test-utils 2.6.0 and jsdom 31.3.0, single-file components compiled by
  @vitejs/plugin-vue 6.1.2, TypeScript 5.9.3,
  npm ci, then: npx vitest run --coverage --coverage.reporter=json

Every dependency is pinned to one exact version in package.json, and package-lock.json pins the rest.

Vitest compiles the .vue files through the Vue plugin and maps the V8 counts back to the source through the
source map, so statements, functions and branches carry positions in the .vue file, as the file reads on disk. The v8 provider writes every statement as a whole line (start column 0, end on the same
line). The template has statements and branches of its own (for a v-if, a v-for and an inline handler), on the
template's lines. The directory of the run is replaced by the placeholder ${root}, which the tests fill in with
their temporary directory.

src/Counter.vue is a JavaScript component with both script blocks: a <script> holding a methods.shout and a
<script setup> holding increment and a computed arrow, a template with a v-if, and a <style scoped> block. The
test mounts it and clicks the button once, so increment runs and shout stays unrun. src/Picker.vue is a
lang="ts" component whose <script setup> carries a generic attribute that holds a ">" (generic="T extends
Record<string, unknown> & { id: number }") and comes before its template, which has a v-if, a v-for and an
inline click handler. The test mounts it and never clicks, so pick and the handler stay unrun.

To run it by hand: npm ci, then npx vitest run --coverage --coverage.reporter=json, then give
coverage/coverage-final.json to fast-crap with --coverage-report.
