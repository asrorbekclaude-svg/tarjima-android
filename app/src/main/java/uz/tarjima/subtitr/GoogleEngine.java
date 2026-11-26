package uz.tarjima.subtitr;

import android.annotation.TargetApi;
import android.content.Context;
import android.content.Intent;
import android.media.AudioFormat;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.util.Log;

import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;

/**
 * Telefondagi Google nutq tanish xizmati (Android 13+). Ushlangan video ovozi
 * unga quvur (pipe) orqali uzatiladi. Ishlamasa, onEngineFailed chaqiriladi.
 */
@TargetApi(33)
public class GoogleEngine implements SpeechEngine {
    private static final String TAG = "TarjimaSubtitr";

    private final Context ctx;
    private final String langTag;
    private final Callback cb;
    private final Handler main = new Handler(Looper.getMainLooper());

    private SpeechRecognizer sr;
    private volatile OutputStream pipeOut;
    private ParcelFileDescriptor pipeIn;
    private int rate;
    private volatile boolean stopped;
    private boolean onDevice;
    private boolean gotResult;
    private int failures;
    private final java.util.concurrent.LinkedBlockingQueue<byte[]> queue =
            new java.util.concurrent.LinkedBlockingQueue<byte[]>(60);
    private Thread writer;

    public GoogleEngine(Context ctx, String lang, Callback cb) {
        this.ctx = ctx.getApplicationContext();
        this.langTag = "en".equals(lang) ? "en-US" : "ru-RU";
        this.cb = cb;
    }

    @Override
    public void start(int sampleRate) {
        rate = sampleRate;
        writer = new Thread(new Runnable() {
            public void run() {
                while (!stopped) {
                    byte[] b;
                    try {
                        b = queue.take();
                    } catch (InterruptedException e) {
                        return;
                    }
                    OutputStream o = pipeOut;
                    if (o == null) continue;
                    try {
                        o.write(b);
                    } catch (IOException ignored) {
                        // sessiya yopilgan: yangisi ochilguncha ovoz tashlanadi
                    }
                }
            }
        }, "pipe-writer");
        writer.start();
        onDevice = SpeechRecognizer.isOnDeviceRecognitionAvailable(ctx);
        if (!onDevice && !SpeechRecognizer.isRecognitionAvailable(ctx)) {
            cb.onEngineFailed("Telefonda Google nutq tanish xizmati yo'q");
            return;
        }
        main.post(new Runnable() {
            public void run() {
                startSession();
            }
        });
    }

    private void startSession() {
        if (stopped) return;
        closeSession();
        try {
            ParcelFileDescriptor[] p = ParcelFileDescriptor.createPipe();
            pipeIn = p[0];
            pipeOut = new ParcelFileDescriptor.AutoCloseOutputStream(p[1]);
        } catch (IOException e) {
            cb.onEngineFailed("pipe: " + e.getMessage());
            return;
        }
        sr = onDevice ? SpeechRecognizer.createOnDeviceSpeechRecognizer(ctx)
                : SpeechRecognizer.createSpeechRecognizer(ctx);
        sr.setRecognitionListener(listener);

        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, langTag);
        i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        i.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, pipeIn);
        i.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1);
        i.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT);
        i.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, rate);
        i.putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_AUDIO_SOURCE);
        sr.startListening(i);
    }

    private void closeSession() {
        OutputStream o = pipeOut;
        pipeOut = null;
        if (o != null) try {
            o.close();
        } catch (IOException ignored) {
        }
        if (pipeIn != null) try {
            pipeIn.close();
        } catch (IOException ignored) {
        }
        pipeIn = null;
        if (sr != null) {
            try {
                sr.destroy();
            } catch (Exception ignored) {
            }
            sr = null;
        }
    }

    private static String first(Bundle b) {
        if (b == null) return "";
        ArrayList<String> r = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        return r == null || r.isEmpty() || r.get(0) == null ? "" : r.get(0).trim();
    }

    private void restartLater() {
        if (stopped) return;
        main.postDelayed(new Runnable() {
            public void run() {
                startSession();
            }
        }, 300);
    }

    private final RecognitionListener listener = new RecognitionListener() {
        public void onReadyForSpeech(Bundle params) {
        }

        public void onBeginningOfSpeech() {
        }

        public void onRmsChanged(float rmsdB) {
        }

        public void onBufferReceived(byte[] buffer) {
        }

        public void onEndOfSpeech() {
        }

        public void onError(int error) {
            Log.w(TAG, "SpeechRecognizer error " + error + " onDevice=" + onDevice);
            if (stopped) return;
            if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                restartLater();
                return;
            }
            if (!gotResult) {
                failures++;
                if (onDevice && failures >= 2) {
                    onDevice = false; // oflayn ishlamadi, onlayn Google bilan urinamiz
                    failures = 0;
                } else if (!onDevice && failures >= 2) {
                    closeSession();
                    cb.onEngineFailed("Google xatosi " + error);
                    return;
                }
            }
            restartLater();
        }

        public void onResults(Bundle results) {
            String t = first(results);
            if (!t.isEmpty()) {
                gotResult = true;
                cb.onFinal(t);
            }
            restartLater();
        }

        public void onPartialResults(Bundle partialResults) {
            String t = first(partialResults);
            if (!t.isEmpty()) {
                gotResult = true;
                cb.onPartial(t);
            }
        }

        public void onSegmentResults(Bundle segmentResults) {
            String t = first(segmentResults);
            if (!t.isEmpty()) {
                gotResult = true;
                cb.onFinal(t);
            }
        }

        public void onEndOfSegmentedSession() {
            restartLater();
        }

        public void onEvent(int eventType, Bundle params) {
        }
    };

    @Override
    public void feed(short[] data, int len) {
        if (pipeOut == null) return;
        byte[] b = new byte[len * 2];
        for (int k = 0; k < len; k++) {
            b[2 * k] = (byte) data[k];
            b[2 * k + 1] = (byte) (data[k] >> 8);
        }
        if (!queue.offer(b)) {
            queue.poll(); // navbat to'lsa, eng eskisini tashlaymiz
            queue.offer(b);
        }
    }

    @Override
    public void stop() {
        stopped = true;
        if (writer != null) writer.interrupt();
        main.post(new Runnable() {
            public void run() {
                closeSession();
            }
        });
    }
}
