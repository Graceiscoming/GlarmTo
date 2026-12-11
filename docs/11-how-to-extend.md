# 11 · คู่มือพัฒนาต่อ (สูตรสำเร็จสำหรับงานที่เจอบ่อย)

> path ย่อ `glarmto/` = `GlarmTo/app/src/main/java/com/example/glarmto/`

## กฎทั่วไปของโปรเจกต์

1. **ข้อความที่ผู้ใช้เห็นต้องอยู่ใน `strings.xml` ทั้งสองภาษา** ห้ามเขียน `Text("...")` ตายตัว
2. **ค่าที่เก็บลง DB เป็นอังกฤษคงที่** แปลตอนแสดงผลเท่านั้น
3. **ตรรกะ/สูตร ใส่ใน `data/util/`** เป็น Kotlin ล้วน แล้วเขียนเทสต์ JVM
4. **ทุกการแตะ DB ผ่าน `GlarmToRepository`** (DAO เป็น blocking ต้องอยู่บน `Dispatchers.IO`)
5. **แก้ entity = ต้องเขียน Migration** และเพิ่ม version
6. **รับวันจาก DatePicker ต้องผ่าน `CalendarDayUtils.localDayStartFromMaterialPickerUtc`**
7. **"วันนี้" ใน ViewModel ใช้ `TodayTracker`** และให้หน้าจอเรียก `OnResume { viewModel.refreshToday() }`
8. **อัปเดตแถว user ทีละคอลัมน์ หรือ copy จากแถวล่าสุดเสมอ** อย่าสร้าง `UserEntity(...)` ใหม่ (เคยเป็นบั๊ก C1 ใน 10-review-findings.md; ดูตัวอย่าง `saveOnboardingProfile`)
9. ก่อน push: `.\gradlew testDebugUnitTest` ต้องผ่านทั้งหมด

---

## A. เพิ่มคอลัมน์/ตารางในฐานข้อมูล

ตัวอย่าง: เพิ่มโน้ตให้ `nutrition_log` (ฐานข้อมูลตอนนี้คือ version 15 ดู `MIGRATION_14_15` ของจริงเป็นตัวอย่างได้)

1. แก้ entity `data/local/entity/NutritionEntity.kt`

   ```kotlin
   val note: String = ""
   ```

2. เพิ่ม migration ใน `data/local/AppDatabase.kt`

   ```kotlin
   val MIGRATION_15_16 = object : Migration(15, 16) {
       override fun migrate(db: SupportSQLiteDatabase) {
           db.execSQL("ALTER TABLE nutrition_log ADD COLUMN note TEXT NOT NULL DEFAULT ''")
       }
   }
   ```

   - ชนิดและ `NOT NULL`/`DEFAULT` ต้องตรงกับที่ Room คาดจาก entity เป๊ะ (Int → `INTEGER NOT NULL`, Int? → `INTEGER`, String → `TEXT NOT NULL`, Double/Float → `REAL NOT NULL`, Boolean → `INTEGER NOT NULL`)
   - ถ้าใส่ `@ColumnInfo(defaultValue = ...)` ใน entity ต้องใส่ DEFAULT ตรงกันใน SQL
3. ใส่ `MIGRATION_15_16` ลง `ALL_MIGRATIONS` และเปลี่ยน `@Database(version = 16)`
4. ถ้าต้องการ query ใหม่ เพิ่มใน `GlarmToDao` (ไม่ใช้ `suspend`) แล้วห่อใน Repository ด้วย `withContext(Dispatchers.IO)`
5. เพิ่มกรณีใน `DatabaseMigrationTest` (สร้าง DB เวอร์ชันเก่า → migrate → ตรวจคอลัมน์)
6. อัปเดต `RecordingFakeGlarmToDao` ใน `testsupport/TestDoubles.kt` ถ้าเพิ่มเมธอด DAO (ไม่งั้น compile เทสต์ไม่ผ่าน)
7. อัปเดตเอกสาร [04-data-layer.md](04-data-layer.md) และ `CLAUDE.md`

## B. เพิ่มหน้าจอใหม่ (ฟีเจอร์ใหม่)

1. สร้างโฟลเดอร์ `ui/<feature>/` มี `XxxScreen.kt` และ `XxxViewModel.kt`
2. ViewModel + Factory แบบเดียวกับที่มี:

   ```kotlin
   class XxxViewModel(private val repository: GlarmToRepository) : ViewModel() {
       val items: StateFlow<List<Foo>> = repository.getFoo()
           .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
   }

   class XxxViewModelFactory(private val repository: GlarmToRepository) : ViewModelProvider.Factory {
       @Suppress("UNCHECKED_CAST")
       override fun <T : ViewModel> create(modelClass: Class<T>): T = XxxViewModel(repository) as T
   }
   ```

   ถ้าต้องใช้ข้อความใน VM ให้รับ `texts: AppTexts` และส่ง `ResourceTexts(application)` จากหน้าจอ
3. ในหน้าจอ:

   ```kotlin
   val application = LocalContext.current.applicationContext as GlarmToApplication
   val viewModel: XxxViewModel = viewModel(factory = XxxViewModelFactory(application.repository))
   val items by viewModel.items.collectAsState()
   ```

4. เพิ่ม route ใน `MainActivity.kt`:
   - ถ้าเป็นแท็บล่าง: เพิ่มใน `sealed class Screen` (route, `titleRes`, icon) และในรายการแท็บ
   - ถ้าไม่ใช่: เพิ่ม `composable("xxx") { XxxScreen(...) }` ใน `NavHost` และเรียก `navController.navigate("xxx")`
   - ถ้าไม่ต้องการ bottom bar ให้เพิ่ม route ในเงื่อนไขที่ซ่อนแถบ
5. เพิ่มข้อความใน `strings.xml` ทั้งสองไฟล์
6. เพิ่มเทสต์ VM (`*RobolectricTest`) และถ้ามี logic ใหม่ ใส่ util + เทสต์ JVM

## C. เพิ่มท่าออกกำลังกาย

- `data/util/ExerciseLibrary.kt` → เพิ่ม `Exercise("ชื่อ", MuscleGroup.X, Equipment.Y)` (ทำให้ Recovery และ AI Generator รู้จัก)
- `data/util/ExercisePresets.kt` → เพิ่มชื่อในหมวด (ทำให้ autocomplete, routine dialog, voice รู้จัก)
- ถ้าชื่อมีคีย์เวิร์ดใหม่ ปรับ regex ใน `classify()` และเพิ่มกรณีใน `ExerciseClassificationTest`
- ชื่อท่าตอนนี้ไม่ได้แปล (แสดงเป็นอังกฤษทั้งสองภาษา และเป็นค่าที่บันทึกลง DB)

## D. เปลี่ยนกติกา XP

- ค่าคงที่ใน `GlarmToRepository` companion: `XP_PER_SET`, `XP_PER_MEAL`, `DAILY_XP_CAP`
- สูตร level ใน `data/util/LevelMath.kt`
- ถ้าเปลี่ยนสูตร level ผู้ใช้เดิมจะได้ level ใหม่ทันทีที่ได้/เสีย XP ครั้งถัดไป (เพราะคำนวณจาก xp ทุกครั้ง)
- รัน `XpLedgerTest`, `XPLimitAndMidnightTest`, `LevelMathTest`

## E. เทรนโมเดลแคลอรีใหม่

ดู [07-ml-camera-barcode.md](07-ml-camera-barcode.md#โมเดลแคลอรี) สรุป: แก้ `ml/calories.csv` หรือสคริปต์ → รัน `python train_calorie_model.py` → copy บรรทัด `private const val ...` ไปแทนใน `data/util/CalorieBurnModel.kt` → รันเทสต์

## F. อัปเดตฐานข้อมูลสินค้าไทย

ดู [07-ml-camera-barcode.md](07-ml-camera-barcode.md#สคริปต์สร้างฐานข้อมูลสินค้าไทย) แล้วรัน `ThaiProductsAssetTest`, `ProductDatasetTest`

## G. เพิ่มข้อความ/แปลภาษา

ดู [08-i18n-and-theme.md](08-i18n-and-theme.md#เพิ่มข้อความใหม่)

## H. ออก release

1. เพิ่ม `versionCode` (และ `versionName`) ใน `app/build.gradle.kts`
2. ตั้งค่า signing (ยังไม่มีในโปรเจกต์ — **อย่า commit keystore หรือรหัส** ให้ใช้ `keystore.properties` ที่อยู่ใน `.gitignore`)
3. `.\gradlew testDebugUnitTest`
4. `.\gradlew assembleRelease` (หรือ `bundleRelease` สำหรับ Play Store)
5. ติดตั้ง release บนเครื่องจริง ลองทุกหน้าจอ โดยเฉพาะกล้อง/ML Kit (minify อาจตัดคลาสที่ใช้ผ่าน reflection) ถ้าพังให้เพิ่ม keep rule ใน `proguard-rules.pro`
6. ถ้าแก้ schema: ทดสอบติดตั้งทับเวอร์ชันเก่า (ไม่ใช่ติดตั้งใหม่) เพื่อให้ migration ถูกรันจริง
7. ก่อน zip ส่งงาน: `clean_for_release.bat`

## I. Checklist ตอนรีวิว PR

- [ ] ข้อความใหม่อยู่ใน strings.xml ครบสองภาษา
- [ ] แก้ entity → มี migration + version + เทสต์
- [ ] ไม่มีการเรียก DAO บน main thread
- [ ] ไม่สร้าง `UserEntity` ใหม่ทับแถวเดิม
- [ ] วันที่จาก DatePicker ผ่านตัวแปลง UTC
- [ ] กล้อง: ลงทะเบียน detector กับ `CameraSession` และ `imageProxy.close()` ทุกเฟรม
- [ ] `testDebugUnitTest` ผ่าน
- [ ] อัปเดตเอกสารใน `docs/` ที่เกี่ยวข้อง
