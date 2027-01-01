package dev.mooner.starlight.plugincore.project

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.UUID

/**
 * A plugin built against PluginCore 1.2.0 or earlier calls [ProjectInfo] as it was before `icon` and `iconColor`. The
 * calls are made here by their signatures, as that plugin's code makes them.
 */
class ProjectInfoCompatibilityTest {

    /** The parameters of the constructor and of `copy` as they were. */
    private val earlier: Array<Class<*>> = arrayOf(
        UUID::class.java, Int::class.javaPrimitiveType!!, String::class.java, String::class.java, String::class.java,
        Boolean::class.javaPrimitiveType!!, Boolean::class.javaPrimitiveType!!, Long::class.javaPrimitiveType!!,
        Set::class.java, Set::class.java, Set::class.java,
    )

    private val info = ProjectInfo(
        name = "bot", mainScript = "bot.js", languageId = "js_neon", isEnabled = true, isPinned = true,
        icon = "chat", iconColor = "#F0803A", shutdown = Shutdown(error = "x is not defined (bot.js#3)", millis = 5L),
    )

    @Test
    fun `the constructor of earlier versions makes an info without an icon`() {
        val id = UUID.randomUUID()
        val made = ProjectInfo::class.java.getConstructor(*earlier)
            .newInstance(id, 3, "bot", "bot.js", "js_neon", true, true, 5L, hashSetOf("a"), hashSetOf("p"), setOf("starlight"))

        assertEquals(ProjectInfo(id, 3, "bot", "bot.js", "js_neon", true, true, 5L, hashSetOf("a"), hashSetOf("p"), setOf("starlight")), made)
        assertNull(made.icon)
        assertNull(made.iconColor)
        assertNull(made.shutdown)
    }

    @Test
    fun `the constructor of earlier versions fills in what was left to its default`() {
        val marker = Class.forName("kotlin.jvm.internal.DefaultConstructorMarker")
        val constructor = ProjectInfo::class.java.getConstructor(*earlier, Int::class.javaPrimitiveType, marker)
        // ProjectInfo(name = "bot", mainScript = "bot.js", languageId = "js_neon", isEnabled = true), as it compiled:
        // a bit for each of id, version, isPinned, createdMillis, allowedEventIds, packages and apiLevels.
        val mask = (1 shl 0) or (1 shl 1) or (1 shl 6) or (1 shl 7) or (1 shl 8) or (1 shl 9) or (1 shl 10)
        val before = System.currentTimeMillis()
        val made = constructor.newInstance(null, 0, "bot", "bot.js", "js_neon", true, false, 0L, null, null, null, mask, null)

        assertEquals("bot", made.name)
        assertEquals("bot.js", made.mainScript)
        assertEquals(true, made.isEnabled)
        assertEquals(0, made.version)
        assertFalse(made.isPinned)
        assertEquals(true, made.createdMillis >= before)
        assertEquals(setOf("starlight.*"), made.allowedEventIds)
        assertEquals(setOf("com.kakao.talk"), made.packages)
        assertNull(made.apiLevels)
        assertNull(made.icon)
    }

    @Test
    fun `the constructor of earlier versions takes what was given over a default`() {
        val marker = Class.forName("kotlin.jvm.internal.DefaultConstructorMarker")
        val constructor = ProjectInfo::class.java.getConstructor(*earlier, Int::class.javaPrimitiveType, marker)
        val id = UUID.randomUUID()
        // Everything given but version and createdMillis.
        val mask = (1 shl 1) or (1 shl 7)
        val made = constructor.newInstance(id, 9, "bot", "bot.js", "js_neon", false, true, 9L, hashSetOf("a"), hashSetOf("p"), setOf("l"), mask, null)

        assertEquals(id, made.id)
        assertEquals(0, made.version)
        assertEquals(true, made.isPinned)
        assertEquals(setOf("a"), made.allowedEventIds)
        assertEquals(setOf("p"), made.packages)
        assertEquals(setOf("l"), made.apiLevels)
    }

    @Test
    fun `copy of earlier versions keeps the icon and the shutdown`() {
        val copy = ProjectInfo::class.java.getMethod("copy", *earlier)
        val copied = copy.invoke(info, info.id, 1, "renamed", "renamed.js", "js_neon", false, false, 7L, hashSetOf("a"), hashSetOf("p"), null) as ProjectInfo

        assertEquals(info.copy(version = 1, name = "renamed", mainScript = "renamed.js", isEnabled = false, isPinned = false,
            createdMillis = 7L, allowedEventIds = hashSetOf("a"), packages = hashSetOf("p"), apiLevels = null), copied)
        assertEquals("chat", copied.icon)
        assertEquals("#F0803A", copied.iconColor)
        assertEquals(info.shutdown, copied.shutdown)
    }

    @Test
    fun `copy of earlier versions leaves what wasn't given as it is`() {
        val copyDefault = ProjectInfo::class.java
            .getMethod("copy\$default", ProjectInfo::class.java, *earlier, Int::class.javaPrimitiveType, Any::class.java)
        // info.copy(name = "renamed", mainScript = "renamed.js"), as it compiled: a bit for every other argument.
        val mask = 0x7FF and ((1 shl 2) or (1 shl 3)).inv()
        val copied = copyDefault.invoke(null, info, null, 0, "renamed", "renamed.js", null, false, false, 0L, null, null, null, mask, null)

        assertEquals(info.copy(name = "renamed", mainScript = "renamed.js"), copied)
        assertEquals("chat", (copied as ProjectInfo).icon)
        assertEquals(true, copied.isEnabled)
        assertEquals(true, copied.isPinned)
    }

    @Test
    fun `a project json from before the icon reads without one, and one with it keeps it`() {
        val json = Json { ignoreUnknownKeys = true }
        val before = json.decodeFromString<ProjectInfo>(
            """{"name":"bot","mainScript":"bot.js","languageId":"js_neon","isEnabled":false}""")
        assertNull(before.icon)
        assertNull(before.iconColor)

        assertNull(before.shutdown)

        val after = json.decodeFromString<ProjectInfo>(json.encodeToString(ProjectInfo.serializer(), info))
        assertEquals(info, after.copy(shutdown = info.shutdown))
        assertEquals("x is not defined (bot.js#3)", after.shutdown?.error)
        assertEquals(5L, after.shutdown?.millis)
        assertEquals("chat", after.icon)
        assertEquals("#F0803A", after.iconColor)
    }
}
