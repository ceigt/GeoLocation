package io.github.ceigt.geolocation.xposed.hooks

import org.junit.Assert.*
import org.junit.Test

class FrameworkPackageReaderTest {
    private val reader = FrameworkPackageReader(ReflectionCache())
    private class Node(val packageName: String, var next: Node? = null)

    @Test fun cyclicObjectsTerminateAndRepeatedNodesAreDeduplicated() {
        val a = Node("test.first")
        val b = Node("test.second", a)
        a.next = b
        assertEquals(setOf("test.first", "test.second"), reader.collectPackageNames(listOf(a, b, a)))
    }

    @Test fun cachedMembersDoNotCachePreviousValues() {
        assertEquals(setOf("test.first"), reader.collectPackageNames(Node("test.first")))
        assertEquals(setOf("test.second"), reader.collectPackageNames(Node("test.second")))
        assertTrue(reader.collectPackageNames(null).isEmpty())
    }

    @Test fun ambiguousCandidatesRemainUnresolved() {
        val results = reader.collectPackageNames(listOf(Node("test.a"), Node("test.b")))
        assertNull(selectSystemTargetPackage(results, emptySet()))
    }
}
