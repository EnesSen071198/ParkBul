# Park Bul 🌳

Yakınındaki parkları **mesafeye göre sıralı liste** ve **harita** üzerinde gösteren Android uygulaması.

## Özellikler
- 📍 Konum izni ile anlık konum (FusedLocationProvider)
- 🌳 OpenStreetMap verisinden yakındaki parklar (Overpass API, `leisure=park`), **API anahtarı gerekmez**
- 📏 Kuş uçuşu mesafe + tahmini süre (yürüme ~80 m/dk, araç ~45 km/sa)
- 🔎 İsme göre arama, yarıçap seçimi (1 / 5 / 10 / 25 / 50 km)
- 🗺️ "Haritada aç" → park Google Haritalar'da işaretli açılır
- 🧭 "Yol tarifi" → 3 km'ye kadar yürüyüş, daha uzağa araç rotası
- 🎨 Material 3, açık/koyu tema, aşağı çekerek yenileme (pull-to-refresh)

## Teknoloji
| Katman | Kullanılan |
|---|---|
| Dil / Arayüz | Kotlin 2.1, Jetpack Compose (Material 3) |
| Konum | Google Play Services Location 21.3 |
| Park verisi | OpenStreetMap: Overpass API + Nominatim (yedek) |
| Harita / rota | Google Haritalar uygulamasına yönlendirme |
| Mimari | ViewModel + StateFlow (tek ekran durumu) |

## Android Studio ile çalıştırma
1. **Android Studio**'yu kur (developer.android.com/studio). İlk açılışta SDK'yı kendisi indirir.
2. `File → Open` ile bu klasörü (`ParkBul`) seç.
3. Gradle senkronizasyonu (Gradle Sync) bitene kadar bekle (ilk sefer 3-10 dk sürebilir).
4. Telefonda **Geliştirici seçenekleri → USB hata ayıklama (USB debugging)**'yı aç, USB ile bağla.
   - Alternatif: `Device Manager`'dan bir emülatör (Google Play'li sistem imajı) oluştur.
5. Üstteki yeşil ▶ **Run** butonuna bas.
6. Uygulama açılınca konum iznini ver; liste otomatik dolar.

> İpucu: Emülatörde konumu `… (Extended controls) → Location` menüsünden istediğin şehre ayarlayabilirsin.

### APK üretmek
`Build → Build App Bundle(s) / APK(s) → Build APK(s)` → çıktı: `app/build/outputs/apk/debug/app-debug.apk`

## Proje yapısı
```
app/src/main/java/com/enes/parkbul/
├── MainActivity.kt          # İzin akışı, Scaffold, alt menü (Liste / Harita)
├── ParkViewModel.kt         # Ekran durumu, yükleme, filtreler
├── data/
│   ├── Park.kt              # Model + mesafe (Haversine) ve biçimlendirme
│   ├── ParkRepository.kt    # Overpass API sorgusu ve JSON ayrıştırma
│   └── LocationProvider.kt  # FusedLocationProvider
└── ui/
    ├── theme/Theme.kt       # Yeşil Material 3 teması
    └── screens/             # PermissionScreen, HomeScreen, Components
```

## Bilinen sınırlar
- Mesafe **kuş uçuşu**dur; gerçek yürüme rotası Google Haritalar'da açılır.
- Park verisi OSM topluluğundan gelir; küçük parklar isimsiz olabilir.
- Overpass ücretsiz bir servistir; yoğun saatte yavaşlarsa uygulama yedek sunucuyu dener.
