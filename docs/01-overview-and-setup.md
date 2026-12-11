# 01 · ภาพรวมโปรเจกต์และการตั้งเครื่อง

## แอปนี้คืออะไร

GlarmTo (กล้ามโต) เป็นแอปติดตามการออกกำลังกายบน Android ที่รวมทุกอย่างไว้ในแอปเดียว:

- บันทึกการเวทเทรนนิ่งเป็นเซสชัน (เริ่ม → บันทึกเซต → จบพร้อมให้คะแนน) มีนาฬิกาพักระหว่างเซตที่ย่อเป็นหน้าต่างลอย (PiP) ได้
- บันทึกเซตด้วยเสียง (พูด "สควอท 100 กิโล 8 ครั้ง")
- สร้างแผนซ้อมอัตโนมัติแบบออฟไลน์ (เรียกในแอปว่า AI Workout) ที่ดูความล้าของกล้ามเนื้อและประวัติการซ้อม
- กล้องเช็กท่า Squat (ML Kit Pose Detection)
- บันทึกอาหาร/แคลอรี น้ำดื่ม สแกนบาร์โค้ดสินค้า (มีฐานข้อมูลสินค้าไทยติดมากับแอป) และสแกนฉลากโภชนาการ (OCR)
- โปรไฟล์ คำนวณ TDEE/มาโคร, เครื่องคิด 1RM, เครื่องคิดแผ่นน้ำหนักบนบาร์
- ระบบเกม: XP, Level, Streak, Heatmap, Confetti, แชร์การ์ดสถิติลง IG Story
- ประวัติรายวัน/รายเดือน, Routine ที่สร้างเอง, Export ข้อมูลเป็น JSON
- สองภาษา (ไทย/อังกฤษ) สลับในแอปได้ทันที, ธีมสี 5 แบบ, App Widget บนหน้าจอโฮม

ทุกอย่างเก็บในเครื่อง ไม่มี backend ข้อมูลของแต่ละผู้ใช้แยกกันด้วยคอลัมน์ `username`

## เทคโนโลยีและเวอร์ชัน

ค่าทั้งหมดมาจาก `GlarmTo/gradle/libs.versions.toml` และ `GlarmTo/app/build.gradle.kts`

| ส่วน | ค่า |
|---|---|
| ภาษา | Kotlin 2.2.10, Java target 11 |
| Android Gradle Plugin | 9.1.0 (ใช้ KSP 2.3.2 สร้างโค้ด Room) |
| SDK | minSdk 24 (Android 7.0), targetSdk/compileSdk 36 |
| applicationId | `com.graceiscoming.glarmto` (ส่วน `namespace` / package ของโค้ดยังเป็น `com.example.glarmto`) |
| เวอร์ชันแอป | versionCode 1, versionName "1.0" |
| UI | Jetpack Compose (BOM 2024.09.00), Material 3, material-icons-extended |
| Navigation | navigation-compose 2.8.4 |
| ViewModel | lifecycle-viewmodel-compose 2.8.7 |
| ฐานข้อมูล | Room 2.6.1 |
| กล้อง | CameraX 1.3.4 (เขียนเวอร์ชันตรงใน build.gradle.kts) |
| ML | ML Kit barcode-scanning 17.3.0, text-recognition 16.0.1, pose-detection(+accurate) 17.0.0 |
| สิทธิ์กล้องใน Compose | accompanist-permissions 0.34.0 |
| เอฟเฟกต์ | konfetti-compose 2.0.4 |
| Widget | Glance appwidget/material3 1.1.0 |
| เทสต์ | JUnit 4, Robolectric 4.14.1 (SDK 35), kotlinx-coroutines-test 1.9.0, Compose UI test |

ไม่มี Retrofit/OkHttp: เรียก Open Food Facts ด้วย `HttpURLConnection` และแปลง JSON ด้วย `org.json`

## โครงสร้าง repo ชั้นบนสุด

```
D:\GlarmTo\                     <- git root
├── CLAUDE.md                   คำแนะนำสำหรับ Claude Code (มีบางจุดล้าสมัย ดู 10-review-findings.md)
├── README.md                   README หน้า GitHub (ภาษาไทย/อังกฤษ เน้นนำเสนอฟีเจอร์)
├── idea.md, functionsum.md,    โน้ตไอเดีย สรุปฟังก์ชัน และบันทึกความคืบหน้า (ภาษาไทย)
│   update.md
├── figma(wireframe)/           ไฟล์ wireframe
├── docs/                       เอกสารชุดนี้
└── GlarmTo/                    <- โปรเจกต์ Android จริง (รันคำสั่ง Gradle จากตรงนี้)
    ├── app/                    โมดูลเดียวของแอป
    ├── gradle/                 libs.versions.toml, wrapper
    ├── ml/                     สคริปต์เทรนโมเดลแคลอรี + ชุดข้อมูล
    ├── tools/                  สคริปต์สร้างฐานข้อมูลสินค้าไทย + เทสต์ของสคริปต์
    └── clean_for_release.bat   ลบ cache/build/.idea ก่อน zip ส่งงาน
```

รายละเอียดทุกไฟล์อยู่ใน [03-file-map.md](03-file-map.md)

## ตั้งเครื่องให้พร้อมพัฒนา

1. ติดตั้ง **Android Studio** (เวอร์ชันที่รองรับ AGP 9.1) แล้วเปิดโฟลเดอร์ `D:\GlarmTo\GlarmTo` (ไม่ใช่ git root)
2. Gradle ต้องการ Java ถ้ารันจาก terminal แล้วเจอ `JAVA_HOME is not set` ให้ชี้ไปที่ Java ที่มากับ Android Studio:

   ```powershell
   $env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
   ```

3. Robolectric จะดาวน์โหลด Android SDK 35 แบบ jar มาเองในครั้งแรกที่รันเทสต์ (ต้องต่อเน็ตครั้งแรก)

## คำสั่งที่ใช้บ่อย (รันจาก `GlarmTo/`)

```powershell
.\gradlew assembleDebug
```

สร้าง APK debug ไปที่ `app/build/outputs/apk/debug/`

```powershell
.\gradlew assembleRelease
```

สร้าง release ที่เปิด minify + shrink resources (`proguard-rules.pro` ยังเป็นไฟล์เปล่าจาก template) ยังไม่มีการตั้ง signing config ในโปรเจกต์

```powershell
.\gradlew testDebugUnitTest
```

รันเทสต์ JVM ทั้งหมด (รวม Robolectric) รายงานอยู่ที่ `app/build/reports/tests/testDebugUnitTest/index.html`

```powershell
.\gradlew testDebugUnitTest --tests "com.example.glarmto.GlarmToRepositoryTest"
```

รันเฉพาะคลาสเดียว (ใส่ `--tests "*ชื่อคลาส.ชื่อเมธอด"` เพื่อรันเทสต์เดียว)

```powershell
.\gradlew connectedDebugAndroidTest
```

เทสต์บนเครื่องจริง/อีมูเลเตอร์ (มีแค่ตัวอย่างเดียว และตอนนี้น่าจะ fail ดู 10-review-findings.md)

ไม่มี lint/formatter เพิ่มเติมนอกจากค่า default ของ Android

## สิ่งที่แอปขอจากเครื่อง (AndroidManifest.xml)

| รายการ | ใช้ทำอะไร |
|---|---|
| `CAMERA` + `uses-feature camera` | สแกนบาร์โค้ด/ฉลาก และกล้องเช็กท่า (ขอสิทธิ์ตอนเปิดใช้ ผ่าน accompanist) |
| `INTERNET` | ค้นสินค้าใน Open Food Facts (speech-to-text ใช้แอปของระบบ ไม่ได้ใช้สิทธิ์นี้ของเรา) |
| `allowBackup="false"` + `backup_rules.xml` + `data_extraction_rules.xml` | ปิด auto backup ทั้งหมด เพราะ DB มี hash รหัสผ่าน |
| Activity `MainActivity` `supportsPictureInPicture="true"` | ให้นาฬิกาพักย่อเป็นหน้าต่างลอยได้ |
| `configChanges=screenSize|...|orientation` | หมุนจอ/เข้า-ออก PiP โดยไม่สร้าง Activity ใหม่ (state ใน `remember` จึงไม่หาย) |
| Receiver `GlarmToWidgetReceiver` | App Widget (Glance) |
| Provider `FileProvider` (`${applicationId}.fileprovider`, `xml/file_paths.xml`) | แชร์รูปการ์ด IG Story จาก `cacheDir/images/` |
