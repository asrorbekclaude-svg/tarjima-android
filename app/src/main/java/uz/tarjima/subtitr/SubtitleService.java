package uz.tarjima.subtitr;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioFormat;
import android.media.AudioPlaybackCaptureConfiguration;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;

import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Fon xizmati: telefon ovozini (yoki mikrofonni) eshitadi, Vosk bilan matnga
 * aylantiradi, o'zbekchaga tarjima qiladi va ekranda subtitr ko'rsatadi.
 */
public class SubtitleService extends Service {
    private static final String TAG = "TarjimaSubtitr";
    public static final String ACTION_START = "uz.tarjima.subtitr.START";
    public static final String ACTION_STOP = "uz.tarjima.subtitr.STOP";
    public static final String EXTRA_RESULT_CODE = "resultCode";
    public static final String EXTRA_DATA = "data";
    public static final String EXTRA_LANG = "lang";
    public static final String EXTRA_TARGET = "target";
    public static final String EXTRA_USE_MIC = "useMic";
    public static final String EXTRA_TEXT_SIZE = "textSize";
    public static final String EXTRA_SHOW_ORIGINAL = "showOriginal";
    public static final String EXTRA_ENGINE = "engine";

    private static final String CHANNEL = "subtitr";
    private static final int NOTIF_ID = 7;
    private static final long PARTIAL_INTERVAL_MS = 1000;
    private static final long CLEAR_AFTER_MS = 8000;

    public static volatile boolean running = false;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService translatePool = Executors.newSingleThreadExecutor();
    private final AtomicBoolean partialBusy = new AtomicBoolean(false);

    private SubtitleOverlay overlay;
    private MediaProjection projection;
    private Thread worker;
    private volatile boolean stop;
    private Translator translator;
    private volatile long finalSeq = 0;
    private volatile long lastPartialAt = 0;
    private volatile SpeechEngine engine;
    private String lang;
    private int rate;

    // Ekrandagi holat (faqat asosiy oqimda o'zgaradi)
    private String lastFinalTr = "", prevTr = "", curTr = "", curSrc = "";
    private final Runnable clearRunnable = new Runnable() {
        public void run() {
            prevTr = curTr = curSrc = lastFinalTr = "";
            if (overlay != null) overlay.setLines("", "", "");
        }
    };

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null || ACTION_STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (running) return START_NOT_STICKY;

        final boolean useMic = intent.getBooleanExtra(EXTRA_USE_MIC, false);
        lang = intent.getStringExtra(EXTRA_LANG) == null ? "ru" : intent.getStringExtra(EXTRA_LANG);
        final boolean useGoogle = "google".equals(intent.getStringExtra(EXTRA_ENGINE)) && Build.VERSION.SDK_INT >= 33;
        float textSize = intent.getFloatExtra(EXTRA_TEXT_SIZE, 20f);
        boolean showOriginal = intent.getBooleanExtra(EXTRA_SHOW_ORIGINAL, true);

        startInForeground(useMic);
        running = true;

        if (!useMic) {
            int code = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED);
            Intent data = intent.getParcelableExtra(EXTRA_DATA);
            MediaProjectionManager mpm = (MediaProjectionManager) getSystemService(Context.MEDIA_PROJECTION_SERVICE);
            try {
                projection = mpm.getMediaProjection(code, data);
            } catch (Exception e) {
                Log.e(TAG, "projection", e);
            }
            if (projection == null) {
                stopSelf();
                return START_NOT_STICKY;
            }
            projection.registerCallback(new MediaProjection.Callback() {
                @Override
                public void onStop() {
                    stopSelf();
                }
            }, main);
        }

        String target = intent.getStringExtra(EXTRA_TARGET) == null ? "uz" : intent.getStringExtra(EXTRA_TARGET);
        translator = new Translator(lang, target);
        try {
            overlay = new SubtitleOverlay(this, textSize, showOriginal);
            overlay.show();
            overlay.setStatus(useGoogle ? "Ishga tushmoqda…" : "Model yuklanmoqda…");
        } catch (Exception e) {
            Log.e(TAG, "overlay", e);
            overlay = null;
        }

        stop = false;
        worker = new Thread(new Runnable() {
            @Override
            public void run() {
                listenLoop(useMic, useGoogle);
            }
        }, "listen");
        worker.start();
        return START_NOT_STICKY;
    }

    private void startInForeground(boolean useMic) {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Subtitr", NotificationManager.IMPORTANCE_LOW));
        }
        PendingIntent stopPi = PendingIntent.getService(this, 1,
                new Intent(this, SubtitleService.class).setAction(ACTION_STOP),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent openPi = PendingIntent.getActivity(this, 2,
                new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
        Notification n = b.setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentTitle("Tarjima Subtitr ishlayapti")
                .setContentText(useMic ? "Mikrofon tinglanmoqda" : "Telefon ovozi tinglanmoqda")
                .setContentIntent(openPi)
                .addAction(new Notification.Action.Builder(null, "To'xtatish", stopPi).build())
                .setOngoing(true)
                .build();
        if (Build.VERSION.SDK_INT >= 29) {
            int type = useMic ? ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                    : ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION;
            startForeground(NOTIF_ID, n, type);
        } else {
            startForeground(NOTIF_ID, n);
        }
    }

    @SuppressLint("MissingPermission")
    private AudioRecord createRecord(boolean useMic, int rate) {
        int min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        if (min <= 0) return null;
        int size = Math.max(min * 4, rate); // ~0.5 s
        AudioFormat fmt = new AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(rate)
                .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                .build();
        AudioRecord rec;
        try {
            if (useMic || Build.VERSION.SDK_INT < 29) {
                rec = new AudioRecord.Builder()
                        .setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)
                        .setAudioFormat(fmt)
                        .setBufferSizeInBytes(size)
                        .build();
            } else {
                AudioPlaybackCaptureConfiguration cfg = new AudioPlaybackCaptureConfiguration.Builder(projection)
                        .addMatchingUsage(android.media.AudioAttributes.USAGE_MEDIA)
                        .addMatchingUsage(android.media.AudioAttributes.USAGE_GAME)
                        .addMatchingUsage(android.media.AudioAttributes.USAGE_UNKNOWN)
                        .build();
                rec = new AudioRecord.Builder()
                        .setAudioFormat(fmt)
                        .setBufferSizeInBytes(size)
                        .setAudioPlaybackCaptureConfig(cfg)
                        .build();
            }
        } catch (Exception e) {
            Log.w(TAG, "AudioRecord " + rate, e);
            return null;
        }
        if (rec.getState() != AudioRecord.STATE_INITIALIZED) {
            rec.release();
            return null;
        }
        return rec;
    }

    private final SpeechEngine.Callback engineCb = new SpeechEngine.Callback() {
        public void onPartial(String text) {
            submitPartial(text);
        }

        public void onFinal(String text) {
            submitFinal(text);
        }

        public void onEngineFailed(final String reason) {
            Log.w(TAG, "engine failed: " + reason);
            final SpeechEngine failed = engine;
            engine = null;
            if (failed != null) failed.stop();
            File dir = ModelManager.findModelDir(SubtitleService.this, lang);
            if (dir == null) {
                status("Google nutq tanish bu telefonda ishlamadi. Ilovada «Vosk» ni tanlab, modelni yuklab oling.");
                return;
            }
            status("Google ishlamadi, oflayn Vosk ga o'tilmoqda…");
            final File fdir = dir;
            new Thread(new Runnable() {
                public void run() {
                    try {
                        VoskEngine v = new VoskEngine(fdir, engineCb);
                        v.start(rate);
                        engine = v;
                        status("Tinglanmoqda (Vosk)…");
                    } catch (Exception e) {
                        status("Xato: " + e.getMessage());
                    }
                }
            }).start();
        }
    };

    private void listenLoop(boolean useMic, boolean useGoogle) {
        AudioRecord audio = null;
        try {
            for (int r : new int[]{16000, 48000, 44100}) {
                audio = createRecord(useMic, r);
                if (audio != null) {
                    rate = r;
                    break;
                }
            }
            if (audio == null) {
                status("Ovozni ushlab bo'lmadi. Mikrofon rejimini sinab ko'ring.");
                return;
            }

            SpeechEngine e;
            if (useGoogle) {
                e = new GoogleEngine(this, lang, engineCb);
            } else {
                File dir = ModelManager.findModelDir(this, lang);
                if (dir == null) {
                    status("Model topilmadi. Ilovani ochib modelni yuklab oling.");
                    return;
                }
                e = new VoskEngine(dir, engineCb);
            }
            engine = e;
            e.start(rate);
            audio.startRecording();
            status(useMic ? "Mikrofon tinglanmoqda…" : "Video ovozi tinglanmoqda…");

            short[] buf = new short[rate / 10];
            while (!stop) {
                int n = audio.read(buf, 0, buf.length);
                if (n <= 0) continue;
                SpeechEngine cur = engine;
                if (cur != null) cur.feed(buf, n);
            }
        } catch (Throwable t) {
            Log.e(TAG, "listen", t);
            status("Xato: " + t.getMessage());
        } finally {
            if (audio != null) {
                try {
                    audio.stop();
                } catch (Exception ignored) {
                }
                audio.release();
            }
            SpeechEngine e = engine;
            engine = null;
            if (e != null) e.stop();
        }
    }

    private static String lastWords(String s, int n) {
        String[] w = s.trim().split("\\s+");
        if (w.length <= n) return s.trim();
        StringBuilder sb = new StringBuilder();
        for (int i = w.length - n; i < w.length; i++) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(w[i]);
        }
        return sb.toString();
    }

    private void submitFinal(final String text) {
        if (text == null || text.trim().isEmpty()) return;
        finalSeq++;
        translatePool.execute(new Runnable() {
            @Override
            public void run() {
                String out;
                try {
                    out = translator.translate(text);
                } catch (Exception e) {
                    out = "[internet yo'q] " + text;
                }
                final String tr = out;
                main.post(new Runnable() {
                    public void run() {
                        prevTr = lastFinalTr;
                        lastFinalTr = tr;
                        curTr = tr;
                        curSrc = text;
                        render();
                    }
                });
            }
        });
    }

    private void submitPartial(final String text) {
        long now = System.currentTimeMillis();
        if (now - lastPartialAt < PARTIAL_INTERVAL_MS) return;
        if (!partialBusy.compareAndSet(false, true)) return; // oldingi so'rov hali tugamagan
        lastPartialAt = now;
        final long seqAtStart = finalSeq;
        final String piece = lastWords(text, 18);
        translatePool.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    final String out = translator.translate(piece);
                    main.post(new Runnable() {
                        public void run() {
                            // Shu orada gap yakunlangan bo'lsa, eski qisman natijani ko'rsatmaymiz
                            if (seqAtStart != finalSeq) return;
                            prevTr = lastFinalTr;
                            curTr = out;
                            curSrc = piece;
                            render();
                        }
                    });
                } catch (Exception ignored) {
                } finally {
                    partialBusy.set(false);
                }
            }
        });
    }

    private void render() {
        if (overlay != null) overlay.setLines(prevTr, curTr, curSrc);
        main.removeCallbacks(clearRunnable);
        main.postDelayed(clearRunnable, CLEAR_AFTER_MS);
    }

    private void status(final String s) {
        main.post(new Runnable() {
            @Override
            public void run() {
                if (overlay != null) overlay.setStatus(s);
            }
        });
    }

    @Override
    public void onDestroy() {
        running = false;
        stop = true;
        main.removeCallbacks(clearRunnable);
        if (worker != null) {
            try {
                worker.join(1500);
            } catch (InterruptedException ignored) {
            }
        }
        translatePool.shutdownNow();
        if (overlay != null) overlay.hide();
        if (projection != null) {
            try {
                projection.stop();
            } catch (Exception ignored) {
            }
        }
        super.onDestroy();
    }
}
