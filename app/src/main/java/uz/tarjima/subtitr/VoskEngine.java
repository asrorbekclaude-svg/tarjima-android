package uz.tarjima.subtitr;

import org.json.JSONObject;
import org.vosk.LibVosk;
import org.vosk.LogLevel;
import org.vosk.Model;
import org.vosk.Recognizer;

import java.io.File;

/** Oflayn Vosk dvigateli. Uzun gaplarni majburan bo'laklarga ajratadi. */
public class VoskEngine implements SpeechEngine {
    private static final int MAX_WORDS = 12;
    private static final long MAX_SEGMENT_MS = 6000;

    private final File modelDir;
    private final Callback cb;
    private Model model;
    private Recognizer rec;
    private String lastPartial = "";
    private long segStart = 0;

    public VoskEngine(File modelDir, Callback cb) {
        this.modelDir = modelDir;
        this.cb = cb;
    }

    @Override
    public void start(int sampleRate) throws Exception {
        LibVosk.setLogLevel(LogLevel.WARNINGS);
        model = new Model(modelDir.getAbsolutePath());
        rec = new Recognizer(model, (float) sampleRate);
    }

    @Override
    public void feed(short[] data, int len) {
        try {
            if (rec.acceptWaveForm(data, len)) {
                String text = new JSONObject(rec.getResult()).optString("text", "").trim();
                lastPartial = "";
                segStart = 0;
                if (!text.isEmpty()) cb.onFinal(text);
                return;
            }
            String partial = new JSONObject(rec.getPartialResult()).optString("partial", "").trim();
            if (partial.isEmpty() || partial.equals(lastPartial)) return;
            long now = System.currentTimeMillis();
            if (segStart == 0) segStart = now;
            lastPartial = partial;
            int words = partial.split("\\s+").length;
            if (words >= MAX_WORDS || (now - segStart > MAX_SEGMENT_MS && words >= 4)) {
                // Videoda pauza kam bo'ladi: gapni o'zimiz yakunlaymiz
                String fin = new JSONObject(rec.getFinalResult()).optString("text", "").trim();
                rec.reset();
                lastPartial = "";
                segStart = 0;
                cb.onFinal(fin.isEmpty() ? partial : fin);
            } else {
                cb.onPartial(partial);
            }
        } catch (Exception ignored) {
        }
    }

    @Override
    public void stop() {
        if (rec != null) rec.close();
        if (model != null) model.close();
        rec = null;
        model = null;
    }
}
