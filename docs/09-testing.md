# 09 · การทดสอบ

## ผลล่าสุด

รันหลังแก้ C1, H1–H4, M1–M10 และ L1–L9 ด้วย `.\gradlew testDebugUnitTest`:

| รายการ | จำนวน |
|---|---|
| ไฟล์เทสต์ | 73 |
| เทสต์ทั้งหมด | **586** |
| ผ่าน | 586 |
| ล้มเหลว / error / ข้าม | 0 / 0 / 0 |
| เวลา build+test | ~1 นาที (เมื่อ compile ไว้แล้ว) |

เทสต์บนเครื่องจริง (`connectedDebugAndroidTest`) ไม่ได้รัน มีแค่ `ExampleInstrumentedTest` จาก template ซึ่งน่าจะ fail เพราะเช็ก package ผิด (ดู 10-review-findings.md)

## วิธีรัน

```powershell
cd D:\GlarmTo\GlarmTo
```

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
```

```powershell
.\gradlew testDebugUnitTest
```

- เฉพาะคลาส: `.\gradlew testDebugUnitTest --tests "com.example.glarmto.XpLedgerTest"`
- เฉพาะเมธอด: `.\gradlew testDebugUnitTest --tests "*XpLedgerTest.someMethodName"`
- รายงาน HTML: `GlarmTo/app/build/reports/tests/testDebugUnitTest/index.html`
- ผล XML: `GlarmTo/app/build/test-results/testDebugUnitTest/`

## ประเภทเทสต์

1. **JVM ล้วน** — ทดสอบ `data/util/*` และ logic ที่ไม่แตะ Android เร็วที่สุด
2. **Robolectric** (`@RunWith(RobolectricTestRunner::class)`, SDK 35 จาก `src/test/resources/robolectric.properties`)
   — ทดสอบ ViewModel, SharedPreferences, Room แบบ in-memory, migration, manifest, resource
3. **Compose UI บน Robolectric** — `createComposeRule()` เรนเดอร์หน้าจอจริงแล้วกดปุ่ม (เช่นการสลับภาษา)
4. **อ่านไฟล์ซอร์ส/resource ตรงๆ** — เช่น `NoHardcodedUiTextTest`, `BackupRulesFileTest`, `ThaiProductsAssetTest`

`app/build.gradle.kts` ตั้ง `testOptions.unitTests.isIncludeAndroidResources = true` เพื่อให้ Robolectric อ่าน resource ได้

## ตัวช่วยใน `testsupport/`

| ไฟล์ | ของที่มี | ใช้ทำอะไร |
|---|---|---|
| `TestDoubles.kt` | `RecordingFakeGlarmToDao` | DAO ปลอมเก็บข้อมูลใน list/map และจดว่าถูกเรียกอะไรบ้าง เป็น `open` ให้ override บางเมธอดได้ |
| | `StaticFakeSessionManager`, `MutableFakeSessionManager` | SessionManager ปลอม (ผู้ใช้คงที่ / เปลี่ยนได้) |
| `MainDispatcherRule.kt` | `MainDispatcherRule` | JUnit rule แทน `Dispatchers.Main` ด้วย test dispatcher |
| `TestTexts.kt` | `StringFiles`, `XmlTexts`, `TestTexts` | อ่าน `strings.xml` จริงทั้งสองภาษา เพื่อเทียบข้อความโดยไม่ต้องใช้ Android และเป็น `AppTexts` ปลอม |

Repository ในเทสต์มักสร้างแบบ `GlarmToRepository(fakeDao, fakeSession, passwordIterations = 1_000)` เพื่อไม่ให้ hash ช้า

## แผนที่เทสต์ → สิ่งที่คุ้มครอง

ตัวเลขคือจำนวน `@Test` ในไฟล์

### บัญชีผู้ใช้ / ความปลอดภัย
| ไฟล์ | # | ตรวจอะไร |
|---|---|---|
| `PasswordHasherTest` | 23 | PBKDF2 ตรง test vector, รูปแบบที่เก็บ, verify/needsRehash, ค่าเพี้ยน |
| `PasswordAuthTest` | 21 | register/login, รหัสผิด, บัญชีเก่า plaintext/รหัสว่าง ถูกอัปเกรด |
| `LoginSetupTest` | 3 | ธง profileSetup sync ตอน login |
| `OnboardingProfileTest`, `OnboardingProfileRoomTest` | 4, 2 | บันทึก onboarding แล้วรหัสผ่านและคอลัมน์อื่นยังอยู่ (ตัวหลังรัน SQL จริงบน Room in-memory) |
| `SessionManagerRobolectricTest` | 3 | prefs ของ session |
| `BackupRulesFileTest`, `AppManifestTest` | 4, 3 | ปิด backup, การตั้งค่าใน manifest |

### ฐานข้อมูล / Repository / XP
| ไฟล์ | # | ตรวจอะไร |
|---|---|---|
| `DatabaseMigrationTest` | 9 | migration ทุกขั้นถึง 15 บน SQLite จริง (รวม loggedAtMillis, query เซสชันค้าง, xpAwardedOn และมาโคร) |
| `UnfinishedSessionTest` | 5 | เซสชันค้าง: กู้กลับ / ปิดให้ที่เซตสุดท้าย |
| `GlarmToRepositoryTest`, `GlarmToRepositoryFeaturesTest` | 10, 8 | CRUD, ช่วงวัน, copy from yesterday, streak, stats |
| `XpLedgerTest` | 23 | XP ต่อแถว, ลบแล้วหักคืนเท่าที่ได้, เพดาน 300, Mutex |
| `XpDayAndMacrosTest` | 6 | ลบของเก่าไม่คืนโควต้าวันนี้, บันทึกวันที่ได้ XP, มาโครของมื้ออาหาร |
| `SquatTrackingTest`, `OneRepMaxTest`, `AccountRulesTest` | 5, 3, 5 | วาดโครงกระดูก FILL_CENTER, นับครั้ง 5 ท่า, สูตร 1RM, กติกาบัญชี + เปลี่ยนรหัส/ลบบัญชี |
| `ImportBackupTest`, `TodaySummaryTest` | 4, 1 | อ่าน JSON/นำเข้า (ไม่ซ้ำ), ตัวเลขบน widget |
| `RestTimerPersistTest` | 2 | นาฬิกาพักนับต่อหลังแอปถูกปิด/ฆ่า, หมดเวลาหรือกด Skip แล้วล้างค่า |
| `XPLimitAndMidnightTest` | 4 | เพดานรายวันรีเซ็ตข้ามคืน |
| `WorkoutSessionRestoreTest` | 5 | VM กู้เซสชัน, ไม่สร้างเซสชันซ้อน, นาฬิกาพักตามนาฬิกาจริง |
| `ProfileSettingsTest` | 7 | บันทึกโปรไฟล์/เป้าแคลอรีไม่ทับ XP, เป้าที่ตั้งเองอยู่รอด, การบันทึกพร้อม XP ไม่หายทั้งคู่ |
| `LevelMathTest` | 9 | สูตร level |
| `GlarmToExportTest` | 5 | JSON/CSV |

### ViewModel / วันที่
| ไฟล์ | # | ตรวจอะไร |
|---|---|---|
| `DayRolloverViewModelTest` | 14 | ข้ามเที่ยงคืนแล้ว "วันนี้" ของทุก VM เลื่อนตาม |
| `TodayTrackerTest`, `CalendarDayUtilsTest` | 11, 5 | TodayTracker, แปลงวันจาก DatePicker, ช่วงแก้ไข 7 วันย้อนหลัง (รวมวัน DST) |
| `*ViewModelRobolectricTest` (Calculator, Dashboard, History, Nutrition, Routine, Workout) | 1–2 ต่อไฟล์ | smoke test ว่า VM ทำงานกับ repository |
| `RecoveryViewModelTest` | 11 | % ฟื้นตัว + คำแนะนำ |

### ตรรกะการซ้อม
| ไฟล์ | # | ตรวจอะไร |
|---|---|---|
| `RecoveryCalculatorTest` | 4 | โมเดล 48 ชม. |
| `MediumFixesTest` | 4 | ชื่อท่าที่พิมพ์เองนับ recovery/weekly balance, ไม่มีผู้ใช้ไม่ crash |
| `SetTimeTest` | 5 | เวลาของเซต และ recovery นับจากเวลาจริง |
| `ProgressiveOverloadTest` | 6 | deload/เพิ่มน้ำหนัก |
| `WorkoutGeneratorDeterminismTest` | 1 | seed เดียวกันได้แผนเดียวกัน |
| `OfflineAIFeaturesTest`, `WowFactorFeaturesTest`, `MLKitWowFactorsTest` | 4, 5, 9 | generator, CalorieBurnModel, PoseAngleMath, OCR parser ฯลฯ |
| `ExerciseClassificationTest`, `ExercisePresetsTest` | 12, 3 | `classify` และ preset |
| `HealthCalculatorGoalsTest`, `MacroGramsTest`, `PlateCalculatorTest` | 3, 3, 3 | TDEE, มาโคร, แผ่นน้ำหนัก |
| `RoutineLogicTest` | 3 | routine |
| `SessionGroupingTest` | 4 | เซตไหนเข้าการ์ด Uncategorized |
| `ui/workout/VoiceCommandParserTest` | 11 | `parseVoiceCommand` ไทย/อังกฤษ |

### บาร์โค้ด / สินค้า
| ไฟล์ | # | ตรวจอะไร |
|---|---|---|
| `ProductLookupTest`, `ProductLookupAppTest` | 32, 9 | ลำดับแหล่งข้อมูล, ออฟไลน์, remember |
| `ProductDatasetTest`, `ThaiProductsAssetTest` | 22, 18 | parser TSV และไฟล์ asset จริง |
| `ProductCacheTest` | 13 | LRU ใน prefs |
| `OpenFoodFactsParseTest` | 19 | แปลง JSON ของ OFF |
| `BarcodeNormalizerTest`, `BarcodeScanGateTest` | 12, 9 | normalize และ gate |
| `CameraSessionTest` | 14 | การปิดทรัพยากรกล้อง |
| `NetworkUtilRobolectricTest` | 1 | |

### ภาษา / UI
| ไฟล์ | # | ตรวจอะไร |
|---|---|---|
| `LocalizedTextsTest`, `LocalizationResourcesTest`, `ResourceTextsTest`, `LocalizedContextTest`, `LanguageManagerTest` | 27, 13, 10, 10, 21 | ระบบภาษา |
| `LanguageSwitchUiTest`, `LanguageSwitchScreensUiTest`, `LanguageSwitchDashboardUiTest` | 14, 10, 9 | สลับภาษาบนหน้าจอจริง |
| `NoHardcodedUiTextTest` | 4 | ไม่มี `Text("...")` ตายตัว |
| `DisplayNamesTest` | 9 | แปลงชื่อ enum |
| `DashboardHeaderLayoutUiTest` | 4 | แถบหัว Dashboard ไม่ล้นจอ |
| `ExampleUnitTest` | 1 | template |

### สคริปต์ Python
`GlarmTo/tools/test_build_thai_products.py` (รันด้วย `python -m pytest tools/` หรือ `python tools/test_build_thai_products.py` จาก `GlarmTo/`)

## ช่องโหว่ของการทดสอบ (สิ่งที่ยังไม่มีเทสต์)

- หน้าจอ Onboarding เอง (เทสต์ครอบที่ repository/DAO แล้ว แต่ยังไม่มี UI test ว่าหน้าจอเรียกเมธอดที่ถูก)
- การเลื่อนคิว routine/AI workout บนหน้าจอ (ไม่มี UI test)
- การเข้า PiP (ต้องใช้เครื่องจริง)
- กล้อง/ML Kit จริง (เทสต์ได้แค่ส่วน logic รอบๆ)
- เทสต์บนเครื่องจริงทั้งหมด

## แนวทางเขียนเทสต์ใหม่
- logic ใหม่ใส่ใน `data/util/` แล้วเทสต์แบบ JVM ล้วนก่อนเสมอ
- ต้องใช้ Repository → ใช้ `RecordingFakeGlarmToDao` + `StaticFakeSessionManager`
- ต้องใช้ ViewModel → `@get:Rule val mainDispatcherRule = MainDispatcherRule()` + `runTest`
- ทดสอบข้อความ → อ่านจาก `TestTexts` (ใช้ strings.xml จริง) ไม่ hardcode ข้อความในเทสต์
- แก้ schema → เพิ่มกรณีใน `DatabaseMigrationTest`
