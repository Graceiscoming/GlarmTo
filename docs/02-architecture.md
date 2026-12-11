# 02 · สถาปัตยกรรม

> path ในเอกสารนี้ย่อจาก `GlarmTo/app/src/main/java/com/example/glarmto/` เป็น `glarmto/`

## ภาพรวมแบบชั้น (MVVM)

```
┌──────────────────────────── UI (Jetpack Compose) ────────────────────────────┐
│ MainActivity → LanguageProvider → GlarmToTheme → MainScreen(NavHost + BottomBar) │
│   ui/<feature>/XxxScreen.kt   (อ่าน StateFlow ด้วย collectAsState, เรียกเมธอด VM)   │
└───────────────────────────────┬───────────────────────────────────────────────┘
                                │
┌───────────────────────────────▼──────────────────────────────┐
│ ViewModel: ui/<feature>/XxxViewModel.kt                       │
│  - ถือ state ของหน้าจอเป็น StateFlow                            │
│  - เรียก Repository / util / AppTexts                          │
└───────────────────────────────┬──────────────────────────────┘
                                │
┌───────────────────────────────▼──────────────────────────────┐
│ data/repository/GlarmToRepository.kt  (จุดเข้าถึงข้อมูลจุดเดียว) │
│  - รู้ว่าใครล็อกอินอยู่ (SessionManager) แล้วกรองข้อมูลตาม username  │
│  - ย้ายงาน DB ไป Dispatchers.IO                                │
│  - ตรรกะ XP / Level / Streak / Export / login-register         │
└───────┬──────────────────────────────┬───────────────────────┘
        │                              │
┌───────▼─────────┐          ┌─────────▼──────────────────────┐
│ Room            │          │ SharedPreferences              │
│ AppDatabase     │          │ SessionManager / ThemeManager  │
│ GlarmToDao      │          │ LanguageManager / ProductCache │
│ 6 entity        │          └────────────────────────────────┘
└─────────────────┘
ตรรกะล้วน (ไม่แตะ Android มากนัก ทดสอบง่าย): data/util/*.kt
```

## การสร้างออบเจกต์ (manual DI)

ไม่มี Hilt/Koin ทุกอย่างที่ต้องใช้ร่วมกันถูกสร้างครั้งเดียวใน `glarmto/GlarmToApplication.kt` แบบ `by lazy`
(สร้างเมื่อมีคนเรียกใช้ครั้งแรก):

| property | ชนิด | หมายเหตุ |
|---|---|---|
| `database` | `AppDatabase` | singleton ของ Room ไฟล์ชื่อ `glarmto_database` |
| `sessionManager` | `SessionManager` | ใครล็อกอินอยู่ |
| `themeManager` | `ThemeManager` | ธีมที่เลือก (StateFlow) |
| `languageManager` | `LanguageManager` | ภาษาที่เลือก (StateFlow) |
| `repository` | `GlarmToRepository(database.glarmToDao(), sessionManager)` | ใช้โดยทุก ViewModel |
| `productLookup` | `ProductLookup(...)` | ลำดับการค้นบาร์โค้ด: ของที่ผู้ใช้กรอกเอง → cache → ฐานข้อมูลในแอป → Open Food Facts |

หน้าจอดึง Application มาด้วย `LocalContext.current.applicationContext as GlarmToApplication`
แล้วสร้าง ViewModel ผ่าน Factory ที่เขียนเอง เช่น

```kotlin
val viewModel: WorkoutViewModel = viewModel(
    factory = WorkoutViewModelFactory(application.repository, ResourceTexts(application))
)
```

ViewModel และ Factory ที่มีอยู่:

| ViewModel | Factory รับ | ใช้ที่ |
|---|---|---|
| `DashboardViewModel` (AndroidViewModel) | application, repository | `DashboardScreen` |
| `RecoveryViewModel` | repository, `AppTexts` | `DashboardScreen` (การ์ด Muscle Recovery) |
| `WorkoutViewModel` | repository, `AppTexts` | `WorkoutScreen` |
| `NutritionViewModel` (AndroidViewModel) | application, repository | `NutritionScreen` |
| `RoutineViewModel` | repository | `RoutinesScreen` |
| `HistoryViewModel` (AndroidViewModel) | application, repository | `HistoryScreen` |
| `CalculatorViewModel` (AndroidViewModel) | application, repository | `CalculatorScreen` (แท็บ Profile) |

หน้า Welcome/Login/Register/Onboarding **ไม่มี ViewModel** เรียก `application.repository` ตรงจาก composable

ViewModel แต่ละตัวผูกกับ `NavBackStackEntry` ของเส้นทางนั้น (ค่าเริ่มต้นของ `viewModel()` ใน navigation-compose)
จึงอยู่รอดเมื่อสลับแท็บไปมา (เพราะ bottom bar ใช้ `saveState/restoreState`) แต่ตายเมื่อ back stack ถูกล้าง เช่นตอน logout

## จุดเริ่มต้นและ Navigation

ไฟล์: `glarmto/MainActivity.kt` (ทุกอย่างเกี่ยวกับ navigation อยู่ไฟล์นี้)

### `MainActivity.onCreate`
1. `enableEdgeToEdge()`
2. เลือก display mode ที่ refresh rate สูงสุดของเครื่อง (เช่น 120Hz) เพื่อให้แอนิเมชันลื่น
3. `setContent { LanguageProvider { GlarmToTheme { Box { [AnimatedAuraBackground ถ้าธีม Aura]; MainScreen(startDest) } } } }`
4. คำนวณ `startDest` จาก session **ครั้งเดียว** (`remember`) เพื่อไม่ให้การเปลี่ยนธีม/ภาษาไปรีเซ็ต NavHost:
   - ยังไม่มีผู้ใช้ล็อกอิน → `"welcome"`
   - ล็อกอินแล้วแต่ยังไม่ตั้งโปรไฟล์ → `"onboarding"`
   - ไม่งั้น → `"dashboard"`
5. มี `onUserLeaveHintCallback` ให้ `WorkoutScreen` ตั้งค่า เพื่อเข้า PiP ตอนผู้ใช้กด Home ระหว่างพักเซต

### เส้นทาง (routes)

| route | หน้าจอ | แสดง bottom bar |
|---|---|---|
| `welcome` | `ui/login/WelcomeScreen` | ไม่ |
| `login` | `ui/login/LoginScreen` | ไม่ |
| `register` | `ui/login/RegisterScreen` | ไม่ |
| `onboarding` | `ui/onboarding/OnboardingScreen` | ไม่ |
| `dashboard` | `ui/dashboard/DashboardScreen` | ใช่ (แท็บ Home) |
| `routines` | `ui/routines/RoutinesScreen` | ใช่ |
| `workout` | `ui/workout/WorkoutScreen` | ใช่ |
| `nutrition` | `ui/nutrition/NutritionScreen` | ใช่ |
| `calculator` | `ui/calculator/CalculatorScreen` (ป้ายแท็บคือ "Profile") | ใช่ |
| `history?mode={daily\|monthly}` | `ui/history/HistoryScreen` | ใช่ (ไม่มีแท็บของตัวเอง) |

แท็บล่างนิยามใน `sealed class Screen(route, titleRes, icon)` ลำดับ: Dashboard, Routines, Workout, Nutrition, Calculator

### การเปลี่ยนหน้าที่สำคัญ
- Login/Register สำเร็จ → ไป `dashboard` หรือ `onboarding` แล้ว `popUpTo("welcome") { inclusive = true }`
- Onboarding เสร็จ → `dashboard` และ pop `welcome`/`onboarding`
- Logout (ปุ่มใน Dashboard) → `repository.logout()` แล้วไป `welcome` พร้อม `popUpTo(0)` ล้าง back stack ทั้งหมด
- Dashboard → เมนูไอคอนประวัติ → `history?mode=daily` หรือ `history?mode=monthly`
- กล้องสแกน, กล้องเช็กท่า และแผ่น AI Generator **ไม่ใช่ route** แต่เป็น composable ที่หน้าจอแม่ "สลับไปแสดงแทน"
  (เช่น `if (showAiPoseTracker) { AiPoseTrackerScreen(...); return }`)

## การไหลของข้อมูล (reactive)

1. DAO คืน `Flow<...>` สำหรับข้อมูลที่หน้าจอต้องดูสด (Room จะ emit ใหม่ทุกครั้งที่ตารางเปลี่ยน)
2. Repository เติม `username` ของคนที่ล็อกอิน แล้วส่ง Flow ต่อ (ถ้าไม่มีผู้ใช้คืน `emptyFlow()`)
3. ViewModel แปลงเป็น `StateFlow` ด้วย `.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ค่าเริ่มต้น)`
4. Screen อ่านด้วย `collectAsState()`

การเขียนข้อมูล: Screen เรียกเมธอด VM → VM `viewModelScope.launch { repository.insertXxx(...) }` →
Repository `withContext(Dispatchers.IO)` แล้วเรียก DAO → Room แจ้ง Flow → หน้าจออัปเดตเอง

DAO เขียนแบบ **ไม่ใช่ `suspend`** โดยตั้งใจ (คอมเมนต์ใน `GlarmToDao.kt` บอกว่า Room+KSP สร้าง Java ผิดเมื่อมี suspend
ปนกับ overload อื่น) ดังนั้น **ห้ามเรียกเมธอด DAO ที่คืนค่าไม่ใช่ Flow บน main thread** ให้ผ่าน Repository ที่ห่อ `Dispatchers.IO` เสมอ

## ระบบ "วันนี้" ที่ตามปฏิทิน

ปัญหาเดิม: ViewModel อ่าน "วันนี้" ครั้งเดียวตอนสร้าง ถ้าเปิดแอปค้างข้ามเที่ยงคืนจะบันทึกลงเมื่อวาน
ทางแก้ (ใช้ทั้งแอป):

- `data/util/TodayTracker.kt` ถือ `today: StateFlow<Long>` (00:00 ของวันนี้)
  - `refresh()` อ่านวันใหม่
  - `refreshAndFollow(selected)` ถ้าวันเปลี่ยนและผู้ใช้กำลังดู "วันนี้" อยู่ จะเลื่อน `selected` ไปวันใหม่ด้วย (ถ้าผู้ใช้เลือกวันอื่นเองจะไม่ยุ่ง)
- `ui/util/OnResume.kt` เรียก action ทุกครั้งที่หน้าจอ ON_RESUME
- หน้าจอเรียก `OnResume { viewModel.refreshToday() }` และ VM สร้าง query "วันนี้" ด้วย `today.flatMapLatest { ... }`
- ใช้ใน Dashboard, Workout, Nutrition, History

## ข้อความที่ผู้ใช้เห็น (สองภาษา)

- ข้อความทั้งหมดอยู่ใน `res/values/strings.xml` (อังกฤษ) และ `res/values-th/strings.xml` (ไทย) อย่างละ 294 ข้อความ
- ใน composable ใช้ `stringResource(R.string.xxx)`
- ในโค้ดที่ไม่ใช่ composable (ViewModel, WorkoutGenerator, Widget) ใช้ interface `AppTexts`
  (`data/util/AppTexts.kt`) ตัวจริงคือ `ResourceTexts(application)` ที่อ่านตามภาษาที่เลือกในแอป ณ ตอนเรียก
- รายละเอียดเต็มอยู่ใน [08-i18n-and-theme.md](08-i18n-and-theme.md)

## หลายผู้ใช้ในเครื่องเดียว

- ทุกตาราง (ยกเว้น `user_log` ที่ใช้ username เป็น primary key) มีคอลัมน์ `username`
- `SessionManager` เก็บ username ที่ล็อกอินอยู่ใน SharedPreferences `glarmto_prefs`
- Repository อ่าน `sessionManager.getCurrentUser()` ทุกครั้งที่สร้าง query แล้วใส่ username ลงไป
  ข้อควรรู้: Flow ที่ ViewModel สร้างไว้ตอนเริ่มจะผูกกับ username ณ ตอนนั้น การสลับผู้ใช้จึงต้องล้าง back stack (ซึ่ง logout ทำอยู่แล้ว)

## Threading โดยย่อ

| งาน | ทำที่ |
|---|---|
| อ่าน/เขียน DB | `Dispatchers.IO` ใน Repository |
| hash รหัสผ่าน (PBKDF2 120,000 รอบ) | `Dispatchers.IO` ใน `register/login` |
| เรียก Open Food Facts | `Dispatchers.IO` ใน `OpenFoodFactsApi.find` |
| อ่านไฟล์ `thai_products.tsv` (ครั้งแรก) | `Dispatchers.IO` ใน `AssetProductDataset.find` |
| วิเคราะห์ภาพกล้อง | executor ของ `CameraSession` (thread เดียว) |
| สร้างรูป IG Story | `Dispatchers.IO` แล้วสลับไป `Main` ตอนเปิด share sheet |
| นาฬิกาพัก, stopwatch | coroutine บน main (`LaunchedEffect` / `viewModelScope`) |
