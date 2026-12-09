def runs = new File(basedir, 'build.log').text.split(/(?=\[INFO\] Scanning for projects)/)

assert runs.size() == 2
assert runs[0].contains('BUILD SUCCESS')
assert runs[0].contains('[WARNING] fast-crap: no coverage file at target/jacoco.exec; module skipped')
assert !runs[0].contains('Scored')

assert runs[1].contains('BUILD SUCCESS')
assert runs[1].contains('fast-crap') && runs[1].contains('-- coverage: branch, threshold: 2.0')
assert runs[1].contains('Scored 2 methods: 0 above the threshold (0.0%), highest 1.0, CRAP load 0.0')

def json = new File(basedir, 'target/reports/fast-crap/scores.json')
assert json.isFile()
assert json.text.contains('"coverage_kind": "branch"')
assert json.text.contains('"display_name": "com.example.Greeter#hello()"')
assert !json.text.contains('com.example.Orders')
