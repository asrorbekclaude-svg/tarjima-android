package uz.tarjima.subtitr;

/** Nutqni matnga aylantiruvchi dvigatel (Vosk yoki Google). */
public interface SpeechEngine {
    interface Callback {
        void onPartial(String text);

        void onFinal(String text);

        /** Dvigatel umuman ishlamadi (masalan, telefon qo'llamaydi). */
        void onEngineFailed(String reason);
    }

    void start(int sampleRate) throws Exception;

    /** Ovoz bo'lagini beradi (capture oqimidan chaqiriladi). */
    void feed(short[] data, int len);

    void stop();
}
