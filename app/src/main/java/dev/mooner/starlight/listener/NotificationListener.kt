/*
 * NotificationListener.kt created by Minki Moon(mooner1022)
 * Copyright (c) mooner1022. all rights reserved.
 * This code is licensed under the GNU General Public License v3.0.
 */

package dev.mooner.starlight.listener

import android.app.Notification
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.widget.Toast
import androidx.core.app.NotificationCompat.EXTRA_TEXT
import androidx.core.app.NotificationCompat.EXTRA_TITLE
import dev.mooner.starlight.PACKAGE_KAKAO_TALK
import dev.mooner.starlight.core.ApplicationSession
import dev.mooner.starlight.listener.chat.ChatRoomImpl
import dev.mooner.starlight.listener.chat.ChatSessions
import dev.mooner.starlight.listener.chat.OwnReads
import dev.mooner.starlight.listener.chat.RoomKey
import dev.mooner.starlight.listener.chat.SessionManager
import dev.mooner.starlight.listener.chat.threadId
import dev.mooner.starlight.listener.event.Api2CommandEvent
import dev.mooner.starlight.listener.event.Api2MessageEvent
import dev.mooner.starlight.listener.event.Api2NotificationPostedEvent
import dev.mooner.starlight.listener.event.Api2NotificationRemovedEvent
import dev.mooner.starlight.listener.event.LegacyEvent
import dev.mooner.starlight.listener.event.OnNotificationPostedEvent
import dev.mooner.starlight.listener.event.OnNotificationRemovedEvent
import dev.mooner.starlight.listener.event.ProjectOnMessageDeleteEvent
import dev.mooner.starlight.listener.event.ProjectOnMessageEditEvent
import dev.mooner.starlight.listener.event.ProjectOnMessageEvent
import dev.mooner.starlight.listener.legacy.ImageDB
import dev.mooner.starlight.listener.legacy.Replier
import dev.mooner.starlight.listener.legacy.ReplierOrigin
import dev.mooner.starlight.listener.specs.KakaoText
import dev.mooner.starlight.listener.specs.NotificationMessage
import dev.mooner.starlight.listener.specs.ParserSpecPolicy
import dev.mooner.starlight.plugincore.Session
import dev.mooner.starlight.plugincore.chat.ChatRoom
import dev.mooner.starlight.plugincore.chat.DeletedMessage
import dev.mooner.starlight.plugincore.chat.EditedMessage
import dev.mooner.starlight.plugincore.chat.ParserSpecManager
import dev.mooner.starlight.plugincore.config.GlobalConfig
import dev.mooner.starlight.plugincore.event.EventHandler
import dev.mooner.starlight.plugincore.event.Events
import dev.mooner.starlight.plugincore.event.on
import dev.mooner.starlight.plugincore.logger.LoggerFactory
import dev.mooner.starlight.plugincore.project.Project
import dev.mooner.starlight.plugincore.project.fireEvent
import dev.mooner.starlight.plugincore.translation.Locale
import dev.mooner.starlight.plugincore.translation.translate
import dev.mooner.starlight.plugincore.utils.debugTranslated
import dev.mooner.starlight.plugincore.utils.errorTranslated
import dev.mooner.starlight.plugincore.utils.getStarLightDirectory
import dev.mooner.starlight.plugincore.version.Version
import dev.mooner.starlight.ui.settings.notifications.NotificationRulesActivity
import dev.mooner.starlight.ui.settings.notifications.RuleData
import dev.mooner.starlight.utils.decodeIfNotBlank
import dev.mooner.starlight.utils.getKakaoTalkVersion
import kotlinx.coroutines.*
import java.math.BigInteger
import java.util.concurrent.ConcurrentHashMap
import dev.mooner.starlight.script.chat.ChatWaits

private val LOG = LoggerFactory.logger {  }

private typealias RoomID   = String
private typealias RoomName = String

/** The userHash of the legacy `response` in the debug room is "DEBUG ROOM"; here, for a message without a sender ID. */
private const val NO_USER_HASH = ""

@Suppress("DEPRECATION")
class NotificationListener: NotificationListenerService() {

    @Volatile
    private var isGlobalPowerOn : Boolean = true
    @Volatile
    private var useNPostedEvent : Boolean = false
    @Volatile
    private var logRecMessage   : Boolean = false

    private val eventReceiverScope: CoroutineScope =
        CoroutineScope(Dispatchers.Default + SupervisorJob())

    override fun onListenerConnected() {
        super.onListenerConnected()
        connected = this
        updateConfig()
        eventReceiverScope.launch {
            EventHandler.on(this, ::onGlobalConfigUpdated)
        }
        LOG.debug { "Listener connected" }
        // Before the app is ready, the rules and specs may not be there yet: onAppReady restores then.
        if (ApplicationSession.isInitComplete)
            restoreRooms()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        if (connected === this)
            connected = null
        eventReceiverScope.coroutineContext.cancelChildren()
        LOG.debug { "Listener disconnected from system" }
    }

    /**
     * Registers the rooms of the message notifications still shown, as the messages of every rule register theirs, so
     * that scripts can send to them before a new message comes. Nothing else a message does happens: no events, and
     * rooms already known are kept as they are.
     */
    private fun restoreRooms() {
        eventReceiverScope.launch(Dispatchers.Default) {
            var shown = 0
            var restored = 0
            try {
                val ranking = runCatching { currentRanking }.getOrNull()
                val all = activeNotifications.orEmpty()
                for (rule in rules.distinctBy { it.packageName to it.userId }) {
                    val notifications = all.filter { sbn ->
                        sbn.packageName == rule.packageName && sbn.userId == rule.userId &&
                            sbn.notification.actions?.any { it.remoteInputs?.isNotEmpty() == true } == true
                    }
                    shown += notifications.size
                    for (sbn in notifications)
                        history.restore(sbn.key, sbn.postTime, sbn.historyEntries())
                    val spec = ParserSpecManager.getSpecById(rule.parserSpecId)
                        ?: continue
                    val rooms = RoomRestore.pick(
                        shown = notifications,
                        postTime = StatusBarNotification::getPostTime,
                        parse = { sbn ->
                            spec.parse(sbn.userId, applicationContext, sbn, sbn.notification.actions, ranking)?.room
                                ?.also { room -> (room as? ChatRoomImpl)?.userId = sbn.userId }
                                // A comment's actions are its thread's: the room waits for an ordinary message.
                                ?.takeIf { sbn.threadId() == null }
                        },
                        isKnown = ChatSessions.registry::hasRawId,
                    )
                    for (room in rooms)
                        if (room is ChatRoomImpl && ChatSessions.registerIfAbsent(rule.packageName, room))
                            restored++
                }
            } catch (e: Exception) {
                LOG.debug { "Couldn't restore rooms from the notifications shown: $e" }
            } finally {
                RoomRestore.markAttempted()
                LOG.debug { "Restored $restored rooms from $shown notifications" }
            }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification, rankingMap: RankingMap?) {
        if (!isGlobalPowerOn || !ApplicationSession.isInitComplete || sbn.packageName == packageName) return
        intakeScope.launch { handlePosted(sbn, rankingMap) }
    }

    private fun handlePosted(sbn: StatusBarNotification, rankingMap: RankingMap?) {
        if (useNPostedEvent) {
            // One session manager per notification, as every project's listener gets the same one.
            val sessionManager = SessionManager.of(sbn)
            Session.projectManager.fireEvent<OnNotificationPostedEvent>(sbn, sessionManager, onFailure = ::logEventFailure)
            Session.projectManager.fireEvent<Api2NotificationPostedEvent>(sbn, sessionManager, onFailure = ::logEventFailure)
        }

        sbn.notification.actions?.let { actions ->
            handleMessage(sbn, actions, rankingMap)
        }
        if (sbn.packageName == PACKAGE_KAKAO_TALK)
            noteHiddenContent(sbn)

        Events.Notification.Post(sbn, applicationContext)
            .also(EventHandler::fireEventWithScope)
    }

    private fun handleMessage(sbn: StatusBarNotification, actions: Array<Notification.Action>, rankingMap: RankingMap?) {
        val ts = System.currentTimeMillis()
        val pkgName = sbn.packageName
        val userId = sbn.userId

        if (isAutoRule && pkgName == PACKAGE_KAKAO_TALK)
            refreshAutoRule()
        if (rules.isEmpty()) return
        val appliedRule = rules.find { it.packageName == pkgName && it.userId == userId }
            ?: return noteUncovered(pkgName, userId, actions)

        for (act in actions) {
            if (act.remoteInputs != null && act.remoteInputs.isNotEmpty()) {
                try {
                    val spec = ParserSpecManager.getSpecById(appliedRule.parserSpecId)
                    if (spec == null) {
                        // The rule can't work at all: said once, loudly enough to be seen.
                        if (drops.note(NotificationDrops.Key(NotificationDrops.Reason.UNKNOWN_SPEC, pkgName, userId, appliedRule.parserSpecId), ts))
                            LOG.warn {
                                val registered = ParserSpecManager.getAllSpecs().keys.joinToString()
                                translate {
                                    Locale.ENGLISH { "The rule for $pkgName names the parser spec '${appliedRule.parserSpecId}', which " +
                                        "isn't registered, so its messages are ignored. Registered: $registered" }
                                    Locale.KOREAN  { "$pkgName 규칙의 파서 스펙 '${appliedRule.parserSpecId}'이(가) 등록되어 있지 않아 " +
                                        "메시지를 받지 않아요. 등록된 스펙: $registered" }
                                }
                            }
                        return
                    }
                    val data = spec.parse(userId, applicationContext, sbn, actions, rankingMap)
                    if (data == null) {
                        if (drops.note(NotificationDrops.Key(NotificationDrops.Reason.NOT_A_MESSAGE, pkgName, userId, appliedRule.parserSpecId), ts))
                            LOG.debug {
                                translate {
                                    Locale.ENGLISH { "The parser spec '${appliedRule.parserSpecId}' didn't take a notification from " +
                                        "$pkgName as a message. Said once; the problem solver counts the rest." }
                                    Locale.KOREAN  { "파서 스펙 '${appliedRule.parserSpecId}'이(가) $pkgName 알림을 메시지로 받아들이지 " +
                                        "않았어요. 한 번만 기록하고, 횟수는 문제 해결 도우미에서 볼 수 있어요." }
                                }
                            }
                        return
                    }
                    //val data = sbn.toMessage(this, ruleKey, act) ?: return
                    (data.room as ChatRoomImpl).setLastReceivedId(data.chatLogId)
                    (data.room as ChatRoomImpl).userId = userId
                    // The app's specs did it already. With a plugin's, a comment still has to leave the room's session alone.
                    if ((data.room as ChatRoomImpl).thread == null)
                        sbn.threadId()?.let((data.room as ChatRoomImpl)::bindThread)
                    lastReceivedRoom = data.room

                    val change = noteHistory(sbn)
                    if (change.isOld(data.chatLogId))
                        deduper.skip(data.chatLogId, sbn.key)
                    for (deleted in change.deleted)
                        deduper.replaceLast(deleted.chatLogId, data.chatLogId)
                    fireChange(sbn, change)
                    if (deduper.isRepeat(data.chatLogId, sbn.key, sbn.postTime)) {
                        LOG.verbose { "The same message was delivered again; ignored" }
                        return
                    }

                    val roomName    = data.room.name
                    val roomID      = data.room.id
                    val message     = data.message
                    val sender      = data.sender.name
                    val senderId    = data.sender.id
                    val isGroupChat = data.room.isGroupChat

                    // A message with nothing in it names no room worth keeping. A comment leaves the session as it is.
                    if (roomName.isNotEmpty() || sender.isNotEmpty() || message.isNotEmpty())
                        ChatSessions.register(pkgName, data.room as ChatRoomImpl)

                    if (logRecMessage) {
                        LOG.info {
                            """
                            pkgName(userID) : $pkgName($userId)
                            userHash: ${data.sender.profileHash}
                            senderId: $senderId
                            message	: $message
                            sender	: $sender
                            room	: $roomName
                            """.trimIndent()
                        }
                    }

                    // One message, as several events: a script waiting for it as an answer holds back all of them.
                    ChatWaits.delivering(data) {
                        Session.projectManager.fireEvent<ProjectOnMessageEvent>(data, onFailure = ::logEventFailure)
                        Session.projectManager.fireEvent<Api2MessageEvent>(data, onFailure = ::logEventFailure)
                        Session.projectManager.fireEvent<Api2CommandEvent>(data, onFailure = ::logEventFailure)

                        // Each project's levels decide whether it gets this one.
                        val imageDB = ImageDB(data.sender.profileBitmap, data.image)
                        val replier = getOrCreateReplier(roomName, roomID, pkgName)

                        // All eleven arguments, the same array end to end, as ChatWaits matches the call by it.
                        // The compatible APIs keep the text as KakaoTalk shows it, marks included.
                        Session.projectManager.fireEvent<LegacyEvent>(roomName, data.rawMessage, sender, isGroupChat, replier, imageDB, pkgName,
                            data.hasMention, BigInteger.valueOf(data.chatLogId), RoomKey.idOf(roomID), data.sender.id ?: NO_USER_HASH,
                            onFailure = ::logEventFailure)
                    }

                    EventHandler.fireEventWithScope(Events.Message.Create(data))
                    break
                    //stopSelf()
                } catch (e: Exception) {
                    logParseFailure(e, pkgName, userId, appliedRule.parserSpecId)
                } catch (e: LinkageError) {
                    // A spec built against another version of the app or of Android: without this,
                    // every message would end the app, and the crash guard would then keep it from starting.
                    logParseFailure(e, pkgName, userId, appliedRule.parserSpecId)
                }
            }
        }
        LOG.verbose { "es = ${System.currentTimeMillis() - ts}" }
    }

    /**
     * A notification of an app no rule covers. Only one that can be replied to counts: that is what a chat message
     * looks like, and what a user who wonders why the bot is silent in that app would have expected to be taken.
     * Written once per app, below the level that raises an alert: most such apps were never meant to be covered.
     */
    private fun noteUncovered(pkgName: String, userId: Int, actions: Array<Notification.Action>) {
        if (actions.none { it.remoteInputs?.isNotEmpty() == true })
            return
        val now = System.currentTimeMillis()
        val otherUser = rules.firstOrNull { it.packageName == pkgName }
        if (otherUser != null) {
            if (drops.note(NotificationDrops.Key(NotificationDrops.Reason.OTHER_USER, pkgName, userId), now))
                LOG.debug {
                    translate {
                        Locale.ENGLISH { "Ignored a message notification from $pkgName of user $userId: its rule is for user " +
                            "${otherUser.userId}. A dual app or a work profile runs as another user and needs a rule of its own." }
                        Locale.KOREAN  { "$pkgName 의 사용자 $userId 메시지 알림을 받지 않았어요. 규칙이 사용자 ${otherUser.userId}용이에요. " +
                            "듀얼 앱이나 업무 프로필은 다른 사용자로 실행되어 규칙이 따로 필요해요." }
                    }
                }
        } else if (drops.note(NotificationDrops.Key(NotificationDrops.Reason.NO_RULE, pkgName, userId), now)) {
            LOG.debug {
                translate {
                    Locale.ENGLISH { "Ignored a message notification from $pkgName (user $userId): no package rule covers it." }
                    Locale.KOREAN  { "$pkgName (사용자 $userId)의 메시지 알림을 받지 않았어요. 이 앱을 다루는 패키지 규칙이 없어요." }
                }
            }
        }
    }

    /**
     * The spec, or handing the message on, failed. In full the first time a failure of its kind is seen, with the
     * app, the user and the spec that tell which rule to look at. A spec that doesn't fit its messenger fails the
     * same way on every message: the same error and stack each time filled the log and raised an alert per message.
     */
    private fun logParseFailure(e: Throwable, pkgName: String, userId: Int, specId: String) {
        val key = NotificationDrops.Key(NotificationDrops.Reason.FAILED, pkgName, userId, specId, NotificationDrops.signatureOf(e))
        if (!drops.note(key, System.currentTimeMillis()))
            return
        e.printStackTrace()
        LOG.error {
            translate {
                Locale.ENGLISH { """
                    |Failed to handle a message notification from $pkgName (user $userId, parser spec '$specId').
                    |The same failure isn't logged again; the problem solver counts it.
                    |message : ${e.localizedMessage}
                    |cause   : ${e.cause}
                    |${e.stackTraceToString()}
                """.trimMargin() }
                Locale.KOREAN  { """
                    |$pkgName 의 메시지 알림을 처리하지 못했어요 (사용자 $userId, 파서 스펙 '$specId').
                    |같은 실패는 다시 기록하지 않고, 문제 해결 도우미에서 횟수를 보여줘요.
                    |message : ${e.localizedMessage}
                    |cause   : ${e.cause}
                    |${e.stackTraceToString()}
                """.trimMargin() }
            }
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification, rankingMap: RankingMap, reason: Int) {
        super.onNotificationRemoved(sbn, rankingMap, reason)
        // KakaoTalk takes a notification away alike when StarLight had the room read, which explains it for seconds only:
        // asked now, not when its turn comes.
        // Reads are noted by the room's ID, which KakaoTalk 26.10.0 or later puts after the account's in the tag.
        val isOwnRead = OwnReads.shared.explains(sbn.tag?.let(ParserSpecPolicy::roomIdOf))
        intakeScope.launch { handleRemoved(sbn, rankingMap, reason, isOwnRead) }
    }

    private fun handleRemoved(sbn: StatusBarNotification, rankingMap: RankingMap, reason: Int, isOwnRead: Boolean) {
        if (useNPostedEvent && isGlobalPowerOn && ApplicationSession.isInitComplete && sbn.packageName != packageName) {
            Session.projectManager.fireEvent<OnNotificationRemovedEvent>(sbn, rankingMap, reason, onFailure = ::logEventFailure)
            Session.projectManager.fireEvent<Api2NotificationRemovedEvent>(sbn, rankingMap, reason, onFailure = ::logEventFailure)
        }
        val heldMessages = history.forget(sbn.key)
        if (sbn.packageName != PACKAGE_KAKAO_TALK)
            return
        LOG.verbose { "Notification removed with reason $reason" }

        if (sbn.notification.actions == null) return

        for (act in sbn.notification.actions) {
            if (act.remoteInputs != null && act.remoteInputs.isNotEmpty() && isGlobalPowerOn) {
                LOG.verbose { "currentChatLogId= ${deduper.lastChatLogId}" }

                sbn.toDeletedMessage()?.let { data ->
                    if (reason != REASON_APP_CANCEL || data.chatLogId != deduper.lastChatLogId)
                        return@let
                    // Deleting one of several posts the notification again without it: all of them going is a read.
                    if (heldMessages > 1)
                        return@let
                    if (isOwnRead) {
                        LOG.debug { "The notification ${sbn.tag} went after StarLight had its room read: not a deletion" }
                        return@let
                    }
                    fireDeleted(data)
                }
            }
        }

        Events.Notification.Dismiss(sbn, rankingMap, reason)
            .also(EventHandler::fireEventWithScope)
    }

    /**
     * Detects the rule again when KakaoTalk is not the version the rule was detected for.
     * KakaoTalk updates while the listener keeps running, and may not have been looked up yet when it started.
     */
    private fun refreshAutoRule() {
        // Below Android 11 every version reads the same.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return

        // The package manager caches this, and drops it when the package changes.
        val version = try {
            getKakaoTalkVersion()
        } catch (_: Exception) {
            null
        }
        if (version == detectedKakaoTalkVersion) return

        detectedKakaoTalkVersion = version
        rules = listOf(detectRule(version))
        LOG.verbose { "notificationRules(auto)= $rules" }
    }

    /** The replier of a room, kept per room and messenger; its own room is the session, wherever it was named. */
    private fun getOrCreateReplier(roomName: String, roomId: RoomID, packageName: String): Replier {
        val key = "$packageName\u0000$roomId"
        return replierCache.getOrPut(key) {
            val origin = ReplierOrigin(roomName, RoomKey(roomName, RoomKey.idOf(roomId)), packageName, isDebug = false)
            Replier(origin) { _, message, _ ->
                ChatSessions.registry.chatRoomByRawId(roomId)?.send(message) ?: false
            }
        }
    }

    /** The messages this notification holds that have an ID, the oldest first; empty for a messenger that gives none. */
    private fun StatusBarNotification.historyEntries(): List<NotificationHistory.Entry> =
        notification.extras?.let(NotificationMessage::of).orEmpty()
            .filter { it.chatLogId != MessageDeduper.NO_ID }
            .map {
                val sender = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) it.sender else null
                NotificationHistory.Entry(
                    it.chatLogId, it.text, sender?.name?.toString().orEmpty(), it.isComment(packageName)
                )
            }

    /** Remembers the messages [sbn] holds, and gives what changed among those it held before. */
    private fun noteHistory(sbn: StatusBarNotification): NotificationHistory.Change {
        val entries = sbn.historyEntries()
        return history.update(sbn.key, sbn.postTime, entries, isFull = entries.size >= NotificationHistory.MAX_MESSAGES)
    }

    /** Tells the projects which messages of [sbn] KakaoTalk [change]d, as far as it is someone's doing. */
    private fun fireChange(sbn: StatusBarNotification, change: NotificationHistory.Change) {
        if (sbn.packageName != PACKAGE_KAKAO_TALK || change.deleted.isEmpty() && change.edited.isEmpty())
            return
        fun textOf(entry: NotificationHistory.Entry): String =
            NotificationMessage.unmark(applicationContext, sbn.packageName, entry.text, entry.isComment).text
        val room = ChatSessions.registry.chatRoomByRawId(ParserSpecPolicy.roomIdOf(sbn.tag))

        for (entry in change.deleted)
            fireDeleted(DeletedMessage(textOf(entry), entry.sender, room, sbn.packageName, entry.chatLogId))
        for ((before, after) in change.edited) {
            val message = textOf(after)
            if (KakaoText.isStandIn(message, KakaoText.of(applicationContext))) {
                LOG.debug { "KakaoTalk hid the text of message ${after.chatLogId}: not an edit" }
                continue
            }
            // KakaoTalk gives a message its sender from Android 9 on, and holds no messages to edit before that.
            val sender = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
                NotificationMessage.of(sbn.notification.extras).lastOrNull { it.chatLogId == after.chatLogId }?.loadSender(applicationContext)
            else
                null
            if (sender == null) {
                LOG.debug { "Message ${after.chatLogId} was edited, but its notification doesn't say who sent it" }
                continue
            }
            val edited = EditedMessage(message, textOf(before), sender, room, sbn.packageName, after.chatLogId)
            Session.projectManager.fireEvent<ProjectOnMessageEditEvent>(edited, onFailure = ::logEventFailure)
        }
    }

    private fun fireDeleted(data: DeletedMessage) =
        Session.projectManager.fireEvent<ProjectOnMessageDeleteEvent>(data) { project, e ->
            e.printStackTrace()
            LOG.verbose { "Failed to call event on '${project.info.name}': $e" }
        }

    /**
     * Counts [sbn] if KakaoTalk is set to keep messages out of its notifications: it then has neither the text nor an
     * action to reply with, so nothing else here sees it, and the bot looks dead in every room.
     */
    private fun noteHiddenContent(sbn: StatusBarNotification) {
        val extras = sbn.notification.extras ?: return
        if (extras.getLong(ParserSpecPolicy.EXTRA_CHAT_LOG_ID) == MessageDeduper.NO_ID ||
            sbn.notification.actions?.any { it.remoteInputs?.isNotEmpty() == true } == true ||
            rules.none { it.packageName == sbn.packageName && it.userId == sbn.userId } ||
            !KakaoText.isHidden(extras.getCharSequence(EXTRA_TEXT)?.toString().orEmpty(), KakaoText.of(applicationContext)))
            return
        val key = NotificationDrops.Key(NotificationDrops.Reason.CONTENT_HIDDEN, sbn.packageName, sbn.userId)
        if (drops.note(key, System.currentTimeMillis()))
            LOG.warn {
                translate {
                    Locale.ENGLISH { "KakaoTalk hides messages from its notifications, so StarLight can't read or answer them. " +
                        "In KakaoTalk's notification settings, set 'Content' to 'Sender + Message'." }
                    Locale.KOREAN  { "카카오톡 알림에 메시지 내용이 표시되지 않아 StarLight가 메시지를 읽거나 답할 수 없어요. " +
                        "카카오톡의 알림 설정에서 '알림 내용'을 '이름 + 메시지'로 바꿔 주세요." }
                }
            }
    }

    private fun StatusBarNotification.toDeletedMessage(): DeletedMessage? {
        val extras = notification.extras ?: return null

        val pkgName = packageName
        //val ruleKey = getRuleKey(pkgName, userId)

        val message = NotificationMessage.unmark(
            applicationContext, pkgName, extras.getCharSequence(EXTRA_TEXT).toString(), ParserSpecPolicy.isComment(pkgName, extras)
        ).text
        val sender = extras.getString(EXTRA_TITLE).toString()
        val tag = this.tag

        val chatLogId = extras.getLong(ParserSpecPolicy.EXTRA_CHAT_LOG_ID)

        // From KakaoTalk 26.10.0 the tag starts with the account's ID, which the room's ID doesn't.
        val chatRoom: ChatRoom? = tag?.let { ChatSessions.registry.chatRoomByRawId(ParserSpecPolicy.roomIdOf(it)) }

        return DeletedMessage(
            message = message,
            sender = sender,
            room = chatRoom,
            packageName = pkgName,
            chatLogId = chatLogId
        )
    }

    init {
        updateRules()
    }

    companion object {

        /**
         * Takes notifications in the order they come, off the main thread: a message's picture is read from its messenger,
         * which may take its time. It outlives the listener, as the system connects another one at will.
         */
        private val intakeScope: CoroutineScope =
            CoroutineScope(Dispatchers.IO.limitedParallelism(1)) + SupervisorJob()

        private val deduper = MessageDeduper()
        private val history = NotificationHistory()
        /** What was dropped and why, for the problem solver. */
        internal val drops = NotificationDrops()
        private val replierCache: MutableMap<String, Replier> = ConcurrentHashMap()
        @Volatile
        private var lastReceivedRoom: ChatRoom? = null
        @Volatile
        private var rules: List<RuleData> = arrayListOf()
        @Volatile
        private var isAutoRule: Boolean = false
        /** The KakaoTalk version name the automatic rule was detected for. */
        @Volatile
        private var detectedKakaoTalkVersion: String? = null
        /** The listener the system has connected, while it is. */
        @Volatile
        private var connected: NotificationListener? = null

        /** Called once the app is initialized: restores rooms, if the listener connected before that. */
        fun onAppReady() {
            connected?.restoreRooms()
        }

        /** A bot sent: KakaoTalk takes notifications away for it too, so none counts as a deletion until a new message. */
        fun notifySent() {
            // In its turn: a message that came before it and still waits here would count as a new one.
            intakeScope.launch { deduper.reset() }
        }

        fun updateRules() {
            drops.reset()
            isAutoRule = GlobalConfig.category("noti_rules").getBoolean("auto_rule", true)
            if (isAutoRule) {
                detectedKakaoTalkVersion = ApplicationSession.kakaoTalkVersion?.toString()
                rules = listOf(detectRule(detectedKakaoTalkVersion))
                LOG.verbose { "notificationRules(auto)= $rules" }
                return
            }
            val file = getStarLightDirectory().resolve(NotificationRulesActivity.FILE_NAME)
            if (!file.exists() || !file.isFile || !file.canRead()) return

            try {
                rules = file.readText()
                    .let(Session.json::decodeIfNotBlank)
                    ?: arrayListOf()
            } catch (e: Exception) {
                e.printStackTrace()
                LOG.errorTranslated {
                    Locale.ENGLISH { "Failed to parse the package rules." }
                    Locale.KOREAN  { "패키지 규칙을 해석하는 데 실패했어요." }
                }
            }

            LOG.verbose { "notificationRules= $rules" }
        }

        /** The rule for a KakaoTalk of [versionName], null when it could not be told. */
        private fun detectRule(versionName: String?): RuleData {
            val version = versionName
                ?.takeIf(Version::check)
                ?.let(Version::fromString)

            return RuleData(
                packageName = PACKAGE_KAKAO_TALK,
                userId = 0,
                parserSpecId = ParserSpecPolicy.specIdFor(Build.VERSION.SDK_INT, version)
            )
        }

        private fun getRoomByName(roomName: RoomName): ChatRoom? =
            ChatSessions.registry.byName(roomName)?.let(ChatSessions.registry::chatRoom)

        /** The rooms messages came from so far, and those scripts bound a session to; of every package. */
        fun getRooms(): Collection<ChatRoom> =
            ChatSessions.registry.chatRooms()

        /** The room named [nameOrId], or with that ID. */
        fun getRoom(nameOrId: String): ChatRoom? =
            getRoomByName(nameOrId) ?: getRoomByID(nameOrId)

        private fun getRoomByID(roomId: RoomID): ChatRoom? =
            ChatSessions.registry.chatRoomByRawId(roomId)
                ?: roomId.trim().toBigIntegerOrNull()
                    ?.let(ChatSessions.registry::byId)
                    ?.let(ChatSessions.registry::chatRoom)

        fun getRoomNames(): Set<String> =
            ChatSessions.registry.names()

        fun hasRoom(roomName: String): Boolean =
            ChatSessions.registry.hasName(roomName)

        fun send(message: String): Boolean =
            lastReceivedRoom?.send(message) ?: false
        fun sendTo(roomName: String, message: String): Boolean =
            getRoomByName(roomName)?.send(message) ?: false
        fun sendToID(roomId: RoomID, message: String): Boolean =
            getRoomByID(roomId)?.send(message) ?: false

        fun markAsRead(): Boolean =
            lastReceivedRoom?.markAsRead() ?: false
        fun markAsRead(roomName: String): Boolean =
            getRoomByName(roomName)?.markAsRead() ?: false
        fun markAsReadByID(roomID: RoomID): Boolean =
            getRoomByID(roomID)?.markAsRead() ?: false
    }

    private fun logEventFailure(project: Project, e: Throwable) {
        e.printStackTrace()
        // The project has logged the error under its own name, with where it happened: this one is for the app's log.
        LOG.debug {
            translate {
                Locale.ENGLISH { "Failed to call event on '${project.info.name}': $e" }
                Locale.KOREAN  { "프로젝트 '${project.info.name}'의 이벤트 호출 실패: $e" }
            }
        }
    }

    private fun onGlobalConfigUpdated(event: Events.Config.GlobalConfigUpdate) =
        updateConfig()

    private fun updateConfig() {
        GlobalConfig
            .category("general")
            .getBoolean("global_power", isGlobalPowerOn)
            .let { globalPowerState ->
                if (globalPowerState != isGlobalPowerOn) {
                    isGlobalPowerOn = globalPowerState
                    LOG.debugTranslated {
                        Locale.ENGLISH { "Global power state updated to " + if (globalPowerState) "ON" else "OFF" }
                        Locale.KOREAN  { "전역 전원 설정이 ${if (globalPowerState) "켜짐" else "꺼짐"}으로 변경되었어요." }
                    }
                }
            }

        useNPostedEvent = GlobalConfig
            .category("notifications")
            .getSubCategory("noti")
            ?.getBoolean("use_on_notification_posted", useNPostedEvent)
            ?: useNPostedEvent
        logRecMessage = GlobalConfig
            .category("notifications")
            .getSubCategory("event")
            ?.getBoolean("log_received_message", logRecMessage)
            ?: logRecMessage
    }
}