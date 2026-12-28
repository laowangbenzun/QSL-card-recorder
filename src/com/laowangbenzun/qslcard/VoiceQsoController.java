package com.laowangbenzun.qslcard;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * QSO 语音录入总控制器：统一管理「点按麦克风」「音量键 PTT」「两阶段云端 AI」
 * 与「系统听写 / 纯本地离线」状态机和 HyperOS 柔光语音状态卡。
 *
 * 可靠性约束：
 * - 代次令牌 generation：任何旧录音、旧回调、延迟自动保存/自动收起任务在会话结束或取消时全部作废；
 * - 主线程读表单快照 Hints，后台线程只跑网络与纯 Java 解析，绝不跨线程触碰 View；
 * - 切页 / 退后台 / 面板销毁立即取消录音释放麦克风，杜绝后台偷录；
 * - 系统 SpeechRecognizer 的创建/start/stop/destroy 全部在主线程执行（符合官方要求）。
 */
public final class VoiceQsoController {

    public static final int STATE_IDLE = 0;
    public static final int STATE_RECORDING_TAP = 1;
    public static final int STATE_RECORDING_PTT = 2;
    public static final int STATE_PROCESSING = 3;

    private boolean lastMicBtnActive = false;
    private boolean micBtnStyleInited = false;
    private final QsoLogPanel panel;
    private final Activity activity;
    private final Palette p;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private final TextView micBtn;
    private FrameLayout voiceCard;
    private LinearLayout cardInner;
    private VoiceWaveView waveView;
    private TextView statusTitle, transcriptTv, resultTv;
    private TextView finishBtn, cancelBtn, closeBtn;
    private HorizontalScrollView altScroll;
    private LinearLayout altRow;

    private int state = STATE_IDLE;
    private int generation;
    private long startTimeMs;
    private long lastProcessStartMs;
    private String lastAsrTextForRecord = "";
    private String lastEntryChannel = "点按语音";
    private int activePttKeyCode = -1;
    private boolean pttTriggeredByVolume;
    private boolean pttOwnedPressCycle;
    private final StringBuilder pttTranscriptBuf = new StringBuilder();
    private boolean pttStopRequested;
    private int pttEmptyRestartCount;
    private boolean pttRestartPending;
    private Runnable pendingPttRestartRunnable;
    private boolean sessionUseAiForSystem;
    private boolean sessionUsedSystemAsr;

    private VoiceAudioRecorder audioRecorder;
    private SpeechRecognizer speechRecognizer;
    private boolean released;

    // 权限申请后续动作
    private boolean pendingStartAfterPermission;
    private boolean pendingStartWasPtt;

    // 延迟任务 Runnable 句柄（取消会话时显式移除，防误触发）
    private Runnable pendingAutoSaveRunnable;
    private Runnable pendingAutoHideRunnable;
    private Runnable pendingSpeechTimeoutRunnable;
    private final Runnable uiTicker = new Runnable() {
        @Override
        public void run() {
            if (state != STATE_RECORDING_TAP && state != STATE_RECORDING_PTT) return;
            long elapsed = SystemClock.elapsedRealtime() - startTimeMs;
            timeSuffixText = formatElapsed(elapsed);
            refreshRecordingTitle();
            ui.postDelayed(this, 100);
        }
    };
    private String timeSuffixText = "0.0s";

    public VoiceQsoController(QsoLogPanel panel, Activity activity, LinearLayout entryCard,
                              View anchorAfter, TextView micBtn) {
        this.panel = panel;
        this.activity = activity;
        this.p = new Palette(panel.getContext());
        this.micBtn = micBtn;
        buildVoiceCard(entryCard, anchorAfter);
        if (this.micBtn != null) {
            this.micBtn.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) { onMicClick(); }
            });
        }
        updateMicButtonStyle();
    }

    int getState() {
        return state;
    }

    boolean isVoiceCardVisible() {
        return voiceCard != null && voiceCard.getVisibility() == View.VISIBLE;
    }

    // ===================== 入口：点按麦克风 =====================

    void onMicClick() {
        if (released || activity.isFinishing()) return;
        if (state == STATE_RECORDING_TAP) {
            finishRecording(false);
        } else if (state == STATE_RECORDING_PTT) {
            toast("请先松开音量键结束说话");
        } else if (state == STATE_PROCESSING) {
            toast("正在解析中，如需中断请点「取消」");
        } else {
            startSession(false, -1, true);
        }
    }

    // ===================== 入口：物理音量键 PTT =====================

    /** 由宿主 Activity 的音量键 Down/Up 转发；返回 true 表示拦截该键事件。 */
    boolean handleVolumeKeyEvent(boolean isDown, int keyCode, int repeatCount) {
        if (released) return false;

        // 松手（ACTION_UP）：正在 PTT 或本轮按压曾由 PTT 接管时必须完整收尾并吞掉，绝不漏给系统
        if (!isDown) {
            if (state == STATE_RECORDING_PTT) {
                if (activePttKeyCode == keyCode || activePttKeyCode == -1) {
                    pttOwnedPressCycle = false;
                    finishRecording(true);
                }
                return true; // PTT 期间所有音量键 Up 均吞掉，非启动键松手不会误结束 PTT
            }
            if (pttOwnedPressCycle || (pendingStartAfterPermission && pendingStartWasPtt)) {
                pttOwnedPressCycle = false;
                pendingStartAfterPermission = false;
                return true;
            }
            return false;
        }

        // 正在 PTT 录音中：吞掉长按连发 repeat 与另一颗音量键，杜绝系统音量面板弹出抢占按键事件
        if (state == STATE_RECORDING_PTT) {
            if (activePttKeyCode == keyCode || activePttKeyCode == -1) {
                pttOwnedPressCycle = true;
            }
            return true;
        }

        // 本轮按压一开始由 PTT 接管，但中途因异常/取消/超时结束而手指未松：
        // 静默吞掉后续 repeat，既不自动重录，也不让系统音量面板弹出劫持松手事件
        if (pttOwnedPressCycle) {
            return true;
        }

        if (!VoiceQsoSettings.volumePttEnabled(activity)) return false;
        if (repeatCount > 0) return false; // 纯系统长按调音量（非 PTT 接管周期）正常放行
        if (state == STATE_RECORDING_TAP) return false;

        startSession(true, keyCode, false);
        boolean entered = (state == STATE_RECORDING_PTT || pendingStartAfterPermission);
        pttOwnedPressCycle = entered;
        return entered;
    }

    // ===================== 会话启动 =====================

    private void startSession(boolean ptt, int keyCode, boolean fromMicButton) {
        lastEntryChannel = ptt ? "音量键 PTT" : "点按语音";
        lastAsrTextForRecord = "";
        lastProcessStartMs = 0L;
        if (released || activity.isFinishing()) return;

        // 权限检查：未授权先申请，点按模式授权后自动接着开始；PTT 模式授权后请用户重新按住（防卡死在录音态）
        if (!VoiceAudioRecorder.hasRecordPermission(activity)) {
            pendingStartAfterPermission = true;
            pendingStartWasPtt = ptt;
            try {
                activity.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},
                        MainActivity.REQ_RECORD_AUDIO);
            } catch (Throwable t) {
                pendingStartAfterPermission = false;
                toast("无法请求麦克风权限，请到系统设置中开启");
                return;
            }
            cancelActiveResourcesOnly();
            showVoiceCard();
            setIdleControlsVisible(false, false, false);
            waveView.setColor(p.accent);
            waveView.setMode(VoiceWaveView.MODE_IDLE);
            statusTitle.setText("需要麦克风权限");
            transcriptTv.setVisibility(View.GONE);
            resultTv.setVisibility(View.VISIBLE);
            resultTv.setTextColor(p.sub);
            resultTv.setText(ptt ? "允许麦克风权限后，请重新按住音量键说话" : "允许麦克风权限后将自动开始聆听");
            return;
        }

        pendingStartAfterPermission = false;
        // 重置上一轮残留状态与延迟任务
        cancelActiveResourcesOnly();
        generation++;
        final int myGen = generation;

        // 收起键盘、让表单视野清爽，不让弹出的键盘挡住刚填好的字段
        panel.prepareForVoiceInput();
        hideAutoTasks();

        final int effMode = VoiceQsoSettings.effectiveMode(activity);
        final String apiKey = VoiceQsoSettings.apiKey(activity);
        // 若选择 AI 原声直传但未填 Key：自动降级为「系统听写 + 本地离线解析」，避免录完才发现白录
        final boolean useDeepSeekDirect = (effMode == VoiceQsoSettings.MODE_AI_DIRECT && apiKey.length() > 0);

        showVoiceCard();
        if (useDeepSeekDirect) {
            sessionUsedSystemAsr = false;
            startAudioRecordChannel(myGen, ptt, keyCode);
        } else {
            sessionUsedSystemAsr = true;
            if (effMode == VoiceQsoSettings.MODE_LOCAL_ONLY) sessionUseAiForSystem = false;
            else if (effMode == VoiceQsoSettings.MODE_SYSTEM_ASR_AI) sessionUseAiForSystem = true;
            else sessionUseAiForSystem = false; // 降级到系统听写但未填 Key -> 本地解析
            if (effMode == VoiceQsoSettings.MODE_AI_DIRECT && apiKey.length() == 0) {
                sessionUseAiForSystem = false;
            }
            startSystemSpeechChannel(myGen, ptt, keyCode, sessionUseAiForSystem);
        }
    }

    /** 权限申请回调（由 MainActivity.onRequestPermissionsResult 转发）。 */
    void onPermissionResult(boolean granted) {
        boolean shouldStart = pendingStartAfterPermission && pendingStartWasPtt == false && granted;
        boolean wasPttPending = pendingStartAfterPermission && pendingStartWasPtt && granted;
        boolean hadPending = pendingStartAfterPermission;
        pendingStartAfterPermission = false;
        if (!hadPending) return;

        if (granted) {
            if (wasPttPending) {
                toast("麦克风已授权，请重新按住音量键说话");
                if (state == STATE_IDLE && voiceCard.getVisibility() == View.VISIBLE) resetVoiceCardToHint("已获麦克风权限", "按住音量键说话，松开自动识别");
            } else if (shouldStart || !wasPttPending) {
                startSession(false, -1, true);
            }
        } else {
            state = STATE_IDLE;
            updateMicButtonStyle();
            toast("未授予麦克风权限，无法语音录入");
            hideVoiceCard();
        }
    }

    // ===================== 通道 1：AudioRecord 原声直传 DeepSeek ASR =====================

    private void startAudioRecordChannel(final int myGen, final boolean ptt, int keyCode) {
        VoiceAudioRecorder rec = new VoiceAudioRecorder(!ptt && VoiceQsoSettings.autoStopOnSilence(activity),
                ptt ? VoiceAudioRecorder.PTT_MAX_DURATION_MS : VoiceAudioRecorder.MAX_DURATION_MS);
        state = ptt ? STATE_RECORDING_PTT : STATE_RECORDING_TAP;
        activePttKeyCode = ptt ? keyCode : -1;
        pttTriggeredByVolume = ptt;
        startTimeMs = SystemClock.elapsedRealtime();
        timeSuffixText = "0.0s";

        boolean ok = rec.start(activity, new VoiceAudioRecorder.Listener() {
            @Override
            public void onProgress(float level01, long elapsedMs) {
                if (myGen != generation || state != STATE_RECORDING_TAP && state != STATE_RECORDING_PTT) return;
                waveView.setLevel(level01);
            }

            @Override
            public void onAutoStop(boolean reachedMax) {
                if (myGen != generation) return;
                if (state == STATE_RECORDING_PTT) {
                    // PTT 绝不因说话中途停顿/静音自动结束；仅响应松手，或 60s 硬上限安全收尾
                    if (reachedMax) finishRecording(true);
                    return;
                }
                if (state == STATE_RECORDING_TAP) finishRecording(false);
            }

            @Override
            public void onError(String message) {
                if (myGen != generation) return;
                cancelActiveResourcesOnly();
                state = STATE_IDLE;
                updateMicButtonStyle();
                showInlineError("麦克风启动失败", message);
            }
        });

        if (!ok) {
            state = STATE_IDLE;
            updateMicButtonStyle();
            showInlineError("无法开启麦克风", "请检查系统是否允许本应用使用麦克风");
            return;
        }
        audioRecorder = rec;
        enterRecordingVisuals(myGen, ptt, true);
    }

    // ===================== 通道 2：系统 SpeechRecognizer 听写 =====================

    private void startSystemSpeechChannel(final int myGen, final boolean ptt, int keyCode, boolean useAi) {
        boolean available;
        try {
            available = SpeechRecognizer.isRecognitionAvailable(activity);
        } catch (Throwable t) {
            available = false;
        }
        if (!available) {
            state = STATE_IDLE;
            updateMicButtonStyle();
            showInlineError("本机未提供系统语音识别服务",
                    "当前模式依赖系统语音听写；可在设置中切换「AI 原声直传」使用云端识别");
            return;
        }

        SpeechRecognizer sr;
        try {
            sr = SpeechRecognizer.createSpeechRecognizer(activity);
        } catch (Throwable t) {
            state = STATE_IDLE;
            updateMicButtonStyle();
            showInlineError("语音听写初始化失败", "系统语音服务暂不可用，请改用 AI 原声直传");
            return;
        }
        speechRecognizer = sr;
        sessionUseAiForSystem = useAi;

        sr.setRecognitionListener(buildSystemRecognitionListener(myGen));

        state = ptt ? STATE_RECORDING_PTT : STATE_RECORDING_TAP;
        activePttKeyCode = ptt ? keyCode : -1;
        pttTriggeredByVolume = ptt;
        pttStopRequested = false;
        pttEmptyRestartCount = 0;
        startTimeMs = SystemClock.elapsedRealtime();
        timeSuffixText = "0.0s";
        try {
            sr.startListening(buildSpeechIntent(ptt));
        } catch (Throwable t) {
            destroySpeechRecognizer();
            state = STATE_IDLE;
            updateMicButtonStyle();
            showInlineError("无法启动系统听写", "请检查系统语音服务状态");
            return;
        }
        enterRecordingVisuals(myGen, ptt, sessionUseAiForSystem);
    }

    private Intent buildSpeechIntent(boolean ptt) {
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
        // 请求系统放宽静音判停时长（支持该参数的 ROM 直接延长到 30s；不支持的 ROM 由分段续听无缝衔接）
        intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, ptt ? 30000L : 5000L);
        intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, ptt ? 30000L : 1500L);
        intent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, ptt ? 30000L : 1800L);
        return intent;
    }

    private RecognitionListener buildSystemRecognitionListener(final int myGen) {
        return new RecognitionListener() {
            @Override
            public void onReadyForSpeech(Bundle params) {
                if (myGen != generation) return;
                if (state == STATE_RECORDING_PTT) {
                    transcriptTv.setVisibility(View.VISIBLE);
                    transcriptTv.setText(pttTranscriptBuf.length() > 0
                            ? "实时听写：" + pttTranscriptBuf.toString()
                            : "PTT 聆听中，请说话（停顿不自动停，松手结束）…");
                } else if (state == STATE_RECORDING_TAP) {
                    transcriptTv.setVisibility(View.VISIBLE);
                    transcriptTv.setText("聆听就绪，请说出呼号与通联参数…");
                }
            }

            @Override
            public void onBeginningOfSpeech() {
                if (myGen != generation) return;
                refreshRecordingTitle();
            }

            @Override
            public void onRmsChanged(float rmsdB) {
                if (myGen != generation) return;
                if (state != STATE_RECORDING_TAP && state != STATE_RECORDING_PTT) return;
                float lv = (rmsdB + 2f) / 12f;
                if (lv < 0.05f) lv = 0.05f;
                if (lv > 1f) lv = 1f;
                waveView.setLevel(lv);
            }

            @Override
            public void onBufferReceived(byte[] buffer) { }

            @Override
            public void onEndOfSpeech() {
                if (myGen != generation) return;
                if (state == STATE_RECORDING_PTT) {
                    // 关键修复：系统自带端点判停绝不结束 PTT！手指未松保持录音态，由后续分段结果继续接续
                    if (!pttStopRequested) {
                        waveView.setMode(VoiceWaveView.MODE_RECORDING);
                        refreshRecordingTitle();
                        transcriptTv.setVisibility(View.VISIBLE);
                        if (pttTranscriptBuf.length() == 0) {
                            transcriptTv.setText("持续聆听中（停顿可换气），松手后统一识别…");
                        }
                    } else {
                        armSpeechTimeout(myGen);
                    }
                    return;
                }
                if (state == STATE_RECORDING_TAP) {
                    state = STATE_PROCESSING;
                    ui.removeCallbacks(uiTicker);
                    updateMicButtonStyle();
                    setIdleControlsVisible(false, true, false);
                    waveView.setMode(VoiceWaveView.MODE_LOADING);
                    statusTitle.setText("说话结束，正在整理听写结果…");
                    armSpeechTimeout(myGen);
                }
            }

            @Override
            public void onError(int error) {
                if (myGen != generation) return;
                if (state == STATE_RECORDING_PTT
                        && (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)) {
                    clearSpeechTimeout();
                    destroySpeechRecognizer();
                    if (pttStopRequested) {
                        flushPttTranscriptBuffer(myGen);
                    } else {
                        pttEmptyRestartCount++;
                        transcriptTv.setVisibility(View.VISIBLE);
                        if (pttTranscriptBuf.length() > 0) {
                            transcriptTv.setText("实时听写：" + pttTranscriptBuf.toString());
                        } else {
                            transcriptTv.setText("等待人声…（松手结束识别）");
                        }
                        schedulePttRestart(myGen, 220L);
                    }
                    return;
                }
                clearSpeechTimeout();
                pttStopRequested = false;
                pttTranscriptBuf.setLength(0);
                destroySpeechRecognizer();
                state = STATE_IDLE;
                updateMicButtonStyle();
                String tip;
                switch (error) {
                    case SpeechRecognizer.ERROR_NO_MATCH:
                    case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:
                        tip = "没有听清人声，请靠近麦克风说清楚一些再试"; break;
                    case SpeechRecognizer.ERROR_NETWORK:
                    case SpeechRecognizer.ERROR_NETWORK_TIMEOUT:
                        tip = "系统语音服务网络异常，可切换「AI 原声直传」"; break;
                    case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:
                        tip = "缺少麦克风权限，请到系统设置中允许"; break;
                    case SpeechRecognizer.ERROR_AUDIO:
                        tip = "麦克风音频读取异常（可能被其它应用占用）"; break;
                    default:
                        tip = "系统语音识别未完成（错误码 " + error + "）";
                }
                showInlineError("未能完成听写", tip);
            }

            @Override
            public void onResults(Bundle results) {
                if (myGen != generation) return;
                clearSpeechTimeout();
                ArrayList<String> list = results != null
                        ? results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) : null;
                String best = "";
                if (list != null) {
                    for (String s : list) {
                        if (s != null && s.trim().length() > 0) { best = s.trim(); break; }
                    }
                }
                if (state == STATE_RECORDING_PTT) {
                    destroySpeechRecognizer();
                    if (best.length() > 0) appendPttTranscript(best);
                    if (pttStopRequested) {
                        flushPttTranscriptBuffer(myGen);
                    } else {
                        pttEmptyRestartCount = 0; // 有听写产出说明收音正常，清零空段计数
                        transcriptTv.setVisibility(View.VISIBLE);
                        transcriptTv.setText("实时听写：" + pttTranscriptBuf.toString());
                        schedulePttRestart(myGen, 200L);
                    }
                    return;
                }
                destroySpeechRecognizer();
                if (best.length() == 0) {
                    state = STATE_IDLE;
                    updateMicButtonStyle();
                    showInlineError("没有听清内容", "请再说一遍，例如：对方呼号 二十米 信号五九");
                    return;
                }
                processTranscript(best, myGen, sessionUseAiForSystem);
            }

            @Override
            public void onPartialResults(Bundle partialResults) {
                if (myGen != generation) return;
                if (state != STATE_RECORDING_TAP && state != STATE_RECORDING_PTT) return;
                if (partialResults == null) return;
                ArrayList<String> list = partialResults.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (list != null && list.size() > 0 && list.get(0) != null && list.get(0).trim().length() > 0) {
                    transcriptTv.setVisibility(View.VISIBLE);
                    String cur = list.get(0).trim();
                    if (state == STATE_RECORDING_PTT && pttTranscriptBuf.length() > 0) {
                        transcriptTv.setText("实时听写：" + pttTranscriptBuf.toString() + " " + cur);
                    } else {
                        transcriptTv.setText("实时听写：" + cur);
                    }
                }
            }

            @Override
            public void onEvent(int eventType, Bundle params) { }
        };
    }

    private void appendPttTranscript(String s) {
        if (s == null) return;
        String t = s.trim();
        if (t.length() == 0) return;
        String existing = pttTranscriptBuf.toString();
        if (existing.endsWith(t)) return; // 防个别 ROM 重复回调同一句
        if (existing.length() > 0) pttTranscriptBuf.append(' ');
        pttTranscriptBuf.append(t);
    }

    private void flushPttTranscriptBuffer(int myGen) {
        String text = pttTranscriptBuf.toString().trim();
        pttTranscriptBuf.setLength(0);
        pttStopRequested = false;
        destroySpeechRecognizer();
        if (text.length() > 0) {
            processTranscript(text, myGen, sessionUseAiForSystem);
        } else {
            state = STATE_IDLE;
            updateMicButtonStyle();
            showInlineError("没有听清内容", "请按住音量键清晰说出呼号与参数后再松开");
        }
    }

    private void schedulePttRestart(final int myGen, long delayMs) {
        if (myGen != generation || state != STATE_RECORDING_PTT || pttStopRequested || released) return;
        if (SystemClock.elapsedRealtime() - startTimeMs >= VoiceAudioRecorder.PTT_MAX_DURATION_MS) {
            // 60 秒硬上限到点：正常收尾已收录内容，防止忘记松手一直耗电
            pttStopRequested = true;
            enterProcessingVisuals("已达 60 秒上限，正在整理听写结果…");
            flushPttTranscriptBuffer(myGen);
            return;
        }
        if (pttRestartPending) return;
        pttRestartPending = true;
        pendingPttRestartRunnable = new Runnable() {
            @Override
            public void run() {
                pttRestartPending = false;
                pendingPttRestartRunnable = null;
                launchPttSpeechSegment(myGen);
            }
        };
        ui.postDelayed(pendingPttRestartRunnable, delayMs);
    }

    private void launchPttSpeechSegment(final int myGen) {
        if (myGen != generation || state != STATE_RECORDING_PTT || pttStopRequested || released) return;
        if (pttEmptyRestartCount > 40) {
            flushPttTranscriptBuffer(myGen);
            return;
        }
        destroySpeechRecognizer();
        try {
            SpeechRecognizer sr = SpeechRecognizer.createSpeechRecognizer(activity);
            speechRecognizer = sr;
            sr.setRecognitionListener(buildSystemRecognitionListener(myGen));
            sr.startListening(buildSpeechIntent(true));
        } catch (Throwable t) {
            destroySpeechRecognizer();
            pttEmptyRestartCount++;
            schedulePttRestart(myGen, 350L);
        }
    }

    /** 当前是否正处于物理按键 PTT 会话中。 */
    public boolean isPttSessionActive() {
        return !released && state == STATE_RECORDING_PTT;
    }

    /** 窗口失去焦点（系统弹窗/多任务切换）时安全收尾并释放按压锁定，防松手事件丢失卡死麦克风。 */
    public void handleWindowFocusLost() {
        pttOwnedPressCycle = false;
        if (state == STATE_RECORDING_PTT) {
            finishRecording(true);
        }
    }

    private void enterRecordingVisuals(int myGen, boolean ptt, boolean showFinishBtn) {
        updateMicButtonStyle();
        setIdleControlsVisible(showFinishBtn, true, false);
        waveView.setColor(p.accent);
        waveView.setMode(VoiceWaveView.MODE_RECORDING);
        waveView.setLevel(0.2f);
        transcriptTv.setVisibility(View.VISIBLE);
        transcriptTv.setText(sessionUsedSystemAsr
                ? (ptt ? "正在聆听，说话中途停顿可换气，松手统一识别…" : "准备聆听…")
                : (ptt ? "正在采集原声，说完松手结束（不会因停顿自动停）" : "正在采集原声，说完停顿约 1.1 秒自动结束"));
        resultTv.setVisibility(View.GONE);
        altScroll.setVisibility(View.GONE);
        refreshRecordingTitle();
        ui.removeCallbacks(uiTicker);
        ui.postDelayed(uiTicker, 100);
    }

    private void refreshRecordingTitle() {
        if (state != STATE_RECORDING_TAP && state != STATE_RECORDING_PTT) return;
        if (state == STATE_RECORDING_PTT) {
            statusTitle.setText("按住说话 " + timeSuffixText + " · 松手结束");
        } else {
            statusTitle.setText("正在聆听 " + timeSuffixText + " · 说完自动停");
        }
    }

    // ===================== 结束与收尾 =====================

    void finishRecording(boolean fromPttRelease) {
        if (state != STATE_RECORDING_TAP && state != STATE_RECORDING_PTT) return;
        ui.removeCallbacks(uiTicker);

        if (audioRecorder != null) {
            long elapsed = SystemClock.elapsedRealtime() - startTimeMs;
            VoiceAudioRecorder rec = audioRecorder;
            audioRecorder = null;
            if (elapsed < VoiceAudioRecorder.MIN_VALID_MS) {
                rec.cancel();
                state = STATE_IDLE;
                updateMicButtonStyle();
                showInlineError("录音时间太短", "请按住音量键多说一会儿（或点「语音」后稍等片刻）");
                return;
            }
            byte[] wav = rec.stopAndGetWav();
            enterProcessingVisuals("正在上传语音听写…");
            processWavOnCloud(wav, generation);
            return;
        }

        if (state == STATE_RECORDING_PTT || speechRecognizer != null) {
            if (state == STATE_RECORDING_PTT || pttTriggeredByVolume) {
                pttStopRequested = true;
                if (pendingPttRestartRunnable != null) {
                    ui.removeCallbacks(pendingPttRestartRunnable);
                    pendingPttRestartRunnable = null;
                    pttRestartPending = false;
                }
                enterProcessingVisuals("松手结束，正在整理听写结果…");
                if (speechRecognizer != null) {
                    try { speechRecognizer.stopListening(); } catch (Throwable ignored) { }
                    armSpeechTimeout(generation);
                } else {
                    // 正处于 200ms 分段重启间隙松手：立即汇总已收录分段文本出结果
                    flushPttTranscriptBuffer(generation);
                }
                return;
            }
            enterProcessingVisuals("说话结束，正在整理听写结果…");
            try { speechRecognizer.stopListening(); } catch (Throwable ignored) { }
            armSpeechTimeout(generation);
        }
    }

    private void processWavOnCloud(final byte[] wav, final int myGen) {
        if (wav == null || wav.length <= 44) {
            state = STATE_IDLE;
            updateMicButtonStyle();
            showInlineError("未录到有效声音", "请检查麦克风是否被遮挡");
            return;
        }
        // 主线程一次性抓取不可变配置与表单快照，后台线程绝不触碰 View
        final String baseUrl = VoiceQsoSettings.baseUrl(activity);
        final String apiKey = VoiceQsoSettings.apiKey(activity);
        final String model = VoiceQsoSettings.model(activity);
        final VoiceQsoParser.Hints hints = panel.voiceHints();
        final AiVoiceEngine.HttpTransport transport = transportForTesting != null
                ? transportForTesting : new AiVoiceEngine.DefaultHttpTransport();

        executor.execute(new Runnable() {
            @Override
            public void run() {
                if (myGen != generation) return;
                final String transcript;
                try {
                    transcript = AiVoiceEngine.transcribeWav(transport, baseUrl, apiKey, wav);
                } catch (final Exception asrErr) {
                    ui.post(new Runnable() {
                        public void run() {
                            if (myGen != generation) return;
                            state = STATE_IDLE;
                            updateMicButtonStyle();
                            String msg = asrErr.getMessage() != null ? asrErr.getMessage()
                                    : AiVoiceEngine.friendlyError(asrErr, "听写失败");
                            showInlineError("云端听写未完成", msg + "；无网可切换「纯本地离线」");
                        }
                    });
                    return;
                }

                if (myGen != generation) return;
                lastAsrTextForRecord = transcript != null ? transcript.trim() : "";
                if (transcript == null || transcript.trim().length() == 0) {
                    ui.post(new Runnable() {
                        public void run() {
                            if (myGen != generation) return;
                            state = STATE_IDLE;
                            updateMicButtonStyle();
                            showInlineError("没有听到有效人声", "请靠近麦克风，清晰说出呼号后再试");
                        }
                    });
                    return;
                }

                ui.post(new Runnable() {
                    public void run() {
                        if (myGen != generation) return;
                        statusTitle.setText("AI 正在纠正呼号与参数…");
                        transcriptTv.setVisibility(View.VISIBLE);
                        transcriptTv.setText("原声听写：" + transcript);
                    }
                });

                VoiceQsoResult finalResult;
                try {
                    finalResult = AiVoiceEngine.parseTextWithAi(transport, baseUrl, apiKey, model, transcript, hints, VoiceQsoSettings.thinkingEffort(activity));
                } catch (final Exception aiErr) {
                    // AI 纠错接口失败（欠费/超时/限流）但 ASR 文字已在手：用本地规则抢救！
                    finalResult = VoiceQsoParser.parse(transcript, hints);
                    finalResult.note = "AI 纠错暂不可用，已用本地规则解析转写文字（" + shortReason(aiErr) + "）";
                }
                finalResult.asrTranscript = transcript != null ? transcript.trim() : transcript;
                final VoiceQsoResult toDeliver = finalResult;
                ui.post(new Runnable() {
                    public void run() {
                        deliverResult(toDeliver, myGen);
                    }
                });
            }
        });
    }

    /** 处理一段已知文本（系统听写结果或测试直接输入）：可选 AI 纠错，失败自动回退本地规则。 */
    void processTranscript(String transcript, final int myGen, boolean useAi) {
        if (myGen != generation || released) return;
        final String text = transcript != null ? transcript.trim() : "";
        lastAsrTextForRecord = text;
        if (lastProcessStartMs <= 0L) lastProcessStartMs = SystemClock.elapsedRealtime();
        if (text.length() == 0) {
            state = STATE_IDLE;
            updateMicButtonStyle();
            showInlineError("未听到有效内容", "请重说一遍呼号");
            return;
        }

        transcriptTv.setVisibility(View.VISIBLE);
        transcriptTv.setText("识别原文：" + text);
        final VoiceQsoParser.Hints hints = panel.voiceHints();
        final String apiKey = VoiceQsoSettings.apiKey(activity);

        if (!useAi || apiKey.length() == 0) {
            state = STATE_PROCESSING;
            updateMicButtonStyle();
            enterProcessingVisuals(useAi ? "正在使用本地规则解析…" : "本地离线规则解析中…");
            final String note = (useAi && apiKey.length() == 0) ? "未填写 API Key，已使用本地规则解析" : "";
            ui.postDelayed(new Runnable() {
                public void run() {
                    if (myGen != generation) return;
                    VoiceQsoResult r = VoiceQsoParser.parse(text, hints);
                    r.rawText = text;
                    r.asrTranscript = text;
                    r.source = "LOCAL";
                    r.note = note;
                    deliverResult(r, myGen);
                }
            }, 160);
            return;
        }

        enterProcessingVisuals("AI 正在纠正呼号与参数…");
        final String baseUrl = VoiceQsoSettings.baseUrl(activity);
        final String model = VoiceQsoSettings.model(activity);
        final AiVoiceEngine.HttpTransport transport = transportForTesting != null
                ? transportForTesting : new AiVoiceEngine.DefaultHttpTransport();
        executor.execute(new Runnable() {
            @Override
            public void run() {
                if (myGen != generation) return;
                VoiceQsoResult result;
                try {
                    result = AiVoiceEngine.parseTextWithAi(transport, baseUrl, apiKey, model, text, hints, VoiceQsoSettings.thinkingEffort(activity));
                } catch (Exception aiErr) {
                    result = VoiceQsoParser.parse(text, hints);
                    result.note = "AI 纠错暂不可用，已用本地规则解析（" + shortReason(aiErr) + "）";
                    result.asrTranscript = text;
                }
                final VoiceQsoResult toDeliver = result;
                ui.post(new Runnable() {
                    public void run() { deliverResult(toDeliver, myGen); }
                });
            }
        });
    }

    // 测试专用传输注入点（不对外暴露，仅同包测试设置）
    static volatile AiVoiceEngine.HttpTransport transportForTesting;

    // ===================== 结果投递与 UI 呈现 =====================

    private void deliverResult(final VoiceQsoResult r, final int myGen) {
        if (myGen != generation || released) return;
        state = STATE_IDLE;
        ui.removeCallbacks(uiTicker);
        updateMicButtonStyle();
        setIdleControlsVisible(false, false, true);
        waveView.setColor(p.ok);
        waveView.setMode(VoiceWaveView.MODE_DONE);

        if (r.clearCommand) {
            panel.clearDraftFromVoice();
            statusTitle.setText("已通过语音清空草稿");
            transcriptTv.setVisibility(r.rawText.length() > 0 ? View.VISIBLE : View.GONE);
            transcriptTv.setText("口令：" + r.rawText);
            resultTv.setVisibility(View.VISIBLE);
            resultTv.setTextColor(p.ok);
            resultTv.setText("呼号、网格与备注已清空，时间已重置");
            recordVoiceHistory("CLEAR", r, "语音口令：清空表单草稿", null);
            altScroll.setVisibility(View.GONE);
            scheduleAutoHide(myGen, 2600L);
            return;
        }

        // 「记录」口令兜底：若用户只说了「记录 / 保存」而表单里已经有呼号，直接保存当前表单！
        boolean bareSaveCommand = r.saveCommand && r.call.length() == 0 && !r.hasNonCommandFields();
        if (bareSaveCommand && panel.hasCallDraftForVoice()) {
            boolean ok = panel.saveQuickQso(true);
            statusTitle.setText(ok ? "语音口令「记录」已保存当前表单" : "保存未完成，请检查表单");
            resultTv.setText(ok ? "已记录当前对方呼号与参数" : "请先确认呼号格式");
            recordVoiceHistory("SAVE", r, ok ? "语音口令「记录」：已保存当前表单" : "语音口令「记录」：保存未完成", null);
            resultTv.setTextColor(ok ? p.ok : p.warn);
            altScroll.setVisibility(View.GONE);
            scheduleAutoHide(myGen, 2800L);
            return;
        }

        List<String> changed = panel.applyVoiceResult(r);
        boolean validCall = r.call.length() > 0 && VoiceQsoParser.isPlausibleCallsign(r.call);

        StringBuilder sb = new StringBuilder();
        if (changed.size() > 0) {
            sb.append("已填入 ");
            for (int i = 0; i < changed.size(); i++) {
                if (i > 0) sb.append(" · ");
                sb.append(changed.get(i));
            }
        } else if (validCall) {
            sb.append("呼号 ");
        }
        statusTitle.setText(sb.length() > 0 ? sb.toString() : (validCall ? "已识别对方呼号" : "未提取到可靠呼号，请补充"));

        transcriptTv.setVisibility(r.rawText != null && r.rawText.length() > 0 ? View.VISIBLE : View.GONE);
        transcriptTv.setText("识别原文：" + (r.rawText != null ? r.rawText : ""));

        resultTv.setVisibility(View.VISIBLE);
        String note = r.note != null && r.note.length() > 0 ? r.note : ("AI".equals(r.source) ? "AI 语义纠错完成" : "本地规则解析");
        String baseText;
        if (r.call.length() == 0 && !validCall) {
            resultTv.setTextColor(p.warn);
            baseText = note + (r.altCalls.size() > 0 ? "；未强行写入，可点备选或手动输入" : "；未确认呼号未强行写入，请补充");
        } else {
            resultTv.setTextColor(p.sub);
            baseText = note + "（高亮蓝框为本次填入项）";
        }
        StringBuilder detailEcho = new StringBuilder();
        if (changed.contains("QTH") && r.qth != null && r.qth.length() > 0) detailEcho.append("QTH「").append(r.qth).append("」");
        if (changed.contains("备注") && r.comment != null && r.comment.length() > 0) {
            if (detailEcho.length() > 0) detailEcho.append(" ");
            detailEcho.append("备注「").append(r.comment).append("」");
        }
        if (detailEcho.length() > 0) {
            baseText = baseText + "\n详细栏已写入：" + detailEcho.toString();
        }
        resultTv.setText(baseText);

        buildAltButtons(r.altCalls, myGen);
        recordVoiceHistory("AI".equals(r.source) ? "AI_OK" : "LOCAL_OK", r, null, null);

        // 自动保存（开启自动保存开关或说出「记录」口令，且呼号必须合法）
        boolean autoSave = (r.saveCommand || VoiceQsoSettings.autoSaveQso(activity)) && validCall;
        if (autoSave) {
            final String savedCall = r.call;
            pendingAutoSaveRunnable = new Runnable() {
                public void run() {
                    if (myGen != generation || released) return;
                    boolean ok = panel.saveQuickQso(true);
                    if (!ok) {
                        statusTitle.setText("自动保存未完成，请核对后手动点「记录」");
                    } else {
                        statusTitle.setText("已自动记录 QSO · " + savedCall);
                        resultTv.setTextColor(p.ok);
                        resultTv.setText("语音入库成功 · 波段频率保留可继续速记下一笔");
                    }
                }
            };
            ui.postDelayed(pendingAutoSaveRunnable, 360L);
        } else if (r.altCalls.size() == 0) {
            scheduleAutoHide(myGen, 6000L);
        }
    }

    private void buildAltButtons(final List<String> alts, final int myGen) {
        altRow.removeAllViews();
        if (alts == null || alts.size() == 0) {
            altScroll.setVisibility(View.GONE);
            return;
        }
        altScroll.setVisibility(View.VISIBLE);
        TextView label = makeText("备选", 11.5f, p.sub, false);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(-2, dp(28));
        llp.rightMargin = dp(8);
        llp.gravity = Gravity.CENTER_VERTICAL;
        altRow.addView(label, llp);

        for (final String alt : alts) {
            final TextView chip = makeText(alt, 13f, p.accent, true);
            chip.setGravity(Gravity.CENTER);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(14));
            bg.setColor(p.accentSoftStrong);
            chip.setBackground(bg);
            chip.setPadding(dp(12), 0, dp(12), 0);
            Motion.pressFeedback(chip, 0.93f);
            chip.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (myGen != generation) return;
                    panel.applyVoiceAltCall(alt);
                    Motion.pop(v);
                    chip.setBackground(solidRound(p.accent, dp(14)));
                    chip.setTextColor(Color.WHITE);
                    statusTitle.setText("已切换为备选呼号 · " + alt);
                    resultTv.setText("请核对无误后点右侧「记录」保存");
                    resultTv.setTextColor(p.sub);
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(28));
            lp.rightMargin = dp(6);
            altRow.addView(chip, lp);
        }
    }

    private void enterProcessingVisuals(String title) {
        lastProcessStartMs = SystemClock.elapsedRealtime();
        state = STATE_PROCESSING;
        ui.removeCallbacks(uiTicker);
        updateMicButtonStyle();
        setIdleControlsVisible(false, true, false);
        waveView.setColor(p.accent);
        waveView.setMode(VoiceWaveView.MODE_LOADING);
        statusTitle.setText(title);
        resultTv.setVisibility(View.GONE);
        altScroll.setVisibility(View.GONE);
        showVoiceCard();
    }

    /** 从历史记录回填结果到表单展示卡：只重现状态卡，绝不重新写历史记录，也绝不触发自动保存。 */
    void replayFromHistory(VoiceQsoResult r) {
        if (r == null || released) return;
        hideAutoTasks();
        clearSpeechTimeout();
        generation++; // 令此前排队的延时回调失效，防抢占回填展示
        state = STATE_IDLE;
        ui.removeCallbacks(uiTicker);
        updateMicButtonStyle();
        setIdleControlsVisible(false, false, true);
        waveView.setColor(p.accent);
        waveView.setMode(VoiceWaveView.MODE_DONE);
        statusTitle.setText("已从识别记录回填 · 待手动确认");
        String raw = r.rawText != null && r.rawText.length() > 0 ? r.rawText : r.asrTranscript;
        transcriptTv.setVisibility(raw != null && raw.length() > 0 ? View.VISIBLE : View.GONE);
        transcriptTv.setText("识别原文：" + (raw != null ? raw : ""));
        resultTv.setVisibility(View.VISIBLE);
        resultTv.setTextColor(p.sub);
        String txt = "历史回填仅填入表单，不会自动保存，请核对后点「记录」入库";
        if (r.note != null && r.note.length() > 0) txt += "\n原识别说明：" + r.note;
        resultTv.setText(txt);
        buildAltButtons(r.altCalls, generation);
        showVoiceCard();
    }

    private static String shortReason(Throwable e) {
        String m = e != null ? e.getMessage() : "";
        if (m == null || m.trim().length() == 0) return "接口调用异常";
        m = m.replace('\n', ' ').replace('\r', ' ').trim();
        if (m.length() > 56) m = m.substring(0, 56) + "…";
        return m;
    }

    private void recordVoiceHistory(String status, VoiceQsoResult r, String customSummary, String errorMsg) {
        try {
            long nowElapsed = SystemClock.elapsedRealtime();
            long cost = lastProcessStartMs > 0 ? Math.max(0L, nowElapsed - lastProcessStartMs) : 0L;
            lastProcessStartMs = 0L;
            VoiceHistoryStore.Item it = new VoiceHistoryStore.Item();
            it.timeMs = System.currentTimeMillis();
            it.costMs = cost;
            it.entryMode = lastEntryChannel != null ? lastEntryChannel : "点按语音";
            int eff = VoiceQsoSettings.effectiveMode(activity);
            String baseCh = eff == VoiceQsoSettings.MODE_AI_DIRECT ? "AI 原声直传"
                    : (eff == VoiceQsoSettings.MODE_SYSTEM_ASR_AI ? "系统听写+AI纠错" : "纯本地离线");
            if (r != null && "LOCAL".equals(r.source) && eff != VoiceQsoSettings.MODE_LOCAL_ONLY) {
                baseCh = baseCh + "（本地规则兜底）";
            } else if (r != null && "AI".equals(r.source)) {
                baseCh = baseCh + " · AI已纠错";
            } else if (r != null && eff != VoiceQsoSettings.MODE_LOCAL_ONLY && r.asrTranscript != null && r.llmRawOutput != null && r.llmRawOutput.length() > 0) {
                baseCh = baseCh + " · AI已纠错";
            }
            it.channel = baseCh;
            it.status = status;
            if (r != null) {
                it.asrText = r.asrTranscript != null && r.asrTranscript.length() > 0 ? r.asrTranscript
                        : (r.rawText != null && r.rawText.length() > 0 ? r.rawText : lastAsrTextForRecord);
                it.llmRaw = r.llmRawOutput != null ? r.llmRawOutput : "";
                it.systemPrompt = r.systemPromptUsed != null ? r.systemPromptUsed : "";
                it.reasoningContent = r.reasoningContent != null ? r.reasoningContent : "";
                it.reasoningEffort = VoiceQsoSettings.thinkingEffort(activity);
                it.resultJson = r.toJson();
                it.note = r.note != null ? r.note : "";
                it.resultSummary = customSummary != null && customSummary.length() > 0 ? customSummary : buildResultSummary(r);
            } else {
                it.asrText = lastAsrTextForRecord != null ? lastAsrTextForRecord : "";
                it.resultSummary = customSummary != null ? customSummary : "";
                it.errorMsg = errorMsg != null ? errorMsg : "";
            }
            VoiceHistoryStore.add(activity, it);
        } catch (Throwable ignored) {
            // 历史记录写入绝不阻塞或破坏语音识别主流程
        }
    }

    private static String buildResultSummary(VoiceQsoResult r) {
        if (r == null) return "";
        StringBuilder sb = new StringBuilder();
        if (r.call.length() > 0) sb.append(r.call);
        else sb.append("未提取到呼号");
        if (r.band.length() > 0 || r.freq.length() > 0) {
            sb.append(" · ");
            if (r.band.length() > 0) sb.append(r.band);
            if (r.freq.length() > 0) sb.append(" ").append(r.freq);
        }
        if (r.mode.length() > 0) sb.append(" · ").append(r.mode);
        if (r.rstSent.length() > 0) sb.append(" · ").append(r.rstSent).append("/").append(r.rstRcvd.length() > 0 ? r.rstRcvd : r.rstSent);
        if (r.rig.length() > 0) sb.append(" · ").append(r.rig);
        if (r.antenna.length() > 0) sb.append(" · 天线 ").append(r.antenna);
        if (r.power.length() > 0) sb.append(" · ").append(r.power).append("W");
        if (r.qth.length() > 0) sb.append(" · QTH ").append(r.qth);
        if (r.comment.length() > 0) sb.append(" · ").append(r.comment);
        return sb.toString();
    }

    private void showInlineError(String title, String detail) {
        hideAutoTasks();
        clearSpeechTimeout();
        setIdleControlsVisible(false, false, true);
        waveView.setColor(p.warn);
        waveView.setMode(VoiceWaveView.MODE_IDLE);
        statusTitle.setText(title);
        transcriptTv.setVisibility(View.GONE);
        resultTv.setVisibility(View.VISIBLE);
        resultTv.setTextColor(p.danger);
        resultTv.setText(detail);
        altScroll.setVisibility(View.GONE);
        showVoiceCard();
        recordVoiceHistory("ERROR", null, title, title + "：" + detail);
        scheduleAutoHide(generation, 5200L);
    }

    private void resetVoiceCardToHint(String title, String detail) {
        setIdleControlsVisible(false, false, true);
        waveView.setMode(VoiceWaveView.MODE_IDLE);
        waveView.setColor(p.accent);
        statusTitle.setText(title);
        transcriptTv.setVisibility(View.GONE);
        resultTv.setVisibility(View.VISIBLE);
        resultTv.setTextColor(p.sub);
        resultTv.setText(detail);
        altScroll.setVisibility(View.GONE);
    }

    // ===================== 取消 / 切页 / 销毁清理 =====================

    /** 点「取消」按钮。 */
    void cancelCurrentSession() {
        generation++;
        pendingStartAfterPermission = false;
        cancelActiveResourcesOnly();
        state = STATE_IDLE;
        updateMicButtonStyle();
        hideVoiceCard();
    }

    /** 切离通联 Tab / App 退后台时调用：安全停录、取消回调，避免后台继续占用麦克风。 */
    public void cancelForHostPauseOrPageLeave() {
        pttOwnedPressCycle = false;
        if (state == STATE_IDLE && !isVoiceCardVisible()) return;
        generation++;
        pendingStartAfterPermission = false;
        cancelActiveResourcesOnly();
        state = STATE_IDLE;
        updateMicButtonStyle();
        hideVoiceCard();
    }

    void release() {
        released = true;
        generation++;
        cancelActiveResourcesOnly();
        ui.removeCallbacksAndMessages(null);
        try { executor.shutdownNow(); } catch (Throwable ignored) { }
    }

    private void cancelActiveResourcesOnly() {
        hideAutoTasks();
        clearSpeechTimeout();
        ui.removeCallbacks(uiTicker);
        if (audioRecorder != null) {
            audioRecorder.cancel();
            audioRecorder = null;
        }
        activePttKeyCode = -1;
        pttStopRequested = false;
        pttEmptyRestartCount = 0;
        pttRestartPending = false;
        pttTranscriptBuf.setLength(0);
        if (pendingPttRestartRunnable != null) {
            ui.removeCallbacks(pendingPttRestartRunnable);
            pendingPttRestartRunnable = null;
        }
        destroySpeechRecognizer();
        state = STATE_IDLE;
    }

    private void destroySpeechRecognizer() {
        if (speechRecognizer != null) {
            SpeechRecognizer sr = speechRecognizer;
            speechRecognizer = null;
            try { sr.cancel(); } catch (Throwable ignored) { }
            try { sr.destroy(); } catch (Throwable ignored) { }
        }
    }

    private void hideAutoTasks() {
        if (pendingAutoSaveRunnable != null) {
            ui.removeCallbacks(pendingAutoSaveRunnable);
            pendingAutoSaveRunnable = null;
        }
        if (pendingAutoHideRunnable != null) {
            ui.removeCallbacks(pendingAutoHideRunnable);
            pendingAutoHideRunnable = null;
        }
    }

    private void scheduleAutoHide(final int myGen, long delayMs) {
        if (pendingAutoHideRunnable != null) ui.removeCallbacks(pendingAutoHideRunnable);
        pendingAutoHideRunnable = new Runnable() {
            public void run() {
                if (myGen != generation || state != STATE_IDLE) return;
                hideVoiceCard();
            }
        };
        ui.postDelayed(pendingAutoHideRunnable, delayMs);
    }

    private void armSpeechTimeout(final int myGen) {
        clearSpeechTimeout();
        pendingSpeechTimeoutRunnable = new Runnable() {
            public void run() {
                if (myGen != generation) return;
                if (state != STATE_PROCESSING) return;
                if (pttTranscriptBuf.length() > 0) {
                    flushPttTranscriptBuffer(myGen);
                    return;
                }
                destroySpeechRecognizer();
                state = STATE_IDLE;
                updateMicButtonStyle();
                showInlineError("听写响应超时", "系统语音服务未及时返回结果，请重试或换 AI 原声直传");
            }
        };
        ui.postDelayed(pendingSpeechTimeoutRunnable, 6500L);
    }

    private void clearSpeechTimeout() {
        if (pendingSpeechTimeoutRunnable != null) {
            ui.removeCallbacks(pendingSpeechTimeoutRunnable);
            pendingSpeechTimeoutRunnable = null;
        }
    }

    // ===================== 外观与卡片构建 =====================

    private void updateMicButtonStyle() {
        if (micBtn == null) return;
        boolean active = (state == STATE_RECORDING_TAP || state == STATE_RECORDING_PTT);
        boolean busy = (state == STATE_PROCESSING);
        int fg = active ? Color.WHITE : (busy ? p.accent : p.accent);
        micBtn.setText(active ? "停止" : "语音");
        micBtn.setTextColor(fg);
        micBtn.setTypeface(null, active || busy ? Typeface.BOLD : Typeface.NORMAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(14));
        if (active) {
            bg.setColor(p.accent);
        } else {
            bg.setColor(busy ? p.accentSoftStrong : p.accentSoft);
            bg.setStroke(Math.max(1, dp(0.8f)), p.accentSoftStrong);
        }
        micBtn.setBackground(bg);
        MicGlyphDrawable icon = new MicGlyphDrawable(active ? Color.WHITE : p.accent);
        int sz = dp(14);
        icon.setBounds(0, 0, sz, sz);
        micBtn.setCompoundDrawables(icon, null, null, null);
        micBtn.setCompoundDrawablePadding(dp(3));
        if (micBtnStyleInited && active != lastMicBtnActive && Motion.animationsEnabled(micBtn.getContext())) {
            Motion.pop(micBtn);
        }
        lastMicBtnActive = active;
        micBtnStyleInited = true;
    }

    private void setIdleControlsVisible(boolean showFinish, boolean showCancel, boolean showClose) {
        finishBtn.setVisibility(showFinish ? View.VISIBLE : View.GONE);
        cancelBtn.setVisibility(showCancel ? View.VISIBLE : View.GONE);
        closeBtn.setVisibility(showClose ? View.VISIBLE : View.GONE);
    }

    private void showVoiceCard() {
        if (voiceCard == null) return;
        hideAutoTasksOnShowOnly();
        if (voiceCard.getVisibility() != View.VISIBLE) {
            voiceCard.setVisibility(View.VISIBLE);
            if (Motion.animationsEnabled(panel.getContext())) {
                voiceCard.setAlpha(0f);
                voiceCard.setTranslationY(-dp(8));
                voiceCard.animate().alpha(1f).translationY(0f).setDuration(240).start();
            } else {
                voiceCard.setAlpha(1f);
                voiceCard.setTranslationY(0f);
            }
        }
    }

    private void hideAutoTasksOnShowOnly() {
        // 仅清自动收起，不清已安排的自动保存（保存由取消显式清理）
        if (pendingAutoHideRunnable != null) {
            ui.removeCallbacks(pendingAutoHideRunnable);
            pendingAutoHideRunnable = null;
        }
    }

    private void hideVoiceCard() {
        if (voiceCard == null) return;
        if (voiceCard.getVisibility() == View.GONE) return;
        if (Motion.animationsEnabled(panel.getContext())) {
            voiceCard.animate().alpha(0f).setDuration(170).withEndAction(new Runnable() {
                public void run() {
                    if (state == STATE_IDLE) voiceCard.setVisibility(View.GONE);
                }
            }).start();
        } else {
            voiceCard.setVisibility(View.GONE);
            voiceCard.setAlpha(1f);
        }
    }

    private void buildVoiceCard(LinearLayout entryCard, View anchorAfter) {
        Context ctx = panel.getContext();
        FrameLayout outer = new FrameLayout(ctx);
        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(-1, -2);
        olp.topMargin = dp(9);
        outer.setLayoutParams(olp);
        outer.setVisibility(View.GONE);

        cardInner = new LinearLayout(ctx);
        cardInner.setOrientation(LinearLayout.VERTICAL);
        cardInner.setPadding(dp(11), dp(10), dp(11), dp(10));
        GradientDrawable cardBg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                p.dark ? new int[]{0xF01A2A44, 0xF0162034} : new int[]{0xF0F3F8FF, 0xF0E8F2FF});
        cardBg.setCornerRadius(dp(16));
        cardBg.setStroke(Math.max(1, dp(0.9f)), p.dark ? 0x4D5AA8FF : 0x333E8CFF);
        cardInner.setBackground(cardBg);
        outer.addView(cardInner, new FrameLayout.LayoutParams(-1, -2));

        LinearLayout topRow = new LinearLayout(ctx);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        cardInner.addView(topRow, new LinearLayout.LayoutParams(-1, -2));

        FrameLayout waveCircle = new FrameLayout(ctx);
        GradientDrawable circleBg = new GradientDrawable();
        circleBg.setShape(GradientDrawable.OVAL);
        circleBg.setColor(p.accentSoftStrong);
        waveCircle.setBackground(circleBg);
        waveView = new VoiceWaveView(ctx);
        waveView.setColor(p.accent);
        FrameLayout.LayoutParams wlp = new FrameLayout.LayoutParams(dp(24), dp(22), Gravity.CENTER);
        waveCircle.addView(waveView, wlp);
        LinearLayout.LayoutParams wcLp = new LinearLayout.LayoutParams(dp(32), dp(32));
        wcLp.rightMargin = dp(9);
        topRow.addView(waveCircle, wcLp);

        statusTitle = makeText("语音速记", 13f, p.text, true);
        statusTitle.setMaxLines(1);
        statusTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        topRow.addView(statusTitle, new LinearLayout.LayoutParams(0, -2, 1f));

        finishBtn = makeSmallPill("完成", true);
        finishBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { finishRecording(false); }
        });
        LinearLayout.LayoutParams fLp = new LinearLayout.LayoutParams(dp(58), dp(30));
        fLp.leftMargin = dp(6);
        topRow.addView(finishBtn, fLp);

        cancelBtn = makeSoftPill("取消");
        cancelBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) { cancelCurrentSession(); }
        });
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(dp(54), dp(30));
        cLp.leftMargin = dp(6);
        topRow.addView(cancelBtn, cLp);

        closeBtn = makeSmallPill("收起", false);
        closeBtn.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                hideAutoTasks();
                voiceCard.setVisibility(View.GONE);
            }
        });
        LinearLayout.LayoutParams clLp = new LinearLayout.LayoutParams(dp(54), dp(30));
        clLp.leftMargin = dp(6);
        topRow.addView(closeBtn, clLp);

        transcriptTv = makeText("", 11.5f, p.sub, false);
        transcriptTv.setMaxLines(2);
        transcriptTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(-1, -2);
        tLp.topMargin = dp(6);
        cardInner.addView(transcriptTv, tLp);

        resultTv = makeText("", 12f, p.sub, false);
        resultTv.setMaxLines(5);
        resultTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(-1, -2);
        rLp.topMargin = dp(4);
        cardInner.addView(resultTv, rLp);

        altScroll = new HorizontalScrollView(ctx);
        altScroll.setHorizontalScrollBarEnabled(false);
        altRow = new LinearLayout(ctx);
        altRow.setOrientation(LinearLayout.HORIZONTAL);
        altRow.setGravity(Gravity.CENTER_VERTICAL);
        altScroll.addView(altRow, new HorizontalScrollView.LayoutParams(-2, -2));
        LinearLayout.LayoutParams aLp = new LinearLayout.LayoutParams(-1, -2);
        aLp.topMargin = dp(7);
        cardInner.addView(altScroll, aLp);

        TextView historyLink = makeText("语音识别记录 ›", 11.5f, p.accent, false);
        historyLink.setGravity(Gravity.END);
        historyLink.setPadding(0, dp(8), dp(2), 0);
        Motion.pressFeedback(historyLink, 0.96f);
        historyLink.setOnClickListener(new View.OnClickListener() {
            public void onClick(View v) {
                try {
                    activity.startActivity(new android.content.Intent(activity, VoiceHistoryActivity.class));
                } catch (Exception e) {
                    toast("暂时无法打开识别记录");
                }
            }
        });
        historyLink.setContentDescription("查看语音识别历史记录");
        cardInner.addView(historyLink, new LinearLayout.LayoutParams(-1, -2));

        voiceCard = outer;
        voiceCard.setContentDescription("语音录入状态卡");
        int index = anchorAfter != null ? (entryCard.indexOfChild(anchorAfter) + 1) : 1;
        if (index < 0 || index > entryCard.getChildCount()) index = 1;
        entryCard.addView(outer, index, outer.getLayoutParams());
    }

    private TextView makeText(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(panel.getContext());
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        return t;
    }

    private TextView makeSmallPill(String s, boolean primary) {
        TextView t = makeText(s, 12f, primary ? Color.WHITE : p.sub, primary);
        t.setGravity(Gravity.CENTER);
        t.setMaxLines(1);
        t.setPadding(dp(4), 0, dp(4), 0);
        t.setBackground(solidRound(primary ? p.accent : p.field, dp(15)));
        Motion.pressFeedback(t, 0.93f);
        return t;
    }

    private TextView makeSoftPill(String s) {
        TextView t = makeText(s, 12f, p.accent, true);
        t.setGravity(Gravity.CENTER);
        t.setMaxLines(1);
        t.setPadding(dp(4), 0, dp(4), 0);
        t.setBackground(solidRound(p.accentSoftStrong, dp(15)));
        Motion.pressFeedback(t, 0.93f);
        return t;
    }

    private GradientDrawable solidRound(int color, float radiusPx) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(radiusPx);
        g.setColor(color);
        return g;
    }

    private int dp(float v) {
        return Motion.dp(panel.getContext(), v);
    }

    private void toast(String s) {
        Toast.makeText(panel.getContext(), s, Toast.LENGTH_SHORT).show();
    }

    private static String formatElapsed(long ms) {
        return String.format(Locale.US, "%.1fs", Math.max(0L, ms) / 1000f);
    }

    // ===================== 测试辅助（仅同包测试调用） =====================

    /** 测试用：直接注入一段听写文本走「本地或 AI 纠错 → 投递结果 → 填表/口令」完整管道。 */
    void injectTranscriptForTest(String transcript, boolean useAi) {
        cancelActiveResourcesOnly();
        generation++;
        panel.prepareForVoiceInput();
        showVoiceCard();
        processTranscript(transcript, generation, useAi);
    }

    String statusTitleForTest() { return statusTitle.getText().toString(); }
    TextView finishButtonForTest() { return finishBtn; }
    TextView cancelButtonForTest() { return cancelBtn; }
    LinearLayout altRowForTest() { return altRow; }
}
