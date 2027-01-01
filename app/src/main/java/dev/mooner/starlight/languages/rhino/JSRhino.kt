package dev.mooner.starlight.languages.rhino

import androidx.core.net.toUri
import com.faendir.rhino_android.AndroidContextFactory
import com.faendir.rhino_android.RhinoAndroidHelper
import dev.mooner.configdsl.ConfigStructure
import dev.mooner.configdsl.Icon
import dev.mooner.configdsl.config
import dev.mooner.configdsl.options.seekbar
import dev.mooner.configdsl.options.spinner
import dev.mooner.configdsl.options.toggle
import dev.mooner.starlight.BuildConfig
import dev.mooner.starlight.languages.EntryPoints
import dev.mooner.starlight.languages.ScriptHostPolicy
import dev.mooner.starlight.languages.ScriptJson
import dev.mooner.starlight.script.errors.UncaughtErrors
import dev.mooner.starlight.plugincore.RuntimeClassLoader
import dev.mooner.starlight.plugincore.Session
import dev.mooner.starlight.plugincore.api.Api
import dev.mooner.starlight.plugincore.api.InstanceType
import dev.mooner.starlight.plugincore.config.GlobalConfig
import dev.mooner.starlight.plugincore.language.Language
import dev.mooner.starlight.plugincore.logger.LoggerFactory
import dev.mooner.starlight.plugincore.project.Project
import dev.mooner.starlight.plugincore.translation.Locale
import dev.mooner.starlight.plugincore.translation.translate
import dev.mooner.starlight.plugincore.utils.currentThread
import dev.mooner.starlight.plugincore.utils.getStarLightDirectory
import dev.mooner.starlight.plugincore.utils.verboseTranslated
import dev.mooner.starlight.utils.callPlugin
import dev.mooner.starlight.utils.toURI
import org.mozilla.javascript.*
import org.mozilla.javascript.Function
import org.mozilla.javascript.commonjs.module.Require
import org.mozilla.javascript.commonjs.module.RequireBuilder
import org.mozilla.javascript.commonjs.module.provider.SoftCachingModuleScriptProvider
import java.io.File
import java.net.URI

private val LOG = LoggerFactory.logger {  }

class JSRhino: Language() {

    override val id: String = "JS_RHINO"

    override val name: String = "JS(RhinoJS)"

    override val fileExtension: String = "js"

    override val requireRelease: Boolean = true

    override val configStructure: ConfigStructure = configs

    override val defaultCode: String = """
            %HEADER%
            %BODY%
        """.trimIndent()

    internal fun enterContext(): Context {
        val config = getLanguageConfig()
        val optLevel = if (BuildConfig.SCRIPT_JIT && config.getBoolean(CONF_OPTIMIZE_CODE, false))
            config.getInt(CONF_OPTIMIZATION_LEVEL, DEF_OPTIMIZATION_LEVEL)
        else
            -1

        val context = createAndroidHelper().enterContext().apply {
            optimizationLevel = optLevel
            languageVersion = configuredLanguageVersion()
            wrapFactory = PrimitiveWrapFactory()
        }
        //context.applicationClassLoader =
        //    RuntimeClassLoader(currentThread.contextClassLoader)
        return context
    }

    // Overrides the helper to set classloader as RuntimeClassLoader
    internal fun configuredLanguageVersion(): Int =
        getLanguageConfig().getInt(CONF_LANG_VERSION)?.let(::indexToVersion) ?: LANG_DEF_VERSION

    private fun createAndroidHelper(): RhinoAndroidHelper {
        return object : RhinoAndroidHelper(File(System.getProperty("java.io.tmpdir", "."), "classes")) {
            override fun createAndroidContextFactory(cacheDirectory: File?): AndroidContextFactory {
                val classLoader = RuntimeClassLoader(currentThread.contextClassLoader)
                return object : AndroidContextFactory(cacheDirectory, classLoader) {

                    // Every context, including those that run callbacks on other threads, comes from here. Those get
                    // the script's language and values too, or a listener would see a Java string where the script
                    // compares a JS one (`msg.content === "!hi"` false), and a BigInt as a Java object.
                    override fun makeContext(): Context =
                        super.makeContext().also { cx ->
                            cx.languageVersion = configuredLanguageVersion()
                            cx.wrapFactory = PrimitiveWrapFactory()
                            if (ScriptHostPolicy.isEnabled)
                                PrimitiveWrapFactory.restrictContext(cx)
                        }

                    override fun hasFeature(cx: Context?, featureIndex: Int): Boolean {
                        return when(featureIndex) {
                            Context.FEATURE_ENABLE_JAVA_MAP_ACCESS ->
                                true
                            else ->
                                super.hasFeature(cx, featureIndex)
                        }
                    }
                }
            }
        }
    }

    override fun compile(code: String, apis: List<Api<*>>, project: Project?, classLoader: ClassLoader?): Any =
        enterContext().use { context ->
            val global = project?.let { RhinoGlobalObject(context, it) }
            val scope = if (global != null)
                context.initStandardObjects(global)
            else
                context.initStandardObjects(ImporterTopLevel(context))
            // setTimeout, toast, repeat, console and the rest, once the standard objects they build on exist.
            global?.installGlobals()

            var importLines: StringBuilder? = null
            val ownConsts = if (project != null) topLevelConsts(code, context.languageVersion) else emptySet()
            // API objects that keep script data take the scope's own JSON as they are made.
            ScriptJson.providing(RhinoJson(scope)) {
                for (api in apis) {
                    // Rhino refuses a top-level `const` of a name the global already has ("redeclaration of var"). The
                    // script's own wins, as a `var` or `let` of the name would, so a script that names something after
                    // an API added later still compiles.
                    if (api.instanceType == InstanceType.OBJECT && api.name in ownConsts) {
                        project?.logger?.d(translate {
                            Locale.ENGLISH { "The script declares its own const ${api.name}, so the API of that name is left out" }
                            Locale.KOREAN  { "스크립트가 const ${api.name}을(를) 직접 선언해서 같은 이름의 API는 넣지 않았어요" }
                        })
                        continue
                    }
                    when (api.instanceType) {
                        InstanceType.CLASS -> {
                            val line = "const ${api.name} = Packages.${api.instanceClass.name};\n"
                            if (importLines == null)
                                importLines = StringBuilder(line)
                            else
                                importLines!!.append(line)
                        }
                        InstanceType.OBJECT -> {
                            if (project == null)
                                continue
                            // An API that fails to make its object, as one of a plugin, is left out; the script
                            // compiles without it, and one that uses it fails on the name, with this in the log.
                            callPlugin({ project.logger.e(translate {
                                    Locale.ENGLISH { "API '${api.name}' couldn't be loaded and is left out: $it" }
                                    Locale.KOREAN  { "API '${api.name}'을(를) 불러오지 못해 빼고 컴파일해요: $it" }
                                }) }) {
                                scope.put(api.name, scope, api.getInstance(project))
                            }
                        }
                    }
                }
            }
            if (importLines != null)
                context.evaluateString(scope, importLines.toString(), "import", 1, null)

            val langConf = getLanguageConfig()
            if (langConf.getBoolean("load_ext_modules", true)) {
                LOG.verboseTranslated {
                    Locale.ENGLISH { "[Load external modules] Option enabled" }
                    Locale.KOREAN  { "[외부 모듈 로드] 설정 활성화됨" }
                }
                val isSandboxed = langConf.getBoolean(CONF_EXT_MODULE_SANDBOX, DEF_EXT_MODULE_SANDBOX)
                val require = initRequire(context, scope, isSandboxed, project)
                require.install(scope)
            }

            context.evaluateString(scope, code, project?.info?.name ?: name, 1, null)
            if (project != null) {
                EntryPoints.report(project, code, exportsOnly = false) { name -> scope.get(name, scope) is Function }
                UncaughtErrors.watch(project, rhinoUncaughtHandler(scope, ::enterContext))
            }
            scope
        }

    override fun release(scope: Any) {
        try {
            Context.exit()
        } catch (e: IllegalStateException) {
            LOG.verboseTranslated {
                Locale.ENGLISH { "Failed to release engine scope: $e" }
                Locale.KOREAN  { "엔진 스코프를 release 하지 못했습니다: $e" }
            }
        }
    }

    override fun callFunction(
        scope: Any,
        functionName: String,
        args: Array<out Any>
    ): Any? {
        val rhino = scope as Scriptable
        val context = enterContext()
        val function = rhino.get(functionName, scope)
        if (function == Scriptable.NOT_FOUND || function !is Function) {
            LOG.verboseTranslated {
                Locale.ENGLISH { "WARN: Unable to locate function: $functionName" }
                Locale.KOREAN  { "경고: 일치하는 함수를 찾을 수 없음: $functionName" }
            }
            return null
        }
        context.errorReporter = defaultErrorReporter
        return function.call(context, scope, scope, args)
    }

    override fun eval(code: String, options: Map<String, String>): Any {
        val allowJavaAccess   = options["allowJavaAccess"]?.toBoolean() ?: true
        val allowApiAccess    = options["allowApiAccess"]?.toBoolean() ?: false
        val optimizationLevel = options["optimizationLevel"]?.toIntOrNull() ?: 0
        val langVersionIndex  = options["langVersion"]?.toIntOrNull() ?: 9

        return createAndroidHelper().enterContext().apply {
            this.optimizationLevel = if (BuildConfig.SCRIPT_JIT) optimizationLevel else -1
            languageVersion = indexToVersion(langVersionIndex)
            wrapFactory = PrimitiveWrapFactory()
        }.use { context ->
            val scope = if (!allowJavaAccess) {
                // Restricted builds set their class shutter when the context is made, and Rhino refuses to
                // replace it. The safe standard objects below leave out Java packages either way.
                try {
                    context.setClassShutter { false }
                } catch (_: SecurityException) {
                }
                context.initSafeStandardObjects()
            } else
                context.initStandardObjects(ImporterTopLevel(context))

            if (allowJavaAccess && allowApiAccess) {
                val apis = Session.apiManager.getApis()
                for (api in apis) {
                    if (api.instanceType == InstanceType.OBJECT)
                        continue
                    context.evaluateString(
                        scope,
                        "const ${api.name} = Packages.${api.instanceClass.name};",
                        "import",
                        1,
                        null
                    )
                }
            }
            context.evaluateString(scope, code, "eval", 0, null)
        }
    }

    private fun indexToVersion(index: Int): Int {
        return when(index) {
            0 -> Context.VERSION_1_0
            1 -> Context.VERSION_1_1
            2 -> Context.VERSION_1_2
            3 -> Context.VERSION_1_3
            4 -> Context.VERSION_1_4
            5 -> Context.VERSION_1_5
            6 -> Context.VERSION_1_6
            7 -> Context.VERSION_1_7
            8 -> Context.VERSION_1_8
            9 -> Context.VERSION_ES6
            10 -> Context.VERSION_DEFAULT
            else -> LANG_DEF_VERSION
        }
    }

    private fun initRequire(context: Context, scope: Scriptable, sandboxed: Boolean, project: Project?): Require {
        fun parseUri(path: String): URI =
            "file://${path}/".toUri().toURI()

        val requirePath: MutableList<File> = arrayListOf()
        if (GlobalConfig.category("project").getBoolean("load_global_libraries", false))
            getStarLightDirectory()
                .resolve("modules")
                .let(requirePath::add)

        project?.directory?.let(requirePath::add)

        val scriptProvider = SoftCachingModuleScriptProvider(
            NestedModuleSourceProvider(
                requirePath
                    .map(File::getPath)
                    .map(::parseUri),
                null
            )
        )

        return RequireBuilder()
            .setModuleScriptProvider(scriptProvider)
            .setSandboxed(sandboxed)
            .createRequire(context, scope)
    }

    companion object {

        private const val T = "JS-라이노"

        private const val CONF_OPTIMIZE_CODE = "optimize_code"
        private const val CONF_OPTIMIZATION_LEVEL = "optimization_level"
        private const val CONF_LANG_VERSION = "js_version"
        private const val CONF_EXT_MODULE_SANDBOX = "load_ext_module_sandbox"
        private const val LANG_DEF_VERSION = Context.VERSION_ES6
        private const val DEF_OPTIMIZATION_LEVEL = 1
        private const val DEF_EXT_MODULE_SANDBOX = true

        private val defaultErrorReporter = object : ErrorReporter {
            override fun warning(
                message: String?,
                sourceName: String?,
                line: Int,
                lineSource: String?,
                lineOffset: Int
            ) {
                LOG.warn { "$sourceName#$line: $message" }
            }

            override fun error(
                message: String?,
                sourceName: String?,
                line: Int,
                lineSource: String?,
                lineOffset: Int
            ) {
                LOG.error { "$sourceName#$line: $message" }
            }

            override fun runtimeError(
                message: String?,
                sourceName: String?,
                line: Int,
                lineSource: String?,
                lineOffset: Int
            ): EvaluatorException {
                LOG.error { "runtime $sourceName#$line: $message" }
                return EvaluatorException(message, sourceName, line, lineSource, lineOffset)
            }
        }

        private val configs = config {
            category {
                id = "JS_RHINO"
                title = T
                textColor = color { "#FFC069" }
                items {
                    toggle {
                        id = CONF_OPTIMIZE_CODE
                        title = translate {
                            Locale.ENGLISH { "Optimize code" }
                            Locale.KOREAN  { "코드 최적화" }
                        }
                        description = translate {
                            Locale.ENGLISH { "Optimizes the code when it is compiled. Compiling takes longer, but scripts run faster." }
                            Locale.KOREAN  { "코드를 컴파일 과정에서 최적화합니다. 컴파일 속도가 느려지지만 실행 속도가 빨라집니다." }
                        }
                        defaultValue = false
                        icon = Icon.CHECK
                    }
                    seekbar {
                        id = CONF_OPTIMIZATION_LEVEL
                        title = translate {
                            Locale.ENGLISH { "Optimization level" }
                            Locale.KOREAN  { "최적화 레벨" }
                        }
                        dependency = CONF_OPTIMIZE_CODE
                        min = 1
                        max = 9
                        icon = Icon.COMPRESS
                        defaultValue = DEF_OPTIMIZATION_LEVEL
                    }
                    toggle {
                        id = "load_ext_modules"
                        title = translate {
                            Locale.ENGLISH { "Load external modules" }
                            Locale.KOREAN  { "외부 모듈 로드" }
                        }
                        description = translate {
                            Locale.ENGLISH { "Loads the modules in the project folder when it is compiled." }
                            Locale.KOREAN  { "컴파일 시 프로젝트 폴더 내의 모듈을 로드합니다." }
                        }
                        defaultValue = true
                        icon = Icon.FOLDER
                    }
                    toggle {
                        id = CONF_EXT_MODULE_SANDBOX
                        dependency = "load_ext_modules"
                        title = translate {
                            Locale.ENGLISH { "Load in a sandbox" }
                            Locale.KOREAN  { "샌드박스 환경에서 로드" }
                        }
                        description = translate {
                            Locale.ENGLISH { "Runs the modules in /modules in a sandbox." }
                            Locale.KOREAN  { "/modules 폴더 내의 모듈을 샌드박스 환경에서 실행합니다." }
                        }
                        defaultValue = DEF_EXT_MODULE_SANDBOX
                        icon = Icon.LOCK
                    }
                    spinner {
                        id = CONF_LANG_VERSION
                        title = translate {
                            Locale.ENGLISH { "JS version" }
                            Locale.KOREAN  { "JS 버전" }
                        }
                        items = listOf(
                            "JavaScript 1.0",
                            "JavaScript 1.1",
                            "JavaScript 1.2",
                            "JavaScript 1.3",
                            "JavaScript 1.4",
                            "JavaScript 1.5",
                            "JavaScript 1.6",
                            "JavaScript 1.7",
                            "JavaScript 1.8",
                            "ECMAScript 6 (ES6)",
                            "DEFAULT",
                        )
                        icon = Icon.LAYERS
                        defaultIndex = 9
                    }
                }
            }
        }
    }
}

/**
 * The handler that calls the script's top-level `onUncaughtError`, or null when it has none. It enters a context with
 * [enter] for each call, as the thread that reports may have none. Rhino doesn't report rejected Promises, and what the
 * function returns isn't looked at.
 */
internal fun rhinoUncaughtHandler(scope: Scriptable, enter: () -> Context): UncaughtErrors.Handler? {
    val function = scope.get(UncaughtErrors.FUNCTION, scope) as? Function
        ?: return null
    return UncaughtErrors.Handler { error, origin, source, args ->
        val cx = enter()
        try {
            val detail = cx.newObject(scope)
            ScriptableObject.putProperty(detail, "source", source)
            ScriptableObject.putProperty(detail, "args",
                cx.newArray(scope, Array<Any?>(args.size) { Context.javaToJS(args[it], scope) }))
            function.call(cx, scope, scope, arrayOf(scriptErrorOf(cx, scope, error), origin, detail))
        } finally {
            Context.exit()
        }
        true
    }
}

/** [error] as the script would have caught it: the value it threw, a JS error for Rhino's own, or the Java exception. */
private fun scriptErrorOf(cx: Context, scope: Scriptable, error: Throwable): Any? {
    val thrown = generateSequence(error) { it.cause.takeIf { cause -> cause !== it } }
        .take(8)
        .firstOrNull { it is JavaScriptException || it is EcmaError || it is WrappedException }
    val value: Any? = when (thrown) {
        is JavaScriptException -> thrown.value
        is EcmaError -> {
            val name = thrown.name.takeIf { ScriptableObject.getProperty(scope, it) is Function } ?: "Error"
            cx.newObject(scope, name, arrayOf(thrown.errorMessage))
        }
        is WrappedException -> thrown.wrappedException
        else -> error
    }
    return Context.javaToJS(value, scope)
}
