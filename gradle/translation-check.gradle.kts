// Fails the build when a translation's format placeholders differ from the English (default) strings.
//
// Why: a dropped or renumbered %1$s throws IllegalFormatException at runtime, so the crash lands only on people
// reading that language, and nothing else in the build notices. Missing and extra keys are lint's job
// (MissingTranslation / ExtraTranslation are errors in app/build.gradle.kts); this checks what lint does not.
//
// Rules, per key:
//   <string>  the locale has exactly the same specifiers as the default (order may differ: %2$s before %1$s is fine).
//   <plurals> every item uses only specifiers the default's items use, and the "other" item uses all of the default's
//             "other" specifiers (a "one" item may leave the number out, as many languages write "one app").
// A specifier that is not positional (%s, %d) where the default has more than one argument also fails: translators
// can only reorder positional ones.

import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

val placeholder = Regex("""%(\d+\$)?[-#+ 0,(]*\d*(\.\d+)?[a-zA-Z%]""")

fun specs(text: String): List<String> = placeholder.findAll(text).map { it.value }.filter { it != "%%" }.toList()

/** name -> (quantity or "" for a plain string) -> text, for one values* folder's strings files. */
fun readStrings(dir: File): Map<String, Map<String, String>> {
    val builder = DocumentBuilderFactory.newInstance().newDocumentBuilder()
    val out = linkedMapOf<String, Map<String, String>>()
    dir.listFiles { f: File -> f.extension == "xml" }.orEmpty().forEach { file ->
        val root = builder.parse(file).documentElement
        val nodes = root.childNodes
        for (i in 0 until nodes.length) {
            val el = nodes.item(i) as? Element ?: continue
            if (el.getAttribute("translatable") == "false") continue
            when (el.tagName) {
                "string" -> out[el.getAttribute("name")] = mapOf("" to el.textContent)
                "plurals" -> {
                    val items = el.getElementsByTagName("item")
                    out[el.getAttribute("name")] = (0 until items.length).associate {
                        val item = items.item(it) as Element
                        item.getAttribute("quantity") to item.textContent
                    }
                }
            }
        }
    }
    return out
}

val checkTranslations by tasks.registering {
    group = "verification"
    description = "Checks that every values-*/strings.xml uses the same format placeholders as values/strings.xml."
    val resDir = layout.projectDirectory.dir("src/main/res").asFile
    inputs.files(fileTree(resDir) { include("values*/strings*.xml") }).withPropertyName("strings")
    doLast {
        val base = readStrings(File(resDir, "values"))
        val problems = mutableListOf<String>()
        base.forEach { (name, items) ->
            val all = items.values.flatMap(::specs)
            if (all.distinct().size > 1 && all.any { !it.matches(Regex("""%\d+\$.*""")) }) {
                problems += "values/$name: use positional placeholders (%1\$s, %2\$d) when there is more than one"
            }
        }
        val locales = resDir.listFiles { f: File -> f.isDirectory && f.name.startsWith("values-") }.orEmpty()
            .filter { File(it, "strings.xml").exists() }
        locales.forEach { dir ->
            readStrings(dir).forEach { (name, items) ->
                val wanted = base[name] ?: return@forEach // an extra key is lint's ExtraTranslation
                val folder = dir.name
                if (wanted.keys == setOf("")) {
                    val got = specs(items[""] ?: "").sorted()
                    val want = specs(wanted.getValue("")).sorted()
                    if (got != want) problems += "$folder/$name: has $got, English has $want"
                } else {
                    val allowed = wanted.values.flatMap(::specs).toSet()
                    items.forEach { (quantity, text) ->
                        val extra = specs(text).toSet() - allowed
                        if (extra.isNotEmpty()) problems += "$folder/$name[$quantity]: $extra is not in English"
                    }
                    val other = items["other"]
                    val missing = specs(wanted["other"] ?: "").toSet() - specs(other ?: "").toSet()
                    if (other == null) problems += "$folder/$name: no \"other\" item"
                    else if (missing.isNotEmpty()) problems += "$folder/$name[other]: misses $missing"
                }
            }
        }
        if (problems.isNotEmpty()) throw GradleException("Translation placeholders differ:\n" + problems.joinToString("\n"))
        logger.lifecycle("checkTranslations: ${base.size} strings, ${locales.size} translations, placeholders match")
    }
}

tasks.matching { it.name == "preBuild" || it.name == "check" }.configureEach { dependsOn(checkTranslations) }
