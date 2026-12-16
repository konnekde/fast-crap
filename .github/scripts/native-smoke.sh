#!/usr/bin/env bash
# Runs the CLI jar and the native binary on the same fixtures, one fresh directory per row, and compares stdout,
# stderr, the exit code and the report files they write. Each row also pins its own exit code and one line only a
# working run prints, so a binary that is wrong in the same way as the jar still fails. Prints "ok   <row>" or
# "FAIL <row>:" and what differed; exits 1 when a row failed.
# Usage: native-smoke.sh <binary> <jar> [<classes dir> <exec file>]  (the last two add the self-score row)
# Tests: .github/scripts/test-native-smoke.sh
set -euo pipefail
export MSYS_NO_PATHCONV=1

[ $# -eq 2 ] || [ $# -eq 4 ] || { echo "usage: native-smoke.sh <binary> <jar> [<classes dir> <exec file>]" >&2; exit 2; }

absolute() { case $1 in /* | ?:*) printf '%s' "$1" ;; *) printf '%s/%s' "$PWD" "$1" ;; esac; }
native_path() { if command -v cygpath > /dev/null; then cygpath -m "$1"; else printf '%s' "$1"; fi; }
native_pwd() { if command -v cygpath > /dev/null; then cygpath -m -l "$PWD"; else pwd -P; fi; }

binary=$(absolute "$1")
jar=$(native_path "$(absolute "$2")")
classes=${3:+$(native_path "$(absolute "$3")")}
exec_file=${4:+$(native_path "$(absolute "$4")")}
fixtures="$(cd "$(dirname "$0")/../.." && pwd)/fast-crap-cli/src/test/resources"
work=$(mktemp -d)
trap 'rm -rf "${work:?}"' EXIT
failures=0
reports=(--html index.html --json report.json)

problem() { printf '%s\n' "$*" >> "$problems"; }
fixture() {  # fixture <fixture dir> <template> [root]: its sources and its report, ${root} filled in
  local root=${3:-$(native_pwd)}
  cp -R "$fixtures/$1/src" src
  mkdir -p build
  sed "s|\${root}|$root|g" "$fixtures/$1/$2" > "build/${2%.template}"
}
repeat() { local i text=; for ((i = 0; i < $2; i++)); do text+=$1; done; printf '%s' "$text"; }
thin_project() {  # thin_project <ext> <statement column> <deep source>: src/one.<ext> and src/deep.<ext> in one report
  local ext=$1 column=$2 root range
  root=$(native_pwd)
  range='{"start":{"line":1,"column":9},"end":{"line":1,"column":10}}'
  mkdir -p src coverage
  if [ "$ext" = ts ]; then echo 'function one(): number { return 1; }' > src/one.ts; else echo 'function one() { return 1; }' > "src/one.$ext"; fi
  printf '%s' "$3" > "src/deep.$ext"
  cat > coverage/coverage-final.json << EOF
{"$root/src/one.$ext":{"path":"$root/src/one.$ext","statementMap":{"0":{"start":{"line":1,"column":$column},"end":{"line":1,"column":$((column + 1))}}},"s":{"0":1},"fnMap":{"0":{"name":"f0","decl":$range,"loc":$range,"line":1}},"f":{"0":1},"branchMap":{},"b":{}},"$root/src/deep.$ext":{"path":"$root/src/deep.$ext","statementMap":{},"s":{},"fnMap":{},"f":{},"branchMap":{},"b":{}}}
EOF
}

capture() {  # capture <who> <command...>: streams, exit code and the report files the command wrote, under cap/
  local who=$1 code=0 file
  shift
  "$@" > "cap/$who.out" 2> "cap/$who.err" || code=$?
  echo "$code" > "cap/$who.code"
  mkdir "cap/$who.files"
  for file in index.html report.json report.xml; do
    if [ -e "$file" ]; then mv "$file" "cap/$who.files/$file"; fi
  done
}
mask_clock() { sed -e 's|<project_id>[^<]*</project_id>|<project_id/>|' -e 's|<timestamp>[^<]*</timestamp>|<timestamp/>|' "$1" > "$1.masked" && mv "$1.masked" "$1"; }
differ() {  # differ <label> <jar side> <binary side>
  local diff
  if ! diff=$(diff -ru "$2" "$3" 2>&1); then problem "$1 differ (jar -, binary +):"; problem "$diff"; fi
}
both() {  # both <arguments...>: the jar, then the binary, from this directory; any difference is a problem
  mkdir -p cap
  capture jar java -jar "$jar" "$@"
  capture bin "$binary" "$@"
  if [ -e cap/jar.files/report.xml ]; then mask_clock cap/jar.files/report.xml; fi
  if [ -e cap/bin.files/report.xml ]; then mask_clock cap/bin.files/report.xml; fi
  if [ "${skip_jar_diff:-}" = yes ]; then return; fi
  differ "stdout" cap/jar.out cap/bin.out
  differ "stderr" cap/jar.err cap/bin.err
  differ "exit codes" cap/jar.code cap/bin.code
  differ "report files" cap/jar.files cap/bin.files
}
merged() {  # merged <arguments...>: both again with stderr into stdout, the order across the streams
  java -jar "$jar" "$@" > cap/jar.mixed 2>&1 || true
  "$binary" "$@" > cap/bin.mixed 2>&1 || true
  rm -f index.html report.json report.xml
  differ "merged output" cap/jar.mixed cap/bin.mixed
}

text_of() { tr -d '\r' < "$1"; }
expect_exit() { [ "$(cat cap/bin.code)" = "$1" ] || problem "exit code: expected $1, got $(cat cap/bin.code)"; }
expect_out() { text_of cap/bin.out | grep -F -- "$1" > /dev/null || problem "stdout lacks: $1"; }
expect_err() { text_of cap/bin.err | grep -F -- "$1" > /dev/null || problem "stderr lacks: $1"; }
expect_err_is() { [ "$(text_of cap/bin.err)" = "$1" ] || problem "stderr is not: $1"; }
expect_err_starts() { [ "$(text_of cap/bin.err | head -c "${#1}")" = "$1" ] || problem "stderr does not start with: $1"; }
expect_no_err() { [ ! -s cap/bin.err ] || problem "stderr is not empty: $(cat cap/bin.err)"; }
expect_no_out() { [ ! -s cap/bin.out ] || problem "stdout is not empty"; }
expect_json() { grep -qF -- "$1" cap/bin.files/report.json || problem "report.json lacks: $1"; }
expect_absent() {
  if cat cap/bin.out cap/bin.err cap/bin.files/report.json 2> /dev/null | grep -F -- "$1" > /dev/null; then problem "output names: $1"; fi
}
expect_before() {  # expect_before <first> <second>: in the merged output
  local first second
  first=$(text_of cap/bin.mixed | grep -nF -m1 -- "$1" | cut -d: -f1)
  second=$(text_of cap/bin.mixed | grep -nF -m1 -- "$2" | cut -d: -f1)
  { [ -n "$first" ] && [ -n "$second" ] && [ "$first" -lt "$second" ]; } || problem "merged output: '$1' is not before '$2'"
}

row_help() {
  both --help
  expect_exit 0
  expect_out 'Usage: fast-crap'
}
row_version() {
  thin_project js 17 'const b = 1;'
  both --coverage-report coverage/coverage-final.json --threshold 30 "${reports[@]}"
  expect_exit 0
  expect_out 'fast-crap '
  case $(text_of cap/bin.out | head -1) in 'fast-crap dev '*) problem "the header names the version dev" ;; esac
}
row_php_clover() {
  fixture php clover.xml.template
  both --coverage-report build/clover.xml --threshold 5 "${reports[@]}"
  merged --coverage-report build/clover.xml --threshold 5 "${reports[@]}"
  expect_exit 1
  expect_out 'Scored 8 methods: 3 above the threshold (37.5%), highest 50.0, CRAP load 15.2'
  expect_out 'src/Broken.php (not parsed)'
  expect_before 'fast-crap: cannot parse src/Broken.php' 'fast-crap '
}

row_php_cobertura() {
  fixture php cobertura.xml.template
  both --coverage-report build/cobertura.xml --threshold 5 "${reports[@]}"
  merged --coverage-report build/cobertura.xml --threshold 5 "${reports[@]}"
  expect_exit 1
  expect_out 'Scored 7 methods: 2 above the threshold (28.6%), highest 6.0, CRAP load 5.2'
  expect_before 'fast-crap: build/cobertura.xml is a Cobertura report, which has no statements; its files are scored by line coverage' 'fast-crap '
}
row_php_sources() {
  fixture php clover.xml.template /does-not-exist/app
  both --coverage-report build/clover.xml --sources . --threshold 5 "${reports[@]}"
  expect_exit 1
  expect_out 'Scored 8 methods: 3 above the threshold (37.5%), highest 50.0, CRAP load 15.2'
}
row_php_line() {
  fixture php clover.xml.template
  both --coverage-report build/clover.xml --coverage line --threshold 5 "${reports[@]}"
  expect_exit 1
  expect_out 'coverage: line, threshold: 5.0'
  expect_out 'Scored 8 methods: 3 above the threshold (37.5%), highest 50.0, CRAP load 15.2'
}
row_php_branch() {
  fixture php clover.xml.template
  both --coverage-report build/clover.xml --coverage branch --threshold 5 "${reports[@]}"
  merged --coverage-report build/clover.xml --coverage branch --threshold 5 "${reports[@]}"
  expect_exit 1
  expect_out 'coverage: branch, threshold: 5.0'
  expect_out 'Scored 8 methods: 2 above the threshold (25.0%), highest 50.0, CRAP load 12.4'
  expect_err 'fast-crap: build/clover.xml has no branch coverage; its functions score 100% if called, else 0%'
}
row_js_istanbul() {
  fixture javascript coverage-final.json.template
  both --coverage-report build/coverage-final.json --threshold 5 "${reports[@]}"
  expect_exit 1
  expect_out 'Scored 9 methods: 1 above the threshold (11.1%), highest 12.0, CRAP load 3.6'
}
row_js_cobertura() {
  fixture javascript cobertura.xml.template
  both --coverage-report build/cobertura.xml --threshold 5 "${reports[@]}"
  expect_exit 1
  expect_out 'Scored 9 methods: 1 above the threshold (11.1%), highest 12.0, CRAP load 3.6'
}
row_js_clover_branch() {
  fixture javascript clover.xml.template
  both --coverage-report build/clover.xml --coverage branch --threshold 2.4 "${reports[@]}"
  expect_exit 1
  expect_out 'coverage: branch, threshold: 2.4'
  expect_out '2.5    2     50.0%  src/format.js#formatPrice'
  expect_out 'Scored 9 methods: 4 above the threshold (44.4%), highest 12.0, CRAP load 8.6'
}
row_nyc() {
  fixture nyc coverage-final.json.template
  both --coverage-report build/coverage-final.json --threshold 5 "${reports[@]}"
  expect_exit 0
  expect_out 'Scored 3 methods: 0 above the threshold (0.0%), highest 4.1, CRAP load 0.0'
  expect_json 'pick'
  expect_json 'kind'
  expect_json 'greet'
}
row_typescript() {
  fixture typescript coverage-final.json.template
  both --coverage-report build/coverage-final.json --threshold 5 "${reports[@]}"
  expect_exit 1
  expect_out 'Scored 15 methods: 1 above the threshold (6.7%), highest 12.0, CRAP load 3.6'
  expect_json 'src/cart.ts'
  expect_json 'src/format.ts'
  expect_json 'src/shape.ts'
}
row_react() {
  fixture react coverage-final.json.template
  both --coverage-report build/coverage-final.json --threshold 5 "${reports[@]}"
  expect_exit 1
  expect_out 'Scored 8 methods: 3 above the threshold (37.5%), highest 6.0, CRAP load 7.0'
  expect_json 'src/Badges.jsx'
  expect_json 'src/List.tsx'
  expect_json 'src/Menu.tsx'
}
row_left_out() {
  # On Windows the java.exe launcher expands the unquoted "*" of --exclude itself, so the jar leaves out less than the
  # binary; the row then checks the binary against its pinned expectations only.
  if command -v cygpath > /dev/null; then skip_jar_diff=yes; fi
  fixture typescript coverage-final.json.template
  { echo '/* @generated */'; cat src/format.ts; } > src/format.ts.new
  mv src/format.ts.new src/format.ts
  both --coverage-report build/coverage-final.json --exclude 'src/shape*' --threshold 5 "${reports[@]}"
  expect_exit 1
  expect_out 'Scored 10 methods: 1 above the threshold (10.0%), highest 12.0, CRAP load 3.6'
  expect_json 'src/cart.ts'
  expect_absent 'src/format.ts'
  expect_absent 'src/shape.ts'
}
row_reports() {
  fixture javascript coverage-final.json.template
  both --coverage-report build/coverage-final.json --threshold 5 "${reports[@]}" --xml report.xml
  expect_exit 1
  expect_out 'Scored 9 methods: 1 above the threshold (11.1%), highest 12.0, CRAP load 3.6'
  [ -e cap/bin.files/report.xml ] || problem "report.xml was not written"
}
row_nesting_500() {
  thin_project js 17 "const b = $(repeat '(' 500)1$(repeat ')' 500);"
  both --coverage-report coverage/coverage-final.json --threshold 5 "${reports[@]}"
  expect_exit 0
  expect_out 'Scored 1 methods: 0 above the threshold (0.0%), highest 1.0, CRAP load 0.0'
  expect_no_err
}
row_nesting_501() {
  thin_project js 17 "const b = $(repeat '(' 501)1$(repeat ')' 501);"
  both --coverage-report coverage/coverage-final.json --threshold 5 "${reports[@]}"
  expect_exit 1
  expect_err 'src/deep.js:1:511 (nested more than 500 levels deep)'
  expect_out 'src/deep.js (not parsed)'
}
row_stack_overflow() {
  thin_project ts 25 "x = $(repeat '!' 100000)a;"
  both --coverage-report coverage/coverage-final.json --threshold 5 "${reports[@]}"
  expect_exit 1
  expect_err 'src/deep.ts:1:1 (nested too deeply)'
  expect_out 'src/deep.ts (not parsed)'
}
row_doctype() {
  mkdir build
  printf 'TOP-SECRET-TEXT' > secret.txt
  cat > build/clover.xml << EOF
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE coverage [<!ENTITY xxe SYSTEM "file:///$(native_pwd | sed 's|^/||')/secret.txt">]>
<coverage><project><file name="&xxe;"></file></project></coverage>
EOF
  both --coverage-report build/clover.xml --threshold 5 "${reports[@]}"
  expect_exit 2
  expect_err_starts 'fast-crap: cannot read '
  expect_absent 'TOP-SECRET-TEXT'
}
row_missing_report() {
  both --coverage-report nope.xml --threshold 5 "${reports[@]}"
  expect_exit 2
  expect_err_is 'fast-crap: cannot read nope.xml (nope.xml)'
  expect_no_out
}
row_java() {
  local excludes=() language generated
  for language in php:Php javascript:JavaScript typescript:TypeScript; do
    generated="tech.konnek.fastcrap.modules.scoring.internal.${language%%:*}.${language##*:}"
    excludes+=(--exclude "${generated}Lexer" --exclude "${generated}Lexer\$*" --exclude "${generated}Parser"
      --exclude "${generated}Parser\$*" --exclude "${generated}ParserVisitor" --exclude "${generated}ParserBaseVisitor")
  done
  both --classes "$classes" --exec "$exec_file" "${excludes[@]}" --threshold 6 "${reports[@]}"
  expect_exit 0
  expect_out 'OK: no method above the threshold 6.0'
}

shown_bytes=3000
show_stream() {  # show_stream <file> <label>: what the binary printed, trimmed, so a failing row shows what happened
  [ -e "$1" ] || return 0
  echo "  binary $2:"
  tr -d '\r' < "$1" | head -c "$shown_bytes" | sed 's/^/    | /'
  if [ "$(wc -c < "$1")" -gt "$shown_bytes" ]; then echo "    | ... (trimmed to $shown_bytes bytes)"; fi
}

run_row() {  # run_row <name>: the row in a fresh directory
  local name=$1 dir
  dir=$(mktemp -d "$work/row.XXXXXX")
  problems="$dir.problems"
  : > "$problems"
  (cd "$dir" && "row_${name//-/_}") || problem "the row stopped early"
  if [ -s "$problems" ]; then
    echo "FAIL $name:"
    sed 's/^/  /' "$problems"
    show_stream "$dir/cap/bin.out" stdout
    show_stream "$dir/cap/bin.err" stderr
    show_stream "$dir/cap/bin.mixed" "stdout and stderr merged"
    failures=$((failures + 1))
  else
    echo "ok   $name"
  fi
}

rows=(help version php-clover php-cobertura php-sources php-line php-branch js-istanbul js-cobertura js-clover-branch
  nyc typescript react left-out reports nesting-500 nesting-501 stack-overflow doctype missing-report)
if [ -n "$classes" ]; then rows+=(java); fi
for row in "${rows[@]}"; do run_row "$row"; done

[ "$failures" -eq 0 ] || { echo "$failures row(s) failed"; exit 1; }
