package uz.tarjima.subtitr;

import org.json.JSONArray;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.LinkedHashMap;
import java.util.Map;

/** Google Translate (bepul, kalitsiz) orqali tarjima. Internet kerak. */
public class Translator {
    private final String source;
    private final String target;
    private final Map<String, String> cache = new LinkedHashMap<String, String>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, String> eldest) {
            return size() > 200;
        }
    };

    public Translator(String source, String target) {
        this.source = source;
        this.target = target;
    }

    public synchronized String cached(String text) {
        return cache.get(text);
    }

    public String translate(String text) throws Exception {
        text = text.trim();
        if (text.isEmpty()) return "";
        if (source.equals(target)) return text; // tarjimasiz, faqat subtitr
        String hit = cached(text);
        if (hit != null) return hit;

        String url = "https://translate.googleapis.com/translate_a/single?client=gtx&dt=t"
                + "&sl=" + source + "&tl=" + target
                + "&q=" + URLEncoder.encode(text, "UTF-8");
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(5000);
        c.setReadTimeout(7000);
        c.setRequestProperty("User-Agent", "Mozilla/5.0");
        try {
            int code = c.getResponseCode();
            if (code != 200) throw new Exception("HTTP " + code);
            InputStream in = c.getInputStream();
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            in.close();
            JSONArray root = new JSONArray(bos.toString("UTF-8"));
            JSONArray parts = root.getJSONArray(0);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < parts.length(); i++) {
                JSONArray p = parts.optJSONArray(i);
                if (p != null && !p.isNull(0)) sb.append(p.getString(0));
            }
            String out = sb.toString().trim();
            synchronized (this) {
                cache.put(text, out);
            }
            return out;
        } finally {
            c.disconnect();
        }
    }
}
