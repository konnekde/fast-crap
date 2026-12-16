['coverage-final', 'broken'].each { name ->
    def template = new File(basedir, "coverage/${name}.json.template")
    new File(basedir, "coverage/${name}.json").text = template.text.replace('${root}', basedir.absolutePath)
}
return true
