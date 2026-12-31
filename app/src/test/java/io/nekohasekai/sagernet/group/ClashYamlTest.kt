package io.nekohasekai.sagernet.group

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import org.yaml.snakeyaml.error.YAMLException

class ClashYamlTest {
    @Test fun readsOrdinaryNodesAndAnchors() {
        val yaml = parseClashYaml("""
            defaults: &defaults {type: socks5, port: 1080}
            proxies:
              - {<<: *defaults, name: 示例, server: example.invalid}
        """.trimIndent())!!
        val first = (yaml["proxies"] as List<*>).first() as Map<*, *>
        assertEquals(1080, first["port"])
        assertEquals("示例", first["name"])
    }

    @Test fun rejectsCustomTypes() {
        assertThrows(YAMLException::class.java) { parseClashYaml("proxies: !unknown []") }
    }

    @Test fun rejectsExcessiveNestingAndAliases() {
        assertThrows(YAMLException::class.java) {
            parseClashYaml("proxies: " + "[".repeat(60) + "]".repeat(60))
        }
        assertThrows(YAMLException::class.java) {
            parseClashYaml("a: &a []\nproxies: [" + List(51) { "*a" }.joinToString(", ") + "]")
        }
    }

    @Test fun ignoresNonMapDocuments() {
        assertNull(parseClashYaml("[]"))
    }
}
