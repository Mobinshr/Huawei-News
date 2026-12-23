# راه‌اندازی امضای ثابت برای به‌روزرسانی داخلی

به‌روزرسانی APK روی نسخهٔ نصب‌شده فقط زمانی موفق می‌شود که هر دو APK با همان گواهی امضا شده باشند. کلید امضا را هرگز داخل مخزن عمومی Commit نکنید.

## ۱. ساخت keystore

با JDK، یک کلید شخصی بسازید و مقادیر رمز را در محل امن نگه دارید:
```bash
keytool -genkeypair -v -keystore huawei-news-release.jks -alias huawei-news -keyalg RSA -keysize 2048 -validity 10000
```

این فایل را در چند محل امن پشتیبان‌گیری کنید. اگر کلید را گم کنید، امکان به‌روزرسانی نصب‌های قبلی با امضای جدید وجود ندارد؛ کاربران باید برنامه را حذف و دوباره نصب کنند.

## ۲. GitHub Repository Secrets

در مخزن `Mobinshr/Huawei-News` به مسیر Settings → Secrets and variables → Actions بروید و این چهار Repository Secret را بسازید:

- `ANDROID_KEYSTORE_BASE64`: محتوای فایل keystore به شکل Base64
- `ANDROID_KEYSTORE_PASSWORD`: رمز keystore
- `ANDROID_KEY_ALIAS`: مقدار alias (در نمونه بالا `huawei-news`)
- `ANDROID_KEY_PASSWORD`: رمز کلید

Linux:
```bash
base64 -w 0 huawei-news-release.jks
```

macOS:
```bash
base64 huawei-news-release.jks | tr -d '\\n'
```

مقدار خروجی را به‌عنوان `ANDROID_KEYSTORE_BASE64` قرار دهید. فایل اصلی را امن نگه دارید.

## ۳. اولین نصب

Artifactهای `debug` برای آزمایش هستند و با کلید Debug امضا می‌شوند. نسخهٔ Release با کلید ثابت بالا امضا می‌شود. برای شروع زنجیرهٔ به‌روزرسانی داخلی، اولین Release را نصب کنید؛ بعد از آن نسخه‌های منتشرشده با همان کلید از داخل برنامه قابل نصب خواهند بود.

## امنیت نصب

برنامه APK را دریافت و نام بسته و شماره نسخه را بررسی می‌کند، سپس نصب‌کنندهٔ اندروید را باز می‌کند. نصب بی‌صدا نیست: کاربر باید اجازهٔ نصب از این برنامه را فعال کند و نصب را تأیید کند.
