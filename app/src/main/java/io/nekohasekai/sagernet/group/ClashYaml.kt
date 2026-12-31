package io.nekohasekai.sagernet.group

import org.yaml.snakeyaml.DumperOptions
import org.yaml.snakeyaml.LoaderOptions
import org.yaml.snakeyaml.Yaml
import org.yaml.snakeyaml.constructor.SafeConstructor
import org.yaml.snakeyaml.representer.Representer

internal fun parseClashYaml(text: String): Map<*, *>? {
    val options = LoaderOptions().apply {
        maxAliasesForCollections = 50
        nestingDepthLimit = 50
        codePointLimit = 8 * 1024 * 1024
    }
    val dumper = DumperOptions()
    val yaml = Yaml(SafeConstructor(options), Representer(dumper), dumper, options)
    return yaml.load<Any?>(text) as? Map<*, *>
}
