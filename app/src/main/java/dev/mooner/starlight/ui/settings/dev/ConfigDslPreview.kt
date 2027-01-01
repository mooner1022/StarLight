package dev.mooner.starlight.ui.settings.dev

import android.content.Context
import android.content.Intent
import dev.mooner.configdsl.ConfigStructure
import dev.mooner.configdsl.Icon
import dev.mooner.configdsl.MutableDataMap
import dev.mooner.configdsl.config
import dev.mooner.configdsl.options.*
import dev.mooner.configdsl.utils.PeekType
import dev.mooner.peekalert.PeekAlert
import dev.mooner.starlight.R
import dev.mooner.starlight.plugincore.utils.TimeUtils
import dev.mooner.starlight.ui.plugins.config.PluginConfigActivity
import dev.mooner.starlight.utils.PeekLevel
import dev.mooner.starlight.utils.createSimplePeek
import dev.mooner.starlight.utils.findActivity
import dev.mooner.starlight.utils.getPackageInfo
import dev.mooner.starlight.utils.peek
import dev.mooner.starlight.utils.startConfigActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private val previewData: MutableDataMap = hashMapOf()

fun Context.startConfigDslPreview() {
    startConfigActivity(
        title = "개발자 모드",
        subTitle = "ConfigDSL 미리보기",
        struct = previewStructure(),
        saved = previewData,
        onValueUpdated = { parentId, id, _, jsonValue ->
            previewData.getOrPut(parentId) { hashMapOf() }[id] = jsonValue
        },
    )
}

/** Opens the plugin settings screen on a made-up plugin: there is no other way to see it without a plugin. */
private fun Context.startPluginScreenSample(sample: String) =
    startActivity(Intent(this, PluginConfigActivity::class.java).putExtra(PluginConfigActivity.EXTRA_SAMPLE, sample))

private const val SAMPLE_FACES = "faces"
private const val SAMPLE_PLAIN = "plain"
private const val SAMPLE_BROKEN = "broken"

private val sampleConnected = MutableStateFlow(true)

/**
 * The settings of a made-up plugin that keeps a connection, for [PluginConfigActivity]. As [SAMPLE_FACES] its
 * categories about the connection are marked as status, so the screen has its two faces; otherwise none is, and
 * everything is on the one page a plugin's settings always were.
 */
internal fun pluginScreenSample(sample: String): ConfigStructure =
    if (sample == SAMPLE_BROKEN) brokenPluginSample() else connectionPluginSample(sample)

/**
 * The settings of a plugin whose every piece of code fails. The screen has to stay, the rows beside the failing ones
 * have to go on, and what is changed has to be saved all the same.
 */
private fun brokenPluginSample(): ConfigStructure = config {
    fun fail(what: String): Nothing = throw IllegalStateException("$what 실패 (미리보기)")
    category {
        id = "bindings"
        title = "갱신"
        flags = CategoryConfigOption.FLAG_STATUS
        items {
            info {
                id = "ticker_ok"
                title = "정상 갱신"
                description = "옆의 항목이 실패해도 계속 바뀌어야 해요"
                icon = Icon.TIMER
                bindValue(1.seconds) { "${System.currentTimeMillis() / 1000 % 1000}" }
            }
            info {
                id = "ticker_broken"
                title = "항상 실패하는 갱신"
                description = "값이 비어 있어요"
                icon = Icon.ERROR
                bindValue(1.seconds) { fail("주기 갱신") }
            }
            info {
                id = "ticker_flaky"
                title = "가끔 실패하는 갱신"
                description = "세 번에 두 번 실패하고, 다음 주기에 다시 읽어요"
                icon = Icon.REFRESH
                var calls = 0
                bindValue(1.seconds) { if (++calls % 3 != 0) fail("주기 갱신") else "${calls / 3}번째 값" }
            }
            info {
                id = "flow_broken"
                title = "도중에 끝나는 흐름"
                description = "첫 값을 보인 뒤 실패해요"
                icon = Icon.ERROR
                bindValue(flow { emit("첫 값"); delay(1.seconds); fail("흐름") })
            }
            info {
                id = "info_listener"
                title = "실패하는 누름"
                description = "눌러도 화면이 남아 있어야 해요"
                icon = Icon.ERROR
                setOnClickListener { _ -> fail("누름") }
            }
            button {
                id = "button_listener"
                title = "실패하는 버튼"
                icon = Icon.ERROR
                setOnClickListener { _ -> fail("버튼") }
            }
            button {
                id = "button_confirm"
                title = "확인 문구가 실패하는 버튼"
                description = "묻지 못했으니 아무 일도 하지 않아요"
                icon = Icon.ERROR
                confirm { fail("확인 문구") }
                action { peek("실행되면 안 돼요", PeekType.ERROR) }
            }
            button {
                id = "button_action"
                title = "실패하는 동작"
                icon = Icon.ERROR
                action { delay(300.milliseconds); fail("동작") }
            }
        }
    }
    category {
        id = "values"
        title = "값"
        items {
            toggle {
                id = "rule_source"
                title = "표시 규칙이 보는 값"
                description = "바꾸면 아래 규칙이 실패해요. 저장 버튼은 나와야 해요."
                defaultValue = false
                icon = Icon.SETTINGS
            }
            info {
                id = "rule_broken"
                title = "규칙이 실패하는 항목"
                description = "규칙이 실패하면 보이는 채로 둬요"
                icon = Icon.ERROR
                visibleWhen("rule_source") { fail("표시 규칙") }
            }
            toggle {
                id = "toggle_listener"
                title = "실패하는 리스너"
                description = "리스너가 실패해도 값은 저장돼야 해요"
                defaultValue = false
                icon = Icon.ERROR
                setOnValueChangedListener { _, _ -> fail("토글 리스너") }
            }
        }
    }
}

private fun connectionPluginSample(sample: String): ConfigStructure = config {
    val status = if (sample == SAMPLE_FACES) CategoryConfigOption.FLAG_STATUS else CategoryConfigOption.FLAG_NONE
    category {
        id = "control"
        title = "연결"
        flags = status
        items {
            info {
                id = "state"
                title = "상태"
                icon = Icon.INFO
                bind(sampleConnected.map { if (it) InfoState("연결됨", OptionStatus.OK) else InfoState("중지됨") })
                bindDescription(1.seconds) { "계정: 별빛 (1024)\n전달한 이벤트: ${System.currentTimeMillis() / 1000 % 1000}" }
            }
            info {
                id = "ping"
                title = "핑"
                description = "1초마다 바뀌어요"
                icon = Icon.TIMER
                bindValue(1.seconds) { "${(20..90).random()}ms" }
            }
            button {
                id = "toggle_connection"
                title = "연결 끊기"
                icon = Icon.POWER
                bindTitle(sampleConnected.map { if (it) "연결 끊기" else "연결" })
                action {
                    delay(600.milliseconds)
                    sampleConnected.value = !sampleConnected.value
                    peek(if (sampleConnected.value) "연결됨" else "연결 끊김", PeekType.SUCCESS)
                }
            }
            button {
                id = "reconnect"
                title = "다시 연결"
                icon = Icon.REFRESH
                action {
                    delay(1.seconds)
                    sampleConnected.value = true
                    peek("연결됨", PeekType.SUCCESS)
                }
            }
            toggle {
                id = "auto_start"
                title = "자동 연결"
                description = "플러그인이 켜지면 바로 연결해요."
                defaultValue = true
                icon = Icon.POWER
            }
        }
    }
    category {
        id = "sending"
        title = "전송"
        flags = status
        items {
            string {
                id = "prefix"
                title = "접두사"
                description = "보내는 메시지 앞에 붙여요."
                hint = "예: [봇]"
                icon = Icon.SEND
            }
            textList {
                id = "sendable_rooms"
                title = "전송 가능한 방"
                description = "StarLight 시작 후 알림을 받은 방에만 보낼 수 있어요."
                icon = Icon.SEND
                copyable = true
                lines = listOf("개발자 테스트방 (18273645)", "StarLight 공식 채널 (90817263)")
            }
        }
    }
    category {
        id = "account"
        title = "계정"
        items {
            string {
                id = "self_id"
                title = "내 사용자 ID"
                description = "비워 두면 데이터베이스에서 찾아요."
                icon = Icon.KEY
            }
            string {
                id = "self_name"
                title = "내 이름"
                description = "비워 두면 데이터베이스의 이름을 사용해요."
                icon = Icon.ACCOUNT_BOX
            }
        }
    }
    category {
        id = "logging"
        title = "로그"
        items {
            toggle {
                id = "log_events"
                title = "이벤트 로그 표시"
                description = "프로젝트에 전달하는 모든 이벤트를 로그에 남겨요."
                defaultValue = false
                icon = Icon.LIST_BULLETED
            }
            toggle {
                id = "verbose"
                title = "디버그 로그"
                defaultValue = false
                icon = Icon.DEVELOPER_MODE
            }
        }
    }
}

private fun Context.previewStructure(): ConfigStructure = config {
    val accent = getColor(R.color.main_bright)
    category {
        id = "plugin_screen"
        title = "플러그인 화면 · 상태와 설정"
        textColor = accent
        items {
            button {
                id = "plugin_screen_faces"
                title = "상태와 설정이 나뉜 화면"
                description = "카테고리에 FLAG_STATUS를 단 플러그인"
                icon = Icon.LAYERS
                action { context.startPluginScreenSample(SAMPLE_FACES) }
            }
            button {
                id = "plugin_screen_plain"
                title = "표식이 없는 화면"
                description = "같은 구조를 표식 없이, 지금까지의 플러그인처럼"
                icon = Icon.SETTINGS
                action { context.startPluginScreenSample(SAMPLE_PLAIN) }
            }
            button {
                id = "plugin_screen_broken"
                title = "코드가 모두 실패하는 화면"
                description = "갱신, 누름, 표시 규칙이 예외를 던지는 플러그인"
                icon = Icon.ERROR
                action { context.startPluginScreenSample(SAMPLE_BROKEN) }
            }
        }
    }
    category {
        id = "peeks"
        title = "알림 · peek"
        textColor = accent
        items {
            button {
                id = "peek_info"
                title = "정보"
                description = "방금 한 일에 대한 짧은 안내"
                icon = Icon.INFO
                action { peek("프로젝트 컴파일이 완료된 후 사용할 수 있어요.") }
            }
            button {
                id = "peek_success"
                title = "성공"
                icon = Icon.CHECK_CIRCLE
                action { peek("설정을 저장했어요.", PeekType.SUCCESS) }
            }
            button {
                id = "peek_warning"
                title = "경고"
                description = "놓치면 안 되는 알림은 더 오래 떠 있어요"
                icon = Icon.BATTERY_ALERT
                action { context.peek("아직 프로젝트가 컴파일 되지 않았어요.", PeekLevel.WARNING) }
            }
            button {
                id = "peek_error"
                title = "오류"
                icon = Icon.ERROR
                action { peek("설정 값이 올바르지 않아요.", PeekType.ERROR) }
            }
            button {
                id = "peek_titled"
                title = "제목과 버튼이 있는 오류"
                description = "컴파일 실패, 스크립트 오류"
                icon = Icon.ERROR
                action {
                    context.findActivity()?.createSimplePeek(
                        title = "example 컴파일 실패",
                        text = "org.mozilla.javascript.EvaluatorException: missing ; before statement (example.js#12)",
                        level = PeekLevel.ERROR,
                    ) {
                        action("자세히") { setOnActionListener { hide() } }
                    }?.peek()
                }
            }
            button {
                id = "peek_deck"
                title = "연달아 4개"
                description = "가장 새 알림이 앞에, 이전 알림은 뒤로 겹쳐요"
                icon = Icon.LAYERS
                action {
                    val levels = listOf(PeekLevel.INFO, PeekLevel.WARNING, PeekLevel.ERROR, PeekLevel.SUCCESS)
                    for ((index, level) in levels.withIndex()) {
                        context.peek("${index + 1}번째 알림", level, PeekAlert.Position.Top)
                        delay(350.milliseconds)
                    }
                }
            }
        }
    }
    category {
        id = "info"
        title = "정보 행 · info"
        textColor = accent
        items {
            info {
                id = "version"
                title = "앱 버전"
                description = "길게 눌러 복사해요"
                icon = Icon.STAR
                iconTintColor = accent
                value = getPackageInfo().versionName
                copyable = true
            }
            info {
                id = "status_ok"
                title = "상태 OK"
                icon = Icon.CHECK_CIRCLE
                value = "정상"
                status = OptionStatus.OK
            }
            info {
                id = "status_warning"
                title = "상태 WARNING"
                icon = Icon.BATTERY_ALERT
                value = "확인 필요"
                status = OptionStatus.WARNING
            }
            info {
                id = "status_error"
                title = "상태 ERROR"
                icon = Icon.POWER
                value = "꺼짐"
                status = OptionStatus.ERROR
            }
            info {
                id = "clickable"
                title = "누를 수 있는 정보 행"
                description = "onClick이 있을 때만 리플이 생겨요"
                icon = Icon.INFO
                value = "열기"
                setOnClickListener { view ->
                    view.context.peek("info 행을 눌렀어요")
                }
            }
        }
    }
    category {
        id = "live"
        title = "실시간 갱신 · bind"
        textColor = accent
        items {
            info {
                id = "clock"
                title = "현재 시각"
                icon = Icon.ACCESS_TIME
                bindValue(every = 1.seconds) { TimeUtils.formatMillis(System.currentTimeMillis(), "HH:mm:ss") }
            }
            info {
                id = "connection"
                title = "가짜 연결 상태"
                description = "3초마다 연결 중 → 연결됨 → 끊김"
                icon = Icon.LINK
                bind(fakeConnection())
            }
            button {
                id = "uptime"
                title = "화면을 연 지"
                icon = Icon.TIMER
                val openedAt = System.currentTimeMillis()
                bindDescription(every = 1.seconds) { "${(System.currentTimeMillis() - openedAt) / 1000}초 지났어요" }
            }
        }
    }
    category {
        id = "actions"
        title = "버튼 · action / confirm / style"
        textColor = accent
        items {
            button {
                id = "action_basic"
                title = "2초 걸리는 작업"
                description = "실행하는 동안 아이콘 자리에 로딩이 돌아요"
                icon = Icon.CLOUD_DOWNLOAD
                action {
                    delay(2.seconds)
                    peek("작업을 마쳤어요", PeekType.SUCCESS)
                }
            }
            button {
                id = "action_input"
                title = "입력 받기"
                description = "input()"
                icon = Icon.EDIT
                action {
                    val name = input("이름 입력", hint = "이름") ?: return@action
                    peek("입력한 값: $name")
                }
            }
            button {
                id = "action_select"
                title = "목록에서 고르기"
                description = "select()"
                icon = Icon.CHECK
                action {
                    val channels = listOf("일반", "공지", "로그")
                    val index = select("채널 선택", channels) ?: return@action
                    peek("${channels[index]} 채널을 골랐어요")
                }
            }
            button {
                id = "action_confirm"
                title = "작업 중간에 확인 받기"
                description = "confirm()"
                icon = Icon.INFO
                action {
                    peek(if (confirm("확인", "계속 진행할까요?")) "진행했어요" else "취소했어요")
                }
            }
            button {
                id = "action_error"
                title = "실패하는 작업"
                description = "예외가 나도 앱이 꺼지지 않고 알림으로 알려줘요"
                icon = Icon.ERROR
                action {
                    delay(500.milliseconds)
                    error("테스트 예외: 서버에 연결할 수 없어요")
                }
            }
            button {
                id = "style_primary"
                title = "PRIMARY 스타일"
                icon = Icon.STAR
                style = ButtonStyle.PRIMARY
                action { peek("PRIMARY 버튼을 눌렀어요") }
            }
            button {
                id = "style_danger"
                title = "DANGER 스타일 + confirm"
                description = "누르면 먼저 확인을 받아요. 실제로 지우는 건 없어요"
                icon = Icon.DELETE_SWEEP
                style = ButtonStyle.DANGER
                confirm("정말 실행할까요?")
                action { peek("확인 후 실행했어요", PeekType.SUCCESS) }
            }
        }
    }
    category {
        id = "progress"
        title = "진행 표시 · progress"
        textColor = accent
        items {
            val task = MutableStateFlow(ProgressState(0, 3, "대기 중"))
            progress {
                id = "task_progress"
                title = "단계별 작업"
                description = "아래 버튼으로 시작해요"
                icon = Icon.LIST_BULLETED
                bind(task)
            }
            button {
                id = "run_task"
                title = "작업 실행"
                description = "준비(진행률 모름) → 3단계 진행"
                icon = Icon.REFRESH
                action {
                    task.value = ProgressState.indeterminate("준비 중")
                    delay(1500.milliseconds)
                    for (step in 1..3) {
                        task.value = ProgressState(step - 1, 3, "$step / 3 단계")
                        delay(1.seconds)
                    }
                    task.value = ProgressState(3, 3, "완료")
                    peek("모든 단계를 마쳤어요", PeekType.SUCCESS)
                }
            }
            progress {
                id = "storage"
                title = "저장 공간"
                description = "값을 정해서 보여주는 고정 진행률"
                icon = Icon.ARCHIVE
                progress = 72
                label = "7.2 / 10 GB"
            }
        }
    }
    category {
        id = "lists"
        title = "텍스트 목록 · textList"
        textColor = accent
        items {
            textList {
                id = "allowed_ips"
                title = "허용된 IP"
                description = "길게 눌러 한 줄씩 복사해요"
                icon = Icon.LINK
                lines = listOf("192.168.0.10", "192.168.0.24", "10.0.2.2")
                monospace = true
                copyable = true
            }
            textList {
                id = "recent_access"
                title = "최근 접속"
                description = "2초마다 새 접속이 추가돼요 (최대 8개)"
                icon = Icon.ACCESS_TIME
                maxVisible = 4
                monospace = true
                bind(fakeAccessLog())
            }
            textList {
                id = "blocked_ips"
                title = "차단된 IP"
                icon = Icon.LOCK
                emptyText = "차단된 주소가 없어요"
            }
        }
    }
    category {
        id = "select"
        title = "선택 · choice / multiChoice / visibleWhen"
        textColor = accent
        items {
            choice {
                id = "mode"
                title = "모드"
                description = "고른 항목의 key가 저장돼요"
                icon = Icon.SETTINGS
                option("basic", "기본")
                option("advanced", "고급")
                option("custom", "직접 지정")
            }
            info {
                id = "advanced_hint"
                title = "고급 모드 안내"
                description = "모드가 '고급'일 때만 보여요"
                icon = Icon.INFO
                value = "고급"
                status = OptionStatus.WARNING
                visibleWhen("mode", "advanced")
            }
            multiChoice {
                id = "channels"
                title = "채널"
                description = "모드가 '직접 지정'일 때만 보여요. 누르면 시트에서 여러 개를 골라요"
                icon = Icon.LIST_BULLETED
                option("general", "일반")
                option("notice", "공지")
                option("log", "로그")
                defaultKeys = setOf("general")
                visibleWhen("mode", "custom")
            }
            toggle {
                id = "show_extra"
                title = "추가 항목 보이기"
                icon = Icon.LAYERS
            }
            info {
                id = "extra"
                title = "추가 항목"
                description = "토글이 켜져 있을 때만 보여요"
                icon = Icon.LAYERS
                visibleWhen("show_extra", true)
            }
        }
    }
    category {
        id = "dev_only"
        title = "개발자 모드 전용"
        textColor = accent
        flags = CategoryConfigOption.FLAG_DEV_MODE_ONLY
        items {
            info {
                id = "dev_only_info"
                title = "FLAG_DEV_MODE_ONLY"
                description = "개발자 모드가 꺼져 있으면 이 카테고리가 통째로 숨겨져요"
                icon = Icon.DEVELOPER_MODE
                value = "보임"
                status = OptionStatus.OK
            }
        }
    }
}

private fun fakeAccessLog(): Flow<List<String>> = flow {
    val entries = ArrayDeque<String>()
    var index = 1
    while (true) {
        val time = TimeUtils.formatMillis(System.currentTimeMillis(), "HH:mm:ss")
        entries.addFirst("$time  172.16.0.${index++}")
        if (entries.size > 8)
            entries.removeLast()
        emit(entries.toList())
        delay(2.seconds)
    }
}

private fun fakeConnection(): Flow<InfoState> = flow {
    val states = listOf(
        InfoState(null, OptionStatus.LOADING),
        InfoState("연결됨", OptionStatus.OK),
        InfoState("끊김", OptionStatus.ERROR),
    )
    var index = 0
    while (true) {
        emit(states[index++ % states.size])
        delay(3.seconds)
    }
}
