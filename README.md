# Tarjima Subtitr (Android)

Telefonda video ko'rayotganingizda ruscha yoki inglizcha nutqni jonli eshitadi
va ekranning pastida o'zbekcha subtitr qilib ko'rsatadi.

## Qanday ishlaydi
- **Ovoz:** Android 10+ da telefonda o'ynayotgan video ovozini to'g'ridan-to'g'ri
  ushlaydi (MediaProjection). Mikrofon rejimi ham bor (televizor, kompyuter uchun).
- **Nutqni tanish:** Vosk, telefonning o'zida (offline). Model bir marta yuklanadi (~45 MB).
- **Tarjima:** Google Translate (internet kerak).
- **Subtitr:** boshqa ilovalar ustida suzib turadi, barmoq bilan surish mumkin.

## Cheklovlar
- Ba'zi ilovalar (Netflix, ayrim brauzerlar va DRM'li videolar) o'z ovozini
  ushlashga ruxsat bermaydi. Unda mikrofon rejimini ishlating.
- Kichik Vosk modellari ~1-2 soniya kechikadi va aniqligi o'rtacha.
- Android 8-9 da faqat mikrofon rejimi ishlaydi.

## APK yig'ish
GitHub'ga yuklang: `.github/workflows/build-apk.yml` APK ni avtomatik yig'adi va
"Releases" bo'limiga `TarjimaSubtitr.apk` qilib joylaydi.

Yoki Android Studio'da oching va `Build > Build APK`.
