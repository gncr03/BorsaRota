# BIST Analiz

Borsa İstanbul (BIST) hisse senetleri için canlı piyasa verileriyle teknik analiz, alım bölgesi, satım hedefleri, zarar kes (stop-loss), para girişi/çıkışı ve en çok işlem yapılan hisseleri takip eden Android uygulaması.

## Özellikler

- **Tarayıcı & Alım-Satım Planı:** RSI (14), MACD, EMA 20/50/200, Bollinger Bantları, ATR (14) ve destek/direnç seviyeleriyle her hisse için alım bölgesi, 1. ve 2. satım hedefleri ile zarar kes seviyesi.
- **Para Akışı & En Çok İşlem:** BIST hisselerinde günlük net para girişi, net para çıkışı, 5 günlük akış, MFI (14) ve en yüksek TL işlem hacmine göre sıralama.
- **Etkileşimli Grafik & Pozisyon Hesaplayıcı:** Mum/çizgi grafik, EMA katmanları, TL yatırım tutarına göre tahmini lot ve hedef kâr/risk hesabı.
- **Takip Listesi & Risk Profilleri:** Muhafazakar, Dengeli ve Agresif risk profilleriyle dinamik seviye hesaplaması.

## GitHub Actions ile Otomatik APK Derleme

Bu repo `.github/workflows/android-apk.yml` dosyasını içerir. Projeyi GitHub reponuza aktardığınızda **Actions → Build Android APK** sekmesinden otomatik derlenen `BIST-Analiz-APK` dosyasını indirebilirsiniz.

## Yerel Derleme (Android Studio / Gradle)

```bash
gradle :app:assembleDebug
```

Üretilen APK dosyası `app/build/outputs/apk/debug/` klasöründe oluşturulur.

> **Yasal Bilgilendirme:** Bu uygulama yalnızca bilgilendirme amaçlı otomatik teknik analiz hesaplamaları sunar ve yatırım danışmanlığı kapsamında değildir.
