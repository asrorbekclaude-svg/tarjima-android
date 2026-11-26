package uz.tarjima.subtitr;

import android.content.Context;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Vosk nutqni tanish modellarini (bir marta) yuklab oladi va saqlaydi. */
public class ModelManager {

    public interface Progress {
        void onProgress(int percent);
    }

    public static String modelUrl(String lang) {
        if ("en".equals(lang)) {
            return "https://alphacephei.com/vosk/models/vosk-model-en-us-0.22-lgraph.zip";
        }
        return "https://alphacephei.com/vosk/models/vosk-model-small-ru-0.22.zip";
    }

    public static String sizeLabel(String lang) {
        return "en".equals(lang) ? "~130 MB" : "~45 MB";
    }

    public static File modelRoot(Context ctx, String lang) {
        return new File(ctx.getFilesDir(), "en".equals(lang) ? "model-en-lg" : "model-" + lang);
    }

    /** Model papkasini qaytaradi (ichida "am" yoki "conf" bor), yo'q bo'lsa null. */
    public static File findModelDir(Context ctx, String lang) {
        File root = modelRoot(ctx, lang);
        if (!new File(root, ".ready").exists()) return null;
        return findDir(root, 0);
    }

    private static File findDir(File dir, int depth) {
        if (new File(dir, "am").isDirectory() || new File(dir, "conf").isDirectory()) return dir;
        if (depth > 2) return null;
        File[] kids = dir.listFiles();
        if (kids == null) return null;
        for (File k : kids) {
            if (k.isDirectory()) {
                File f = findDir(k, depth + 1);
                if (f != null) return f;
            }
        }
        return null;
    }

    public static boolean isReady(Context ctx, String lang) {
        return findModelDir(ctx, lang) != null;
    }

    public static void download(Context ctx, String lang, Progress progress) throws IOException {
        File root = modelRoot(ctx, lang);
        deleteRecursive(root);
        if (!root.mkdirs()) throw new IOException("Papka yaratib bo'lmadi");

        File zip = new File(ctx.getCacheDir(), "model-" + lang + ".zip");
        HttpURLConnection c = (HttpURLConnection) new URL(modelUrl(lang)).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setInstanceFollowRedirects(true);
        int code = c.getResponseCode();
        if (code != 200) throw new IOException("Yuklab bo'lmadi: HTTP " + code);
        long total = c.getContentLengthLong();
        InputStream in = new BufferedInputStream(c.getInputStream());
        FileOutputStream out = new FileOutputStream(zip);
        byte[] buf = new byte[65536];
        long done = 0;
        int n, last = -1;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
            done += n;
            if (total > 0) {
                int p = (int) (done * 90 / total);
                if (p != last) {
                    last = p;
                    progress.onProgress(p);
                }
            }
        }
        out.close();
        in.close();
        c.disconnect();

        ZipInputStream zin = new ZipInputStream(new BufferedInputStream(new java.io.FileInputStream(zip)));
        ZipEntry e;
        String rootPath = root.getCanonicalPath() + File.separator;
        while ((e = zin.getNextEntry()) != null) {
            File f = new File(root, e.getName());
            if (!f.getCanonicalPath().startsWith(rootPath)) continue; // zip-slip himoyasi
            if (e.isDirectory()) {
                f.mkdirs();
            } else {
                File parent = f.getParentFile();
                if (parent != null) parent.mkdirs();
                FileOutputStream fo = new FileOutputStream(f);
                while ((n = zin.read(buf)) > 0) fo.write(buf, 0, n);
                fo.close();
            }
        }
        zin.close();
        zip.delete();
        progress.onProgress(100);
        if (findDir(root, 0) == null) throw new IOException("Model fayli noto'g'ri");
        new File(root, ".ready").createNewFile();
    }

    private static void deleteRecursive(File f) {
        if (f.isDirectory()) {
            File[] kids = f.listFiles();
            if (kids != null) for (File k : kids) deleteRecursive(k);
        }
        f.delete();
    }
}
