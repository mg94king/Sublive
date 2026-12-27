# SubLive — زیرنویس زنده فارسی

SubLive یک اپ اندرویدی است که صدای ویدیوی در حال پخش روی گوشی را می‌گیرد،
آن را آفلاین با [Vosk](https://alphacephei.com/vosk/) به متن تبدیل می‌کند،
با [ML Kit Translate](https://developers.google.com/ml-kit/language/translation)
به فارسی ترجمه می‌کند و ترجمه را به‌صورت زیرنویس شناور روی صفحه نشان می‌دهد.

SubLive is an Android app that captures the audio of a video playing on the
phone, transcribes it offline with Vosk, translates it to Persian with
ML Kit, and shows the translation as a floating subtitle overlay.

## نحوه کار / How it works

1. زبان(های) ویدیو را در اپ انتخاب کنید. مدل هر زبان یک بار دانلود می‌شود
   (حدود ۴۰ تا ۵۰ مگابایت) و بعد از آن تشخیص گفتار آفلاین کار می‌کند.
2. اجازه «نمایش روی برنامه‌ها» و ضبط صدا را بدهید و ضبط صفحه را تأیید کنید.
3. ویدیو را پخش کنید؛ زیرنویس فارسی روی صفحه نمایش داده می‌شود.

زبان‌های پشتیبانی‌شده برای تشخیص: انگلیسی، اسپانیایی، فرانسوی، آلمانی، روسی،
ترکی، ایتالیایی، چینی، ژاپنی، کره‌ای و هندی. زبان مقصد ترجمه فارسی است.

## بیلد / Build

پیش‌نیاز: JDK 17 و Android SDK (API 34).

```bash
# اگر gradle-wrapper.jar در مخزن نیست، یک بار wrapper را تولید کنید:
gradle wrapper --gradle-version 8.7

./gradlew assembleDebug
# خروجی: app/build/outputs/apk/debug/app-debug.apk
```

یا در Android Studio پروژه را باز کنید و Run بزنید.

هر push روی شاخه `main` هم با GitHub Actions یک APK دیباگ می‌سازد و آن را
در بخش Releases با برچسب `sublive-debug` منتشر می‌کند.

## مشخصات فنی / Tech

- Kotlin، minSdk 29 (Android 10)، targetSdk 34
- ضبط صدای داخلی با MediaProjection + AudioPlaybackCapture
- تشخیص گفتار آفلاین: Vosk (`com.alphacephei:vosk-android`)
- ترجمه آفلاین به فارسی: ML Kit Translate
- نمایش زیرنویس با پنجره شناور (SYSTEM_ALERT_WINDOW) در یک Foreground Service

## مجوزها / Permissions

اینترنت (فقط برای دانلود اولیه مدل‌ها)، ضبط صدا، نمایش روی برنامه‌ها و
اعلان‌ها. صدای ضبط‌شده روی خود گوشی پردازش می‌شود و جایی ارسال نمی‌شود.

## آیکون برنامه / App icon

آیکون جدید (حباب گفتگوی انیمیشنی با هدفون و خطوط زیرنویس) در
`app/src/main/res/mipmap-*` قرار دارد و به‌صورت adaptive icon هم تنظیم شده است.
منبع ۵۱۲ پیکسلی آیکون به‌صورت base64 در `icon/ic_launcher_512.png.b64` نگه داشته
می‌شود؛ برای بازتولید PNGها: `python3 tools/generate_icons.py`

## نسخه ۱.۳

رفع خطای «Failed resolution of: Lcom/google/mlkit/nl/translate/R$xml;» در
بیلد دستی: منابع ML Kit Translate (`res/raw` و `res/xml`) در لینک aapt2
جا افتاده بودند و کلاس‌های `R$raw`/`R$xml` تولید نمی‌شدند. در بیلد دستی
باید منابع همه AARها کامپایل و لینک شوند.
