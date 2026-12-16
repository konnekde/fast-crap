def runs = new File(basedir, 'build.log').text.split(/(?=\[INFO\] Scanning for projects)/)
        .findAll { it.startsWith('[INFO] Scanning for projects') }

assert runs.size() == 6

assert runs[0].contains('BUILD SUCCESS')
assert runs[0] =~ /fast-crap \S+ -- coverage: instruction, threshold: 1000\.0/
assert runs[0].contains('Scored 9 methods: 0 above the threshold (0.0%), highest 12.0, CRAP load 0.0')
assert runs[0].contains('OK: no method above the threshold 1000.0')
assert !runs[0].contains('no classes in')

def broken = runs[1].readLines()
def warning = '[WARNING] fast-crap: cannot parse src/broken.js:2:16 (no viable alternative at input \'2\'); ' +
        'scored as 10 x the threshold -- exclude it with excludes'

assert runs[1].contains('BUILD FAILURE')
assert broken.count(warning) == 1
assert broken.indexOf(warning) < broken.findIndexOf { it =~ /fast-crap \S+ -- coverage: instruction, threshold: 5\.0/ }
assert runs[1].contains('Scored 10 methods: 2 above the threshold (20.0%), highest 50.0, CRAP load 13.6')
assert runs[1] =~ /50\.0\s+0\s+0\.0%\s+src\/broken\.js \(not parsed\)/
assert broken.any {
    it =~ /^\[ERROR\] Failed to execute goal tech\.konnek\.fast-crap:fast-crap-maven-plugin:\S+:check \(default\) on project coverage-report: FAILED: 2 methods above the threshold 5\.0/
}

assert runs[2].contains('-- coverage: branch, threshold: 2.4')
assert runs[2].contains('Scored 9 methods: 4 above the threshold (44.4%), highest 12.0, CRAP load 8.6')

assert runs[3].contains('Scored 7 methods: 1 above the threshold (14.3%), highest 12.0, CRAP load 3.6')

assert runs[4].contains('BUILD SUCCESS')
assert runs[4].contains('Scored 2 methods: 0 above the threshold (0.0%), highest 2.1, CRAP load 0.0')

def xml = new File(basedir, 'target/reports/fast-crap/crap4j.xml')
assert runs[5].contains('BUILD SUCCESS')
assert xml.text.contains("<classDirectory>${new File(basedir, 'coverage/coverage-final.json').path}</classDirectory>")
