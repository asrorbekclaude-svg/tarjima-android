package uz.tarjima.subtitr;

/** Qo'llab-quvvatlanadigan tillar. */
public final class Langs {
    private Langs() {
    }

    /** Video (nutq) tillari. */
    public static final String[] SRC_CODES = {"ru", "en", "tr", "uz"};
    public static final String[] SRC_NAMES = {"Ruscha", "Inglizcha", "Turkcha", "O'zbekcha"};

    /** Subtitr (tarjima) tillari. */
    public static final String[] DST_CODES = {"uz", "ru", "en", "tr"};
    public static final String[] DST_NAMES = {"O'zbekcha", "Ruscha", "Inglizcha", "Turkcha"};

    public static String googleTag(String code) {
        if ("en".equals(code)) return "en-US";
        if ("tr".equals(code)) return "tr-TR";
        if ("uz".equals(code)) return "uz-UZ";
        return "ru-RU";
    }

    public static String voskUrl(String code) {
        String base = "https://alphacephei.com/vosk/models/";
        if ("en".equals(code)) return base + "vosk-model-en-us-0.22-lgraph.zip";
        if ("tr".equals(code)) return base + "vosk-model-small-tr-0.3.zip";
        if ("uz".equals(code)) return base + "vosk-model-small-uz-0.22.zip";
        return base + "vosk-model-small-ru-0.22.zip";
    }

    public static String voskSize(String code) {
        if ("en".equals(code)) return "~130 MB";
        if ("tr".equals(code)) return "~35 MB";
        if ("uz".equals(code)) return "~50 MB";
        return "~45 MB";
    }

    public static int indexOf(String[] arr, String v) {
        for (int i = 0; i < arr.length; i++) if (arr[i].equals(v)) return i;
        return 0;
    }
}
