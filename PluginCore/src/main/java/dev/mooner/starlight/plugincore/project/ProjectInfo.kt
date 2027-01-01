package dev.mooner.starlight.plugincore.project

import dev.mooner.starlight.plugincore.Session
import dev.mooner.starlight.plugincore.api.ApiLevel
import dev.mooner.starlight.plugincore.serializers.UUIDSerializer
import kotlinx.serialization.Serializable
import java.util.*
import kotlin.properties.Delegates.notNull

typealias ProjectID = UUID

/**
 * The error that keeps a project from running: one that turned it off as it ran, as its setting for errors says, or one
 * that keeps it from being compiled. The errors before it are in the project's log.
 *
 * @since 1.3.0
 */
@Serializable
class Shutdown(
    /** What went wrong and where, as the project's log has it. */
    val error  : String,
    /** When it did, in milliseconds since 1970-01-01 UTC. */
    val millis : Long = System.currentTimeMillis(),
)

/**
 * A project's info, as its `project.json` holds it: `project.info`.
 *
 * Change a project through the app or StarLight AI's tools: assigning to these doesn't save, and doesn't change how the
 * project runs.
 *
 * @see guide:projects#projectjson
 */
@Serializable
data class ProjectInfo (
    /**
     * The project's ID, a UUID; `String(info.id)` gives it as text, as `Projects.ofId` takes it.
     */
    @Serializable(with = UUIDSerializer::class)
    val id              : ProjectID = UUID.randomUUID(),
    /** @suppress */
    val version         : Int = 0,
    /**
     * The project's name, which `Projects.ofName` and the other APIs take.
     */
    val name            : String,
    /**
     * The script file compiled first, in the project's folder, such as `bot.js`.
     */
    val mainScript      : String,
    /**
     * The project's language: `js_neon` for NeonJS, `JS_RHINO` for Rhino, or a plugin's language's ID.
     */
    val languageId      : String,
    /**
     * Whether the project is on; scripts read it as `enabled`. To turn it on or off, call `project.setEnabled`.
     */
    var isEnabled       : Boolean,
    /**
     * Whether the user pinned the project to the top of the list; scripts read it as `pinned`.
     */
    var isPinned        : Boolean = false,
    /**
     * When the project was created, in milliseconds since 1970-01-01 UTC.
     */
    val createdMillis   : Long = System.currentTimeMillis(),
    /**
     * The allowed-event entries: event IDs, wildcards such as `starlight.*`, and exclusions starting with `!`.
     */
    val allowedEventIds : MutableSet<String> =
        hashSetOf("starlight.*"),
    /**
     * Messenger package names the project's info screen lists. StarLight doesn't choose messages by them.
     */
    val packages        : MutableSet<String> =
        hashSetOf("com.kakao.talk"),
    /**
     * The IDs of the API levels the project chose; `null` for a project from before levels, which has every API.
     */
    var apiLevels       : Set<String>? = null,
    /**
     * The key of the icon the user chose for the project in the app's list, such as `chat`; `null` when none was
     * chosen, and the list shows the first letter of the name. The app has the icons: a key it doesn't know shows as
     * none.
     *
     * @since 1.3.0
     */
    var icon            : String? = null,
    /**
     * The color of the project's icon in the app's list: the key of one of the app's colors, such as `blue`, or any
     * color as `#RRGGBB`; `null` for the app's gold.
     *
     * @since 1.3.0
     */
    var iconColor       : String? = null,
    /**
     * The error that keeps the project from running, until it is turned on again; `null` when the project runs or the
     * user turned it off.
     *
     * @since 1.3.0
     */
    var shutdown        : Shutdown? = null,
) {
    // What follows is the class as PluginCore 1.2.0 and earlier compiled it, before `icon`, `iconColor` and `shutdown`: the
    // constructor, the one Kotlin calls when arguments are left to their defaults, and `copy` with its own. A plugin
    // built against those versions calls them by these signatures, which the constructor above no longer has. They
    // are hidden from source: code compiled now gets the constructor above.

    /** @suppress */
    @Deprecated("For plugins built against PluginCore 1.2.0 or earlier.", level = DeprecationLevel.HIDDEN)
    constructor(
        id: ProjectID, version: Int, name: String, mainScript: String, languageId: String, isEnabled: Boolean,
        isPinned: Boolean, createdMillis: Long, allowedEventIds: MutableSet<String>, packages: MutableSet<String>,
        apiLevels: Set<String>?,
    ) : this(id, version, name, mainScript, languageId, isEnabled, isPinned, createdMillis, allowedEventIds, packages,
        apiLevels, null, null, null)

    /**
     * A bit of [mask] is set for each argument left to its default, the first argument's lowest.
     * @suppress
     */
    @Suppress("UNUSED_PARAMETER")
    @Deprecated("For plugins built against PluginCore 1.2.0 or earlier.", level = DeprecationLevel.HIDDEN)
    constructor(
        id: ProjectID?, version: Int, name: String?, mainScript: String?, languageId: String?, isEnabled: Boolean,
        isPinned: Boolean, createdMillis: Long, allowedEventIds: MutableSet<String>?, packages: MutableSet<String>?,
        apiLevels: Set<String>?, mask: Int, marker: kotlin.jvm.internal.DefaultConstructorMarker?,
    ) : this(
        id = if (mask and (1 shl 0) != 0) UUID.randomUUID() else id!!,
        version = if (mask and (1 shl 1) != 0) 0 else version,
        name = name!!,
        mainScript = mainScript!!,
        languageId = languageId!!,
        isEnabled = isEnabled,
        isPinned = if (mask and (1 shl 6) != 0) false else isPinned,
        createdMillis = if (mask and (1 shl 7) != 0) System.currentTimeMillis() else createdMillis,
        allowedEventIds = if (mask and (1 shl 8) != 0) hashSetOf("starlight.*") else allowedEventIds!!,
        packages = if (mask and (1 shl 9) != 0) hashSetOf("com.kakao.talk") else packages!!,
        apiLevels = if (mask and (1 shl 10) != 0) null else apiLevels,
    )

    /**
     * The copy keeps the icon, its color and the shutdown.
     * @suppress
     */
    @Deprecated("For plugins built against PluginCore 1.2.0 or earlier.", level = DeprecationLevel.HIDDEN)
    fun copy(
        id: ProjectID, version: Int, name: String, mainScript: String, languageId: String, isEnabled: Boolean,
        isPinned: Boolean, createdMillis: Long, allowedEventIds: MutableSet<String>, packages: MutableSet<String>,
        apiLevels: Set<String>?,
    ): ProjectInfo =
        copy(id, version, name, mainScript, languageId, isEnabled, isPinned, createdMillis, allowedEventIds, packages,
            apiLevels, icon, iconColor, shutdown)

    /** @suppress */
    companion object {
        /**
         * `copy` with arguments left as they are in [info]: a bit of [mask] for each, the first's lowest.
         * @suppress
         */
        @Suppress("UNUSED_PARAMETER", "FunctionName")
        @Deprecated("For plugins built against PluginCore 1.2.0 or earlier.", level = DeprecationLevel.HIDDEN)
        @JvmStatic
        fun `copy$default`(
            info: ProjectInfo, id: ProjectID?, version: Int, name: String?, mainScript: String?, languageId: String?,
            isEnabled: Boolean, isPinned: Boolean, createdMillis: Long, allowedEventIds: MutableSet<String>?,
            packages: MutableSet<String>?, apiLevels: Set<String>?, mask: Int, marker: Any?,
        ): ProjectInfo = info.copy(
            id = if (mask and (1 shl 0) != 0) info.id else id!!,
            version = if (mask and (1 shl 1) != 0) info.version else version,
            name = if (mask and (1 shl 2) != 0) info.name else name!!,
            mainScript = if (mask and (1 shl 3) != 0) info.mainScript else mainScript!!,
            languageId = if (mask and (1 shl 4) != 0) info.languageId else languageId!!,
            isEnabled = if (mask and (1 shl 5) != 0) info.isEnabled else isEnabled,
            isPinned = if (mask and (1 shl 6) != 0) info.isPinned else isPinned,
            createdMillis = if (mask and (1 shl 7) != 0) info.createdMillis else createdMillis,
            allowedEventIds = if (mask and (1 shl 8) != 0) info.allowedEventIds else allowedEventIds!!,
            packages = if (mask and (1 shl 9) != 0) info.packages else packages!!,
            apiLevels = if (mask and (1 shl 10) != 0) info.apiLevels else apiLevels,
        )
    }
}

class ProjectInfoBuilder {
    var name       : String by notNull()
    var mainScript : String by notNull()
    var languageId : String by notNull()
    /** The levels to start with; the default ones when not set. */
    var apiLevels  : Set<String>? = null
    /** The allowed-event entries to start with; `starlight.*` when not set. The events given for starting code join them. */
    var allowedEventIds: Set<String>? = null
    /** The key of the project's icon in the app's list; the first letter of its name when not set. */
    var icon       : String? = null
    /** The color of the project's icon, as a key of the app's or as `#RRGGBB`; the app's gold when not set. */
    var iconColor  : String? = null

    fun build() = ProjectInfo(
        name = name,
        mainScript = mainScript,
        languageId = languageId,
        isEnabled = false,
        apiLevels = apiLevels ?: Session.apiLevelManager.defaultLevelIds,
        icon = icon,
        iconColor = iconColor,
        //packages = packages
    ).also { info ->
        allowedEventIds?.let { ids ->
            info.allowedEventIds.clear()
            info.allowedEventIds += ids
        }
    }
}