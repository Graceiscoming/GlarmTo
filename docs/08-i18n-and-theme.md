# 08 · ภาษา (ไทย/อังกฤษ) และธีม

## ระบบภาษา

### ภาพรวม
- ผู้ใช้สลับภาษาในแอปได้ (ปุ่ม TH/EN หน้า Welcome และ Dashboard) โดยไม่ขึ้นกับภาษาของเครื่อง และเปลี่ยนทันทีไม่ต้อง restart
- ครั้งแรกที่เปิดแอป ถ้าเครื่องเป็นภาษาไทยจะเริ่มเป็นไทย นอกนั้นเป็นอังกฤษ
- ข้อความทั้งหมดอยู่ใน resource:
  - `app/src/main/res/values/strings.xml` — อังกฤษ (ค่า default)
  - `app/src/main/res/values-th/strings.xml` — ไทย
  - ทั้งสองไฟล์ต้องมี key ครบเท่ากัน (ตอนนี้ 294 key) มีเทสต์ตรวจ

### ไฟล์ที่เกี่ยวข้อง

| ไฟล์ | หน้าที่ |
|---|---|
| `data/preferences/LanguageManager.kt` | เก็บภาษา (`en`/`th`) ใน prefs `glarmto_language_prefs` และปล่อยเป็น `StateFlow`; `localizedContext(base, lang)` สร้าง Context ที่ใช้ Configuration ของภาษานั้น |
| `ui/util/LanguageProvider.kt` | composable ครอบทั้งแอป (ใน `MainActivity`) อ่าน `language` แล้ว (1) แทน `LocalContext` ด้วย `LocalizedContext` (2) แทน `LocalConfiguration` (3) `Locale.setDefault(...)` ให้การจัดรูปแบบวัน/ตัวเลขตามภาษาแอป |
| `ui/util/LocalizedContext.kt` | `ContextWrapper` ที่เปลี่ยนแค่ `Resources` (ยังหา Activity ต้นทางได้ผ่าน `findActivity()` ซึ่งจำเป็นสำหรับ PiP, permission, launcher) |
| `ui/util/LanguageToggleButton.kt` | ปุ่มแสดงภาษาถัดไป (กดแล้ว `languageManager.toggle()`) และ `goalLabel()` |
| `data/util/AppTexts.kt` | `fun interface AppTexts { get(id, vararg args) }` และ `ResourceTexts(application)` อ่าน string ตามภาษาปัจจุบัน**ทุกครั้งที่เรียก** |
| `data/util/DisplayNames.kt` | แปลงค่าที่เก็บเป็นอังกฤษ (กล้ามเนื้อ อุปกรณ์ เป้าหมาย) เป็น string resource |

### ใช้อย่างไรในโค้ด

- **ใน composable:** `stringResource(R.string.xxx)` หรือ `stringResource(R.string.f_xxx, arg1, arg2)`
- **ใน ViewModel / util / widget:** รับ `AppTexts` ผ่าน constructor แล้ว `texts.get(R.string.xxx)`
  (อย่าเก็บ String ที่แปลแล้วไว้นานๆ เพราะผู้ใช้อาจสลับภาษาภายหลัง)
- **วันที่/ตัวเลข:** ใช้ `SimpleDateFormat(..., Locale.getDefault())` ได้ เพราะ `LanguageProvider` ตั้ง default locale ให้แล้ว
- **ค่าที่บันทึกลง DB:** เก็บเป็นอังกฤษคงที่เสมอ (เช่น `goal = "Cut"`) แล้วแปลตอนแสดงผลด้วย `DisplayNames`
  ห้ามบันทึกข้อความที่แปลแล้วลง DB (ยกเว้นชื่อที่ผู้ใช้พิมพ์เอง)

### ข้อตกลงการตั้งชื่อ key
- `f_...` — ข้อความที่มี placeholder (`%1$s`, `%1$d`) เช่น `f_hello_user`
- `n_...` — ข้อความที่ขึ้นต้นด้วยตัวเลข
- `err_...` — ข้อความ error ในฟอร์ม
- ที่เหลือตั้งตามความหมาย snake_case

### เทสต์ที่คุ้มครองระบบภาษา
- `LocalizationResourcesTest` — key ของสองภาษาตรงกัน placeholder ตรงกัน
- `NoHardcodedUiTextTest` — สแกนซอร์ส UI หา `Text("...")` ที่เขียนข้อความตายตัว
- `LocalizedTextsTest`, `ResourceTextsTest`, `LocalizedContextTest`, `LanguageManagerTest`
- `LanguageSwitchUiTest`, `LanguageSwitchScreensUiTest`, `LanguageSwitchDashboardUiTest` — กดสลับภาษาแล้วหน้าจอเปลี่ยนจริง (Robolectric + Compose test)

ยังมีข้อความภาษาอังกฤษตายตัวหลงเหลือบางจุด (เทสต์จับไม่ได้เพราะอยู่ในรูป string template) ดู [10-review-findings.md](10-review-findings.md)

### เพิ่มข้อความใหม่
1. เพิ่ม `<string name="...">` ใน **ทั้ง** `values/strings.xml` และ `values-th/strings.xml`
2. ใช้ผ่าน `stringResource` หรือ `AppTexts`
3. รัน `.\gradlew testDebugUnitTest --tests "*Locali*"` และ `"*NoHardcodedUiTextTest"`

### เพิ่มภาษาที่สาม (ถ้าต้องการ)
- สร้าง `values-<code>/strings.xml`
- แก้ `LanguageManager` (ค่าที่รองรับ, `next`, `toggleLabel`, `localeFor`) — ตอนนี้ออกแบบเป็นสลับไปมาสองภาษา
- `app/build.gradle.kts` ปิด language split ของ App Bundle ไว้แล้ว ทุกภาษาจะติดไปกับ APK

## ระบบธีม

### ธีมที่มี (`data/preferences/ThemeManager.kt`, `ui/theme/Theme.kt`, `ui/theme/Color.kt`)

| ชื่อ (ค่าที่เก็บ) | สีหลัก | หมายเหตุ |
|---|---|---|
| `GlarmTo Classic` | แดงเลือดหมู (`BloodRed`) บนพื้นดำ | ค่าเริ่มต้น |
| `Ocean Flow` | ฟ้า/น้ำเงินทะเล | |
| `Neon Energy` | นีออน บนพื้นม่วงเข้ม | |
| `Forest Ground` | เขียวป่า | |
| `Aura 120Hz` | โทนม่วง/ชมพู | พื้นหลังโปร่ง และ `MainActivity` วาด `AnimatedAuraBackground` ไว้ข้างหลัง |

- ทุกธีมเป็นโทนมืด (`darkColorScheme`) ไม่มีโหมดสว่าง และไม่ใช้ dynamic color ของ Android 12
- `MainActivity` อ่าน `themeManager.currentTheme` แล้วส่งชื่อธีมเข้า `GlarmToTheme(themeName = ...)` ซึ่งเลือก color scheme (ชื่อที่ไม่รู้จัก → Classic) และตั้งสี status bar ตามพื้นหลัง
- เปลี่ยนธีมได้จากเมนูไอคอนจานสีบน Dashboard
- `Type.kt` แก้แค่ `bodyLarge` นอกนั้นใช้ค่า default ของ Material3

### `AnimatedAuraBackground`
- Canvas วาดวงกลมเรืองแสงหลายวงที่เคลื่อนที่ด้วย `rememberInfiniteTransition`
- `MainActivity` ตั้ง display mode ให้ refresh rate สูงสุดของเครื่อง เพื่อให้แอนิเมชันลื่น (ที่มาของชื่อ "120Hz")

### เพิ่มธีมใหม่
1. เพิ่มค่าสีใน `Color.kt`
2. สร้าง `darkColorScheme(...)` ใน `Theme.kt` และเพิ่มเงื่อนไขเลือกใน `GlarmToTheme`
3. เพิ่มค่าคงที่ชื่อธีมและใส่ในรายการของ `ThemeManager`
4. เมนูบน Dashboard วนตามรายการนั้น (ชื่อธีมแสดงเป็นอังกฤษ ถ้าต้องการแปลต้องเพิ่ม string resource และ mapping)

ข้อควรระวัง: บางจุดใน UI ใช้สีตายตัว (`Color.White` ฯลฯ) แทน `MaterialTheme.colorScheme` เช่น tint ของรูป avatar และข้อความ BMI ในหน้าโปรไฟล์ ถ้าทำธีมสว่างในอนาคตต้องไล่แก้จุดเหล่านี้
