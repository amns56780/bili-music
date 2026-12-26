package com.bilimusic.app.data.player

import android.app.PendingIntent
import android.content.Intent
import android.media.AudioManager
import android.media.AudioRecordingConfiguration
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.ShuffleOrder
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.bilimusic.app.MainActivity
import com.bilimusic.app.data.local.prefs.PlaybackPrefs
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import javax.inject.Inject
import kotlin.random.Random

/**
 * FR-6 / FR-8 播放服务：MediaSessionService + 唯一的 ExoPlayer 实例。
 *
 * ★ 音频焦点：默认 `setAudioAttributes(audioAttributes, handleAudioFocus = false)`
 *   —— 不接管音频焦点，所以抖音/微信在放声音时本 App 的音量不降、不暂停。
 *   设置页的「与其他 App 同时播放」开关可以关掉它：关掉后改为
 *   `handleAudioFocus = true`，别的 App 开始放声音时由 AudioFocusManager 自动暂停本 App。
 *   **绝对不要**自己调用 AudioManager.requestAudioFocus()：焦点必须交给 ExoPlayer 统一管理，
 *   否则会和它内部的 AudioFocusManager 打架（重复申请/无法正确释放）。
 * ★ `setHandleAudioBecomingNoisy(true)`：蓝牙 / 有线耳机断开时自动暂停（系统 noisy 广播）。
 * ★ 麦克风占用：AudioManager.AudioRecordingCallback 监听活跃录音配置，占用时暂停；
 *   释放后若占用前正在播放则恢复。两条保护都不受「同时播放」开关影响。
 * ★ `setWakeMode(C.WAKE_MODE_NETWORK)`：息屏后仍能持续缓冲，防止后台断流。
 *
 * MediaSession 与音频焦点是两套独立机制，不申请焦点不影响通知栏/锁屏/线控。
 */
@AndroidEntryPoint
class PlaybackService : MediaSessionService() {

    @Inject
    lateinit var playerDataSources: PlayerDataSources

    @Inject
    lateinit var okHttpClient: OkHttpClient

    @Inject
    lateinit var sleepTimer: SleepTimer

    @Inject
    lateinit var playbackPrefs: PlaybackPrefs

    private var mediaSession: MediaSession? = null

    private lateinit var player: ExoPlayer
    private lateinit var audioAttributes: AudioAttributes

    /** 当前是否把音频焦点交给 ExoPlayer 管理（true = 申请焦点、别的 App 出声时自动暂停） */
    private var handleAudioFocus = false

    private var audioManager: AudioManager? = null
    private var recordingCallback: AudioManager.AudioRecordingCallback? = null
    private var recordingActive = false
    private var pausedByRecording = false
    private var resumeAfterRecording = false
    private var ignoringRecordingPause = false
    private var mutedForRecording = false
    private var volumeBeforeRecording = 1f

    /** 跟着服务生命周期走的协程作用域，用于监听设置里的音频焦点开关 */
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @androidx.annotation.OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()

        audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val dataSourceFactory = playerDataSources.create(okHttpClient)

        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)
            .setLoadErrorHandlingPolicy(BiliLoadErrorHandlingPolicy())

        // 初始按「不接管焦点」构建：设置里默认就是「与其他 App 同时播放」。
        // 如果用户改过开关，下面 collect 的第一帧会立刻把模式切过去（setAudioAttributes 会重新评估焦点）。
        player = ExoPlayer.Builder(this)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ false)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(10_000)
            // 上一首始终切上一首（Media3 默认：超过 maxSeekToPreviousPosition 就回本曲开头）
            .setMaxSeekToPreviousPositionMs(Long.MAX_VALUE)
            .setMediaSourceFactory(mediaSourceFactory)
            .build()

        // 固定 seed 的洗牌顺序：同一次会话内随机顺序稳定，切歌不会重排（任务书 FR-4）。
        // MediaController 不支持 setShuffleOrder，所以只能在服务端设。
        //
        // 注意 DefaultShuffleOrder 第一个参数是**长度**不是种子。这里先给 0，并在播放列表
        // 长度变化时用**同一个 seed** 重建一份长度正确的顺序：长度和列表对不上时
        // getNextMediaItemIndex() 有可能返回 INDEX_UNSET，表现就是「一首播完就停」。
        val shuffleSeed = Random.nextInt().toLong()
        var shuffleOrderLength = 0
        player.setShuffleOrder(ShuffleOrder.DefaultShuffleOrder(0, shuffleSeed))
        player.addListener(
            object : Player.Listener {
                override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                    val count = player.mediaItemCount
                    if (count > 0 && shuffleOrderLength != count) {
                        shuffleOrderLength = count
                        player.setShuffleOrder(ShuffleOrder.DefaultShuffleOrder(count, shuffleSeed))
                    }
                }
            },
        )
        // 麦克风占用期间，如果用户又点了播放（通知栏/锁屏/耳机键），仍然把播放器按回暂停。
        // 占用结束且占用前本来在播时，才自动恢复。
        player.addListener(
            object : Player.Listener {
                override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                    if (!recordingActive) return
                    if (playWhenReady) {
                        pausedByRecording = true
                        resumeAfterRecording = true
                        pauseForRecording()
                    } else if (ignoringRecordingPause) {
                        ignoringRecordingPause = false
                    } else if (pausedByRecording) {
                        // 用户自己按了暂停：不再替用户在麦克风释放后恢复。
                        resumeAfterRecording = false
                    }
                }
            },
        )

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(openAppPendingIntent())
            .build()

        // 通知栏带上「定时关闭剩余时间」辅助行（FR-8）
        setMediaNotificationProvider(BiliMediaNotificationProvider(this, sleepTimer))

        // FR-5：定时关闭挂在播放器回调上，到点后由它决定何时真正停止
        sleepTimer.attach(
            player = player,
            // 任务书要求：停止 = pause() + 停止前台服务。
            // 注意**不要 stopSelf()**：服务被杀掉会让 UI 的 MediaController 断连，
            // 播放页就会停在「正在播放」的旧状态上（进度条冻住）。暂停 + 让 Media3
            // 收掉前台通知即可，服务留着，UI 能正确显示「已暂停」。
            onStopPlayback = {
                player.pause()
                refreshPlaybackNotification()
            },
            onRefreshNotification = { refreshPlaybackNotification() },
        )

        // 设置页「与其他 App 同时播放」开关：开着（默认）= 不接管音频焦点；
        // 关掉 = 把焦点交给 ExoPlayer 管理，别的 App 开始放声音时自动暂停本 App。
        // 放在这里而不是构建参数里，是为了切换开关时立刻生效、不用重启服务。
        serviceScope.launch {
            playbackPrefs.keepPlayingWithOtherApps.collect { keep ->
                applyAudioFocusMode(keep)
            }
        }

        startRecordingMonitor()
    }

    /**
     * 切换音频焦点模式。
     *
     * ExoPlayer 的 setAudioAttributes 内部会立刻重新评估焦点：
     * 开启时马上申请（正在播放就抢焦点），关闭时立刻 abandon，所以不用暂停/重播。
     */
    private fun applyAudioFocusMode(keepPlayingWithOtherApps: Boolean) {
        val handleFocus = !keepPlayingWithOtherApps
        if (handleFocus == handleAudioFocus) return
        handleAudioFocus = handleFocus
        Log.i(TAG, "音频焦点模式切换：handleAudioFocus=" + handleFocus)
        runCatching { player.setAudioAttributes(audioAttributes, handleFocus) }
            .onFailure { Log.w(TAG, "切换音频焦点失败", it) }
    }

    private fun startRecordingMonitor() {
        if (recordingCallback != null) return
        val manager = getSystemService(AudioManager::class.java) ?: return
        val callback = object : AudioManager.AudioRecordingCallback() {
            override fun onRecordingConfigChanged(configs: MutableList<AudioRecordingConfiguration>?) {
                onRecordingConfigsChanged(configs)
            }
        }
        runCatching {
            manager.registerAudioRecordingCallback(callback, Handler(Looper.getMainLooper()))
            audioManager = manager
            recordingCallback = callback
        }.onSuccess {
            Log.i(TAG, "麦克风占用监听已注册")
        }.onFailure {
            Log.w(TAG, "注册 AudioRecordingCallback 失败", it)
        }
    }

    private fun onRecordingConfigsChanged(configs: List<AudioRecordingConfiguration>?) {
        val active = !configs.isNullOrEmpty()
        if (active == recordingActive) return
        recordingActive = active
        if (active) {
            if (player.playWhenReady) {
                pausedByRecording = true
                resumeAfterRecording = true
                pauseForRecording()
                Log.i(TAG, "检测到麦克风被占用（${configs.size} 路录音），立即静音并自动暂停")
            }
        } else {
            restoreRecordingVolume()
            if (pausedByRecording) {
                val resume = resumeAfterRecording
                pausedByRecording = false
                resumeAfterRecording = false
                if (resume && !player.playWhenReady) {
                    player.play()
                    Log.i(TAG, "麦克风已释放，恢复播放")
                }
            }
        }
    }

    private fun pauseForRecording() {
        if (!player.playWhenReady) return
        // 先静音再 pause：pause 要经过播放线程和 AudioTrack，先静音可把这段尾音压到最短。
        if (!mutedForRecording) {
            volumeBeforeRecording = player.volume
            mutedForRecording = true
            player.volume = 0f
        }
        ignoringRecordingPause = true
        runCatching { player.pause() }.onFailure {
            ignoringRecordingPause = false
            Log.w(TAG, "麦克风占用时暂停失败", it)
        }
    }

    private fun restoreRecordingVolume() {
        if (!mutedForRecording) return
        mutedForRecording = false
        player.volume = volumeBeforeRecording
    }

    /** 定时状态变化 / 每秒倒计时时刷新通知栏 */
    fun refreshPlaybackNotification() {
        val session = mediaSession ?: return
        runCatching { onUpdateNotification(session, false) }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    /**
     * 用户在最近任务里划掉 App：
     * 正在播放就继续播（后台播放不能被误杀）；没在播就停掉服务，避免通知栏一直挂着。
     */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        val playing = player != null && player.playWhenReady && player.mediaItemCount > 0
        if (!playing) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        recordingCallback?.let { cb -> runCatching { audioManager?.unregisterAudioRecordingCallback(cb) } }
        recordingCallback = null
        audioManager = null
        serviceScope.cancel()
        sleepTimer.detach()
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        super.onDestroy()
    }

    /** 点通知回到 App */
    private fun openAppPendingIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private companion object {
        const val TAG = "PlaybackService"
    }
}
