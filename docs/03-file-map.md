# 03 · แผนที่ไฟล์ทั้งหมด

ทุกไฟล์ที่อยู่ใน git ของโปรเจกต์ Android (`GlarmTo/`) พร้อมหน้าที่ ตัวเลขในวงเล็บคือจำนวนบรรทัดโดยประมาณ
เพื่อให้รู้ว่าไฟล์ไหนใหญ่

ตัวย่อ: `glarmto/` = `GlarmTo/app/src/main/java/com/example/glarmto/`

## ไฟล์ build และตั้งค่า

| ไฟล์ | หน้าที่ |
|---|---|
| `settings.gradle.kts` | ประกาศ repository (google, mavenCentral), foojay toolchain resolver, มีโมดูลเดียว `:app` |
| `build.gradle.kts` (root) | ประกาศ plugin (android application, kotlin compose, ksp) แบบ `apply false` |
| `gradle.properties` | JVM 2GB, AndroidX, `nonTransitiveRClass`, `android.disallowKotlinSourceSets=false` (กัน warning ของ KSP) |
| `gradle/libs.versions.toml` | เวอร์ชัน library ส่วนใหญ่ (version catalog) |
| `gradle/wrapper/*`, `gradlew`, `gradlew.bat` | Gradle wrapper (Gradle 9.3.1) |
| `gradle/gradle-daemon-jvm.properties` | ระบุ JVM สำหรับ Gradle daemon |
| `app/build.gradle.kts` | ตั้งค่าแอป: sdk, applicationId, release minify, ปิด language split ของ App Bundle (ทุกภาษาต้องมาด้วย), dependencies (CameraX/ML Kit/accompanist เขียนเวอร์ชันตรงที่นี่) |
| `app/proguard-rules.pro` | ยังเป็น template เปล่า |
| `.gitignore`, `app/.gitignore`, `tools/.gitignore` | ไฟล์ที่ไม่เข้า git |
| `clean_for_release.bat` | ลบ build/, .gradle/, .idea/, *.iml แล้ว `gradlew clean` (ใช้ก่อน zip ส่งงาน) |

## จุดเริ่มต้นของแอป

| ไฟล์ | หน้าที่ |
|---|---|
| `app/src/main/AndroidManifest.xml` | สิทธิ์, Application class, MainActivity (PiP), widget receiver, FileProvider |
| `glarmto/GlarmToApplication.kt` (38) | สร้าง database, sessionManager, themeManager, languageManager, repository, productLookup แบบ lazy |
| `glarmto/MainActivity.kt` (246) | Activity เดียวของแอป, ตั้ง refresh rate, เลือกหน้าเริ่ม, `Screen` (แท็บล่าง), `MainScreen` (Scaffold + NavHost + bottom bar), callback สำหรับ PiP |

## ชั้นข้อมูล: `glarmto/data/`

### `data/local/` — Room

| ไฟล์ | หน้าที่ |
|---|---|
| `AppDatabase.kt` (148) | `@Database` version 15, รายการ entity 6 ตัว, migration 1→15 ทั้งหมด, `getDatabase()` singleton |
| `dao/GlarmToDao.kt` (120) | DAO ตัวเดียวของทั้งแอป: query ทุกตาราง (non-suspend) |
| `entity/UserEntity.kt` | ตาราง `user_log`: บัญชี + โปรไฟล์ + XP |
| `entity/WorkoutEntity.kt` | ตาราง `workout_log`: หนึ่งเซต |
| `entity/WorkoutSessionEntity.kt` | ตาราง `workout_sessions`: หนึ่งเซสชัน |
| `entity/NutritionEntity.kt` | ตาราง `nutrition_log`: หนึ่งรายการอาหาร (ชื่อ + kcal) |
| `entity/WaterEntity.kt` | ตาราง `water_log`: หนึ่งครั้งที่ดื่มน้ำ |
| `entity/RoutineEntity.kt` | ตาราง `routine_log`: routine (รายชื่อท่าคั่นด้วย `|`) |

### `data/preferences/` — SharedPreferences

| ไฟล์ | ไฟล์ prefs | หน้าที่ |
|---|---|---|
| `SessionManager.kt` | `glarmto_prefs` | username ที่ล็อกอินอยู่ + ธง "ตั้งโปรไฟล์แล้ว" ต่อผู้ใช้ |
| `ThemeManager.kt` | `glarmto_theme_prefs` | ชื่อธีมที่เลือก + `StateFlow` (ฟังการเปลี่ยนของ prefs) |
| `LanguageManager.kt` | `glarmto_language_prefs` | ภาษาที่เลือก (`en`/`th`) + `StateFlow`, สร้าง context ตามภาษา |

### `data/repository/`

| ไฟล์ | หน้าที่ |
|---|---|
| `GlarmToRepository.kt` (495) | จุดเข้าถึงข้อมูลจุดเดียว: CRUD ทุกตาราง, ช่วงวัน/เดือน, login/register (hash), XP/Level/daily cap, streak, สถิติช่วงเวลา, คัดลอกจากเมื่อวาน, export JSON/CSV |

### `data/util/` — ตรรกะล้วนและตัวช่วย

| ไฟล์ | หน้าที่ |
|---|---|
| `AppTexts.kt` | interface `AppTexts` + `ResourceTexts` (อ่าน string ตามภาษาที่เลือก สำหรับโค้ดนอก Compose) |
| `BarcodeNormalizer.kt` | แปลงบาร์โค้ดเป็นรูปมาตรฐาน (EAN-8/13, UPC-A→EAN-13, GTIN-14) และรายการรูปแบบที่ควรลองค้น |
| `BarcodeScanGate.kt` | ตัวกันไม่ให้กล้องยิงค้นบาร์โค้ดซ้ำทุกเฟรม (thread-safe) |
| `CalendarDayUtils.kt` | แปลงวันจาก DatePicker (UTC) เป็นวันท้องถิ่น, หา 00:00 ของวัน, ช่วงวันที่แก้ไขอาหารได้ |
| `CalorieBurnModel.kt` | Linear regression 5 ตัวแปร ประเมินแคลอรีที่เผาผลาญ |
| `DisplayNames.kt` | แปลง enum/ค่าที่เก็บเป็นอังกฤษ (กล้ามเนื้อ, อุปกรณ์, เป้าหมาย) เป็น string resource |
| `ExerciseLibrary.kt` | enum `MuscleGroup`, `Equipment`, รายการท่า 34 ท่า, `classify()` เดาโดยคีย์เวิร์ด |
| `ExercisePresets.kt` | รายชื่อท่าสำหรับ autocomplete/routine (5 หมวด 23 ท่า) |
| `GlarmToExport.kt` | สร้าง JSON/CSV เอง (ไม่ใช้ org.json เพื่อให้เทสต์บน JVM ได้) |
| `HealthCalculator.kt` | TDEE (Mifflin-St Jeor) + ปรับตามวันซ้อม/เป้าหมาย, แปลง % มาโครเป็นกรัม |
| `InstagramShareHelper.kt` | วาดรูปการ์ดสถิติ 1080×1920 แล้วเปิด share sheet |
| `LevelMath.kt` | สูตร XP ↔ Level |
| `MuscleBalance.kt` | คะแนน radar chart 5 แกน (ยังไม่ถูกวาดบนหน้าจอ) |
| `NetworkUtil.kt` | เช็กว่ามีเน็ตไหม |
| `NutritionOcrParser.kt` | regex แกะ kcal/โปรตีน/คาร์บ/ไขมัน จากข้อความ OCR (ไทย+อังกฤษ, kJ→kcal) |
| `OpenFoodFactsApi.kt` | data class `BarcodeNutrition` + เรียก API Open Food Facts และแปลงผล |
| `PasswordHasher.kt` | PBKDF2-HMAC-SHA256 เขียนเอง + salt + เปรียบเทียบแบบ constant-time |
| `PlateCalculator.kt` | คำนวณแผ่นน้ำหนักต่อข้าง (greedy) |
| `PoseAngleMath.kt` | มุมระหว่าง 3 จุด landmark |
| `ProductCache.kt` | `KeyValueStore` + `SharedPreferencesStore` + `ProductCache` (จำสินค้าตามบาร์โค้ด ล่าสุด N ตัว) |
| `ProductDataset.kt` | parser ของ `thai_products.tsv` + `AssetProductDataset` |
| `ProductLookup.kt` | `ProductSource`, `LookupResult`, ลำดับการค้น mine → cache → bundled → online |
| `RecoveryCalculator.kt` | โมเดลความล้ากล้ามเนื้อ 48 ชม. |
| `SessionGrouping.kt` | หาเซตที่ไม่อยู่ในเซสชันใดบนจอ (การ์ด Uncategorized ใน Workout/History) |
| `SetTime.kt` | เวลาที่จะบันทึกให้เซต (`loggedAtFor`) และ `performedAtMillis()` |
| `TodayTracker.kt` | "วันนี้" ที่เปลี่ยนตามปฏิทิน |
| `WorkoutGenerator.kt` (284) | ตัวสร้างแผนซ้อมออฟไลน์ + progressive overload |

## ชั้น UI: `glarmto/ui/`

| ไฟล์ | หน้าที่ |
|---|---|
| `login/WelcomeScreen.kt` | หน้าแรก: ชื่อแอป, ปุ่ม Log in / Create account, ปุ่มสลับภาษา |
| `login/LoginScreen.kt` | ฟอร์มล็อกอิน (เรียก `repository.login`) |
| `login/RegisterScreen.kt` | ฟอร์มสมัคร (เช็กกรอกครบ, รหัสตรงกัน, เรียก `repository.register`) |
| `onboarding/OnboardingScreen.kt` | ตั้งโปรไฟล์ครั้งแรก: เพศ อายุ น้ำหนัก ส่วนสูง เป้าหมาย วันซ้อม → คำนวณ TDEE |
| `dashboard/DashboardScreen.kt` (514) | หน้า Home: XP bar, ปุ่มประวัติ/ภาษา/ธีม/logout, แชร์ IG, export JSON, สถิติ 7/30 วัน, heatmap 91 วัน, น้ำ, สรุปเซต/อาหารวันนี้, กราฟ volume 7 วัน, การ์ด Muscle Recovery |
| `dashboard/DashboardViewModel.kt` (257) | state ของ Dashboard + export + แชร์ IG |
| `workout/WorkoutScreen.kt` (~800) | หน้าซ้อม: เริ่ม/จบเซสชัน, ฟอร์มบันทึกเซต, เสียง, routine queue, รายการเซสชันของวัน |
| `workout/VoiceCommandParser.kt` | `parseVoiceCommand` แยกชื่อท่า/น้ำหนัก/ครั้งจากเสียง |
| `workout/RestTimerViews.kt` | `RestTimerCard`, `PipRestTimer` |
| `workout/WorkoutDialogs.kt` | `FinishWorkoutDialog`, `RoutinePickerDialog`, `ConfettiBurst` |
| `workout/SessionCard.kt` | การ์ดเซสชันที่บันทึกแล้ว (กดเพื่อดูเซต) |
| `workout/WorkoutViewModel.kt` (357) | state การซ้อม, stopwatch, เพิ่ม/ลบเซต, คำแนะนำน้ำหนักจาก RPE, เตรียมข้อมูลให้ AI Generator |
| `workout/AiWorkoutGeneratorSheet.kt` | Bottom sheet เลือกเวลา/อุปกรณ์/กล้ามเนื้อ → แสดงแผน → Start |
| `workout/AiPoseTrackerScreen.kt` | กล้องหน้า + ML Kit Pose: วาดโครงกระดูก และบอกความลึก Squat |
| `workout/RecoveryViewModel.kt` | คำนวณ % ฟื้นตัวต่อกล้ามเนื้อ + คำแนะนำ |
| `workout/RecoveryScreen.kt` | มีแค่ composable `RecoveryBarItem` (แถบ % ฟื้นตัว) ที่ Dashboard ใช้ |
| `nutrition/NutritionScreen.kt` (405) | หน้าอาหาร: วันที่, เป้าแคลอรี, progress, มาโครเป้าหมาย, แก้วน้ำ, ฟอร์มเพิ่มอาหาร, สแกน, รายการอาหาร |
| `nutrition/NutritionViewModel.kt` | state อาหาร/น้ำของวันที่เลือก |
| `nutrition/AnimatedWaterGlass.kt` | แก้วน้ำมีคลื่น (Canvas) |
| `camera/CameraScannerScreen.kt` | กล้องหลัง + ML Kit Barcode/Text Recognition + dialog ไม่พบสินค้า |
| `camera/CameraSession.kt` | เก็บของที่ต้องคืนเมื่อปิดกล้อง (unbind, detector, executor) |
| `routines/RoutinesScreen.kt` | รายการ routine + dialog สร้าง 2 ขั้น (ตั้งชื่อ → เลือกท่า) |
| `routines/RoutineViewModel.kt` | เพิ่ม/ลบ routine |
| `history/HistoryScreen.kt` (335) | ประวัติรายวัน/รายเดือน จัดกลุ่มตามเซสชันและวัน ลบเซตได้ |
| `history/HistoryViewModel.kt` | query ตามวันหรือเดือนที่เลือก |
| `calculator/CalculatorScreen.kt` (517) | 4 แท็บ: My Profile (ดู/แก้โปรไฟล์, XP, BMI), 1RM, Plate Load, Account |
| `calculator/AccountSettings.kt` | แท็บ Account: เปลี่ยนรหัสผ่าน, ลบบัญชี |
| `calculator/CalculatorViewModel.kt` | บันทึกโปรไฟล์ (คำนวณ TDEE ใหม่) |
| `theme/Theme.kt` | `GlarmToTheme` + color scheme 5 แบบ (มืดทั้งหมด) |
| `theme/Color.kt` | ค่าสีของแต่ละธีม |
| `theme/Type.kt` | Typography (แก้แค่ bodyLarge) |
| `theme/AnimatedAuraBackground.kt` | พื้นหลังลูกแก้วเรืองแสงเคลื่อนไหวของธีม Aura |
| `util/LanguageProvider.kt` | ครอบทั้งแอปให้ `stringResource`/วันที่/ตัวเลข ใช้ภาษาที่เลือก |
| `util/LocalizedContext.kt` | ContextWrapper ที่เปลี่ยนแค่ Resources + `findActivity()` |
| `util/LanguageToggleButton.kt` | ปุ่ม TH/EN + `goalLabel()` |
| `util/OnResume.kt` | composable ช่วยเรียกโค้ดตอน ON_RESUME |
| `widget/GlarmToWidget.kt` | Glance widget (ข้อความคงที่ 2 บรรทัด) |
| `widget/GlarmToWidgetReceiver.kt` | receiver ของ widget |

## Resources: `app/src/main/res/` และ `assets/`

| ไฟล์ | หน้าที่ |
|---|---|
| `values/strings.xml`, `values-th/strings.xml` | ข้อความอังกฤษ/ไทย อย่างละ 294 รายการ (key ขึ้นต้น `f_` = มี placeholder, `n_` = ขึ้นต้นด้วยตัวเลข) |
| `values/colors.xml`, `values/themes.xml` | ธีม XML พื้นฐาน `Theme.GlarmTo` (ก่อน Compose วาด) |
| `drawable/men.png`, `drawable/girl.png` | รูป avatar ในหน้าโปรไฟล์ |
| `drawable/logo.jpg`, `logo_background.xml`, `ic_launcher_*` | โลโก้/ไอคอน |
| `mipmap-*/logo*.webp`, `ic_launcher*.webp`, `mipmap-anydpi-v26/*.xml` | ไอคอนแอปทุกความละเอียด (manifest ใช้ `@mipmap/logo`) |
| `layout/glarmto_widget_initial.xml` | layout ชั่วคราวของ widget ก่อน Glance วาด |
| `xml/glarmto_widget_info.xml` | ขนาด widget, อัปเดตทุก 24 ชม. |
| `xml/file_paths.xml` | FileProvider แชร์ได้เฉพาะ `cache/images/` |
| `xml/backup_rules.xml`, `xml/data_extraction_rules.xml` | กันไม่ให้ backup DB/prefs |
| `src/main/logo-playstore.png` | ไอคอน Play Store |
| `assets/thai_products.tsv` (~19,000 แถว, 1.2 MB) | ฐานข้อมูลสินค้าที่ขายในไทยจาก Open Food Facts |
| `assets/OPEN_FOOD_FACTS_NOTICE.txt` | ข้อความลิขสิทธิ์ ODbL ของข้อมูลสินค้า |

## สคริปต์นอกแอป

| ไฟล์ | หน้าที่ |
|---|---|
| `ml/train_calorie_model.py` | เทรน linear regression จาก `ml/calories.csv` แล้วพิมพ์ค่าคงที่ให้ copy ไปใส่ `CalorieBurnModel.kt` |
| `ml/calories.csv` | ชุดข้อมูล 15,000 แถว (Kaggle "Calories Burnt Prediction") |
| `tools/build_thai_products.py` | สร้าง `thai_products.tsv` จากไฟล์ export ของ Open Food Facts (~1.3 GB) |
| `tools/test_build_thai_products.py` | เทสต์ของสคริปต์ข้างบน |

## เทสต์

| ที่อยู่ | หน้าที่ |
|---|---|
| `app/src/test/java/com/example/glarmto/*.kt` + `ui/workout/` | เทสต์ JVM 73 ไฟล์ (รวม 586 เทสต์) |
| `app/src/test/java/com/example/glarmto/testsupport/` | 3 ไฟล์: `RecordingFakeGlarmToDao`, `StaticFakeSessionManager`/`MutableFakeSessionManager`, `MainDispatcherRule`, ตัวอ่าน strings.xml จริง (`StringFiles`, `XmlTexts`, `TestTexts`) |
| `app/src/test/java/com/example/glarmto/ui/workout/VoiceCommandParserTest.kt` | เทสต์ `parseVoiceCommand` |
| `app/src/test/resources/robolectric.properties` | `sdk=35` |
| `app/src/androidTest/.../ExampleInstrumentedTest.kt` | เทสต์บนเครื่องตัวอย่างจาก template |

รายละเอียดอยู่ใน [09-testing.md](09-testing.md)
