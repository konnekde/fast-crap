def runs = new File(basedir, 'build.log').text.split(/(?=\[INFO\] Scanning for projects)/)
        .findAll { it.startsWith('[INFO] Scanning for projects') }

assert runs.size() == 2

assert runs[0].contains('BUILD SUCCESS')
assert runs[0].contains('Scored 9 methods: 0 above the threshold (0.0%), highest 12.0, CRAP load 0.0')

assert runs[1].contains('BUILD SUCCESS')
assert runs[1].contains('REPORT ONLY: 1 methods above the threshold 5.0; the build is not failed')
assert new File(basedir, 'target/reports/fast-crap/index.html').text.contains('src/cart.js#Cart.describe')
