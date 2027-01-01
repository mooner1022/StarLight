package dev.mooner.starlight.languages.neonjs

import dev.mooner.starlight.plugincore.RuntimeClassLoader
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class RuntimeLoaderTest {

    private val own = javaClass.classLoader

    @Test
    fun callsOfOneLoaderRunUnderOneRuntimeLoader() {
        val first = runtimeLoaderOver(own)
        assertTrue(first is RuntimeClassLoader)
        assertSame(own, first.parent)
        assertSame(first, runtimeLoaderOver(own))
    }

    @Test
    fun aCallInsideAnotherKeepsTheLoaderItHas() {
        val outer = runtimeLoaderOver(own)
        assertSame(outer, runtimeLoaderOver(outer))
        // One made elsewhere, as for a compile, is such a loader too.
        val other = RuntimeClassLoader(own)
        assertSame(other, runtimeLoaderOver(other))
    }

    @Test
    fun aThreadOfAnotherLoaderGetsOneOverItsOwn() {
        val first = runtimeLoaderOver(own)
        val another = object : ClassLoader(own) {}
        val second = runtimeLoaderOver(another)
        assertNotSame(first, second)
        assertSame(another, second.parent)
        // Also a thread with none.
        val bare = runtimeLoaderOver(null)
        assertTrue(bare is RuntimeClassLoader)
        assertSame(null, bare.parent)
        assertSame(own, runtimeLoaderOver(own).parent)
    }
}
