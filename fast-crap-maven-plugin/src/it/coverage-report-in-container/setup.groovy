['coverage-final.json', 'cobertura-coverage.xml'].each { name ->
    def template = new File(basedir, "coverage/${name}.template")
    new File(basedir, "coverage/${name}").text = template.text.replace('${root}', '/does-not-exist/app')
}
return true
