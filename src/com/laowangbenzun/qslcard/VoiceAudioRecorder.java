package com.laowangbenzun.qslcard;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.io.ByteArrayOutputStream;

/**
 * 基于原生 AudioRecord 的 16kHz 单声道 16-bit PCM 录音器（零第三方库）：
 * - 停止时拼装 44 字节标准 RIFF/WAVE 头输出 DeepSeek ASR 兼容的 WAV 字节流；
 * - 实时 RMS 音量回调驱动声波动画；
 * - 智能判停：必须「先检测到明显人声，随后持续安静约 1.1 秒」才触发自动结束，防止刚按下还没开口被截停；
 * - 单段最长 15 秒安全上限，到点自动收尾上传；最短有效录音约 350ms 防误触；
 * - 原始录音仅在内存字节数组中短暂流转，不落盘、不写外部存储。
 */
public final class VoiceAudioRecorder {

    public static final int SAMPLE_RATE = 16000;
    public static final long MAX_DURATION_MS = 15000L;
    public static final long PTT_MAX_DURATION_MS = 60000L;
    public static final long MIN_VALID_MS = 350L;

    public interface Listener {
        /** 主线程回调：当前音量 0~1 与已录毫秒数。 */
        void onProgress(float level01, long elapsedMs);
        /** 主线程回调：触发静音自动停止或达到最长时限（由控制器执行收尾）。 */
        void onAutoStop(boolean reachedMax);
        /** 主线程回调：录音初始化或运行失败。 */
        void onError(String message);
    }

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Object lock = new Object();
    private ByteArrayOutputStream pcmOut = new ByteArrayOutputStream();
    private AudioRecord record;
    private Thread worker;
    private volatile boolean recording;
    private long startMs;
    private final boolean autoStopSilence;
    private final long maxDurationMs;

    public VoiceAudioRecorder(boolean autoStopSilence) {
        this(autoStopSilence, MAX_DURATION_MS);
    }

    public VoiceAudioRecorder(boolean autoStopSilence, long maxDurationMs) {
        this.autoStopSilence = autoStopSilence;
        this.maxDurationMs = maxDurationMs > 0 ? maxDurationMs : MAX_DURATION_MS;
    }

    public static boolean hasRecordPermission(Context c) {
        if (c == null) return false;
        if (Build.VERSION.SDK_INT < 23) return true;
        return c.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    public boolean isRecording() {
        return recording;
    }

    /** 生成标准 44 字节 WAV 头（PCM 16-bit）。 */
    public static byte[] buildWavHeader(int pcmByteCount, int sampleRate, int channels) {
        byte[] h = new byte[44];
        int byteRate = sampleRate * channels * 2;
        int blockAlign = channels * 2;
        // RIFF
        h[0] = 'R'; h[1] = 'I'; h[2] = 'F'; h[3] = 'F';
        writeIntLE(h, 4, 36 + pcmByteCount);
        // WAVE
        h[8] = 'W'; h[9] = 'A'; h[10] = 'V'; h[11] = 'E';
        // fmt
        h[12] = 'f'; h[13] = 'm'; h[14] = 't'; h[15] = ' ';
        writeIntLE(h, 16, 16); // Subchunk1Size
        writeShortLE(h, 20, (short) 1); // AudioFormat PCM = 1
        writeShortLE(h, 22, (short) channels);
        writeIntLE(h, 24, sampleRate);
        writeIntLE(h, 28, byteRate);
        writeShortLE(h, 32, (short) blockAlign);
        writeShortLE(h, 34, (short) 16); // BitsPerSample
        // data
        h[36] = 'd'; h[37] = 'a'; h[38] = 't'; h[39] = 'a';
        writeIntLE(h, 40, pcmByteCount);
        return h;
    }

    public static byte[] wrapWav(byte[] pcm) {
        byte[] data = pcm != null ? pcm : new byte[0];
        byte[] header = buildWavHeader(data.length, SAMPLE_RATE, 1);
        byte[] out = new byte[header.length + data.length];
        System.arraycopy(header, 0, out, 0, header.length);
        System.arraycopy(data, 0, out, header.length, data.length);
        return out;
    }

    private static void writeShortLE(byte[] arr, int off, short v) {
        arr[off] = (byte) (v & 0xFF);
        arr[off + 1] = (byte) ((v >> 8) & 0xFF);
    }

    private static void writeIntLE(byte[] arr, int off, int v) {
        arr[off] = (byte) (v & 0xFF);
        arr[off + 1] = (byte) ((v >> 8) & 0xFF);
        arr[off + 2] = (byte) ((v >> 16) & 0xFF);
        arr[off + 3] = (byte) ((v >> 24) & 0xFF);
    }

    public boolean start(Context context, final Listener listener) {
        if (recording) return true;
        Context ctx = context != null ? context.getApplicationContext() : null;
        if (!hasRecordPermission(ctx)) {
            // 权限由外层启动前检查保证；此处兜底报错
            mainHandler.post(new Runnable() {
                public void run() { listener.onError("未获得麦克风权限"); }
            });
            return false;
        }
        int minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT);
        if (minBuf <= 0) minBuf = 4096;
        final int bufSize = Math.max(minBuf, 4096);
        final AudioRecord ar;
        try {
            ar = new AudioRecord(MediaRecorder.AudioSource.MIC, SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, bufSize);
            if (ar.getState() != AudioRecord.STATE_INITIALIZED) {
                ar.release();
                mainHandler.post(new Runnable() {
                    public void run() { listener.onError("麦克风初始化失败，请检查系统权限或是否被占用"); }
                });
                return false;
            }
            ar.startRecording();
        } catch (Exception e) {
            mainHandler.post(new Runnable() {
                public void run() { listener.onError("无法启动麦克风，可能正被其他应用占用"); }
            });
            return false;
        }

        synchronized (lock) {
            pcmOut = new ByteArrayOutputStream();
        }
        record = ar;
        startMs = SystemClock.elapsedRealtime();
        recording = true;
        worker = new Thread(new Runnable() {
            @Override
            public void run() {
                byte[] buf = new byte[2048];
                long lastNotify = 0;
                long lastLoudMs = SystemClock.elapsedRealtime();
                boolean heardVoice = false;
                boolean autoStopSent = false;
                String runtimeErr = null;
                try {
                    while (recording) {
                        int n = ar.read(buf, 0, buf.length);
                        if (n < 0) {
                            runtimeErr = "麦克风读取异常（code " + n + "）";
                            break;
                        }
                        if (n == 0) continue;
                        synchronized (lock) {
                            pcmOut.write(buf, 0, n);
                        }
                        long now = SystemClock.elapsedRealtime();
                        long elapsed = now - startMs;

                        // RMS 音量与峰值检测
                        double sumSq = 0;
                        int samples = n / 2;
                        int peak = 0;
                        for (int i = 0; i + 1 < n; i += 2) {
                            int v = (buf[i] & 0xFF) | (buf[i + 1] << 8);
                            short s = (short) v;
                            sumSq += (double) s * (double) s;
                            int a = Math.abs(s);
                            if (a > peak) peak = a;
                        }
                        double rms = samples > 0 ? Math.sqrt(sumSq / samples) : 0;
                        if (rms > 900 || peak > 4500) {
                            heardVoice = true;
                        }
                        if (rms > 520) {
                            lastLoudMs = now;
                        }

                        if (now - lastNotify >= 75) {
                            lastNotify = now;
                            final float level = (float) Math.min(1.0, Math.max(0.03, rms / 2800.0));
                            final long el = elapsed;
                            mainHandler.post(new Runnable() {
                                public void run() {
                                    if (recording && listener != null) listener.onProgress(level, el);
                                }
                            });
                        }

                        if (!autoStopSent && listener != null) {
                            if (elapsed >= maxDurationMs) {
                                autoStopSent = true;
                                mainHandler.post(new Runnable() {
                                    public void run() { listener.onAutoStop(true); }
                                });
                            } else if (autoStopSilence && heardVoice && elapsed >= 1600
                                    && now - lastLoudMs >= 1100) {
                                autoStopSent = true;
                                mainHandler.post(new Runnable() {
                                    public void run() { listener.onAutoStop(false); }
                                });
                            }
                        }
                    }
                } catch (Throwable t) {
                    runtimeErr = "录音中断：" + (t.getMessage() != null ? t.getMessage() : "系统异常");
                } finally {
                    try { ar.stop(); } catch (Throwable ignored) { }
                    try { ar.release(); } catch (Throwable ignored) { }
                    synchronized (VoiceAudioRecorder.this.lock) {
                        if (record == ar) record = null;
                    }
                    final String errMsg = runtimeErr;
                    if (errMsg != null && recording) {
                        recording = false;
                        mainHandler.post(new Runnable() {
                            public void run() { listener.onError(errMsg); }
                        });
                    }
                }
            }
        }, "QslVoiceRecordThread");
        worker.start();
        return true;
    }

    /** 停止录音并返回封装好的 WAV 字节（若异常或已取消返回 null）。 */
    public byte[] stopAndGetWav() {
        AudioRecord ar = record;
        recording = false;
        if (ar != null) {
            try { ar.stop(); } catch (Throwable ignored) { }
        }
        Thread t = worker;
        if (t != null) {
            try { t.join(1500); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }
        worker = null;
        byte[] pcm;
        synchronized (lock) {
            pcm = pcmOut.size() > 0 ? pcmOut.toByteArray() : new byte[0];
            pcmOut.reset();
        }
        record = null;
        if (pcm.length < SAMPLE_RATE) return new byte[0]; // 少于约 31ms 有效数据视为空
        return wrapWav(pcm);
    }

    /** 取消录音并丢弃数据。 */
    public void cancel() {
        recording = false;
        AudioRecord ar = record;
        if (ar != null) {
            try { ar.stop(); } catch (Throwable ignored) { }
        }
        Thread t = worker;
        if (t != null) {
            try { t.join(1000); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }
        worker = null;
        synchronized (lock) { pcmOut.reset(); }
        record = null;
    }
}
