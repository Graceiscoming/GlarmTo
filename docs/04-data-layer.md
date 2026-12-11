# 04 · ชั้นข้อมูล (Room, SharedPreferences, Repository)

> path ย่อ `glarmto/` = `GlarmTo/app/src/main/java/com/example/glarmto/`

## 1. ฐานข้อมูล Room

- ไฟล์: `glarmto/data/local/AppDatabase.kt`
- ชื่อไฟล์ DB บนเครื่อง: `glarmto_database`
- **version 15**, `exportSchema = false` (ไม่มีไฟล์ schema JSON ในโปรเจกต์ ต้องดู schema จาก entity และ migration)
- ไม่มี foreign key ระหว่างตาราง ความสัมพันธ์ทั้งหมดเป็นแค่ค่าที่ตรงกัน (`username`, `sessionId`)
- เวลาเก็บเป็น `Long` มิลลิวินาที (epoch) ทั้งหมด

### แผนภาพความสัมพันธ์

```
user_log (username PK)
   │ username
   ├──< workout_sessions (sessionId PK) ──< workout_log.sessionId (อาจเป็น null)
   ├──< workout_log
   ├──< nutrition_log
   ├──< water_log
   └──< routine_log
```

### ตาราง `user_log` — `entity/UserEntity.kt`

| คอลัมน์ | ชนิด | ค่าเริ่มต้น | ความหมาย |
|---|---|---|---|
| `username` | TEXT PK | – | ชื่อผู้ใช้ (ตัวพิมพ์เล็ก/ใหญ่ต่างกันถือว่าคนละคน) |
| `password` | TEXT | `""` | hash รูปแบบ `pbkdf2-sha256$รอบ$salt$hash` (บัญชีเก่าอาจเป็น plaintext หรือว่าง) |
| `createdAt` | INTEGER | เวลาตอนสร้าง | |
| `age` | INTEGER | 0 | |
| `isMale` | INTEGER (bool) | true | |
| `weight` | REAL | 0.0 | กก. |
| `height` | REAL | 0.0 | ซม. |
| `dailyGoal` | INTEGER | 2500 | เป้าแคลอรี/วัน |
| `profileSetup` | INTEGER (bool) | false | ผ่าน onboarding แล้วหรือยัง |
| `xp` | INTEGER | 0 | XP สะสมทั้งหมด |
| `level` | INTEGER | 1 | คำนวณจาก xp เสมอ (`LevelMath.levelForXp`) |
| `defaultRestSeconds` | INTEGER | 60 | เวลาพักเริ่มต้นหลังบันทึกเซต |
| `dailyXPEarned` | INTEGER | 0 | XP ที่ได้ในวัน `lastXPDate` |
| `lastXPDate` | INTEGER | 0 | 00:00 ของวันที่ได้ XP ล่าสุด |
| `goal` | TEXT | "Maintain" | "Cut" / "Maintain" / "Bulk" (เก็บเป็นอังกฤษเสมอ) |
| `workoutDays` | INTEGER | 3 | วันซ้อมต่อสัปดาห์ 0–7 |
| `macroProteinPct`, `macroCarbPct`, `macroFatPct` | INTEGER | 30/40/30 | % พลังงานจากแต่ละมาโคร |
| `dailyWaterGoalMl` | INTEGER | 2000 | เป้าน้ำ/วัน (มล.) |

### ตาราง `workout_log` — `entity/WorkoutEntity.kt`

| คอลัมน์ | ชนิด | ความหมาย |
|---|---|---|
| `id` | INTEGER PK auto | |
| `exerciseName` | TEXT | ชื่อท่า (พิมพ์เองได้ ไม่จำเป็นต้องอยู่ใน `ExerciseLibrary`) |
| `weight` | REAL | กก. (0 = bodyweight) |
| `reps` | INTEGER | จำนวนครั้ง |
| `dateInMillis` | INTEGER | **00:00 ของ "วันที่เลือก"** (ใช้จัดเซตเข้าวัน) |
| `username` | TEXT | เจ้าของ (default "admin" สำหรับข้อมูลก่อนมีระบบผู้ใช้) |
| `sessionId` | INTEGER? | เซสชันที่เซตนี้อยู่ (null = นอกเซสชัน แสดงเป็น "Uncategorized") |
| `rpe` | INTEGER? | 1–10 ไม่บังคับ |
| `xpAwarded` | INTEGER | XP ที่เซตนี้ได้จริง (0 ถ้าเกินโควต้า หรือเป็นเซตที่คัดลอกมา) ใช้ตอนลบเพื่อหักคืนเท่าที่ได้ |
| `xpAwardedOn` | INTEGER | 00:00 ของวันที่เซตนี้ได้ XP (0 = ไม่รู้) ใช้ตัดสินว่าลบแล้วคืนโควต้าวันนี้ไหม |
| `loggedAtMillis` | INTEGER | เวลาจริงที่ทำเซต (วันนี้ = ตอนกด, ย้อนหลัง = เที่ยงวันของวันนั้น) 0 = ไม่รู้ ให้อ่านผ่าน `performedAtMillis()` ใน `data/util/SetTime.kt` |

### ตาราง `workout_sessions` — `entity/WorkoutSessionEntity.kt`

| คอลัมน์ | ชนิด | ความหมาย |
|---|---|---|
| `sessionId` | INTEGER PK auto | |
| `startTimeInMillis` | INTEGER | เวลาจริงที่กด Start |
| `endTimeInMillis` | INTEGER? | เวลาจริงที่กด Finish (null = ยังไม่จบ) |
| `durationSeconds` | INTEGER | ความยาวเซสชัน |
| `dateInMillis` | INTEGER | 00:00 ของวันที่เลือกตอนกด Start |
| `username` | TEXT | |
| `sessionName` | TEXT | ชื่อที่ผู้ใช้ตั้งตอนจบ (ว่าง → "dd MMM Workout") |
| `notes` | TEXT | โน้ต |
| `exhaustionLevel`, `satisfactionLevel` | INTEGER | ดาว 1–5 (0 = ไม่ได้ให้) |

### ตาราง `nutrition_log` — `entity/NutritionEntity.kt`

| คอลัมน์ | ชนิด | ความหมาย |
|---|---|---|
| `id` | INTEGER PK auto | |
| `foodName` | TEXT | ชื่ออาหาร (ว่าง → "Quick add") |
| `calories` | INTEGER | kcal |
| `protein`, `carbs`, `fat` | INTEGER | กรัม (0 = ไม่รู้) จากการสแกนหรือกรอกเอง |
| `dateInMillis` | INTEGER | 00:00 ของวันที่เลือก |
| `username` | TEXT | |
| `xpAwarded` | INTEGER | XP ที่ได้จริง |
| `xpAwardedOn` | INTEGER | 00:00 ของวันที่ได้ XP (0 = ไม่รู้) |

### ตาราง `water_log` — `entity/WaterEntity.kt`
`id` PK, `username`, `dateInMillis` (00:00 ของวันที่เลือก), `amountMl` (250 หรือ 500 จากปุ่ม)

### ตาราง `routine_log` — `entity/RoutineEntity.kt`
`id` PK, `username`, `routineName`, `exercises` (ชื่อท่าต่อกันด้วย `|` เช่น `"Squat|Leg Press|Lunges"`)

### ประวัติ migration (อ่านจาก `AppDatabase.kt`)

| จาก→ถึง | เปลี่ยนอะไร |
|---|---|
| 1→2 | สร้าง `user_log(username, createdAt)` + ใส่ผู้ใช้ `admin`; เพิ่ม `username` ให้ `workout_log`, `nutrition_log` (default 'admin') |
| 2→3 | `user_log` + age, isMale, weight, height, dailyGoal, profileSetup |
| 3→4 | สร้าง `routine_log` |
| 4→5 | `user_log` + xp, level |
| 5→6 | `user_log` + defaultRestSeconds |
| 6→7 | `user_log` + dailyXPEarned, lastXPDate |
| 7→8 | `user_log` + goal, workoutDays |
| 8→9 | สร้าง `workout_sessions`; `workout_log` + sessionId |
| 9→10 | `workout_sessions` + sessionName, notes, exhaustionLevel, satisfactionLevel |
| 10→11 | `user_log` + macro*Pct, dailyWaterGoalMl; `workout_log` + rpe; สร้าง `water_log` |
| 11→12 | `user_log` + password |
| 12→13 | `workout_log` + xpAwarded (default 10), `nutrition_log` + xpAwarded (default 5) — ถือว่าแถวเก่าได้ XP มาตรฐาน |
| 13→14 | `workout_log` + loggedAtMillis (default 0) แล้วเติมเวลาเริ่มของเซสชันให้เซตที่อยู่ในเซสชัน |
| 14→15 | `workout_log`, `nutrition_log` + xpAwardedOn (default 0); `nutrition_log` + protein, carbs, fat (default 0) |

`ALL_MIGRATIONS` รวมทุกตัว และเทสต์ `DatabaseMigrationTest` ใช้ array นี้ตรวจ

**กฎเหล็ก:** แก้ entity เมื่อไหร่ ต้อง (1) เพิ่ม `MIGRATION_15_16` ที่ ALTER/CREATE ให้ตรง entity เป๊ะ
(2) เพิ่มลง `ALL_MIGRATIONS` (3) เพิ่ม `version` (4) เพิ่มเทสต์ใน `DatabaseMigrationTest`
ถ้าลืม แอปของคนที่อัปเดตจะ crash ตอนเปิด (Room ไม่ได้ตั้ง `fallbackToDestructiveMigration`) ดูขั้นตอนใน [11-how-to-extend.md](11-how-to-extend.md)

## 2. DAO — `glarmto/data/local/dao/GlarmToDao.kt`

DAO ตัวเดียว ทุกเมธอด**ไม่ใช่ suspend** แบ่งเป็น 2 แบบ:
- คืน `Flow<...>` → ใช้ดูข้อมูลสด เรียกจากที่ไหนก็ได้ (Room ทำงานบน thread ของตัวเอง)
- คืนค่าตรง (`Long`, `Int`, `List`, entity) → **blocking** ต้องเรียกบน `Dispatchers.IO` เท่านั้น

| กลุ่ม | เมธอด |
|---|---|
| User | `insertUser` (IGNORE ถ้าซ้ำ, คืน -1), `updateUser` (แทนทั้งแถว), `updatePassword` (แก้คอลัมน์เดียว), `saveOnboardingProfile` (แก้เฉพาะคอลัมน์โปรไฟล์ตอน onboarding), `updateProfileSettings` (ฟอร์มหน้า Profile), `updateDailyGoal`, `updateXp` (เฉพาะ 4 คอลัมน์ XP), `getUser(username): Flow` |
| Workout | `getWorkoutsForDate(start,end,user): Flow`, `insertWorkout` (REPLACE), `deleteWorkout(id)`, `getWorkoutXp/setWorkoutXp`, `setWorkoutXpEarned` (XP + วัน), `getWorkoutXpDay`, `getLatestWorkoutByName` |
| Session | `insertWorkoutSession`, `updateWorkoutSession`, `getWorkoutSessionsForDate: Flow`, `getWorkoutsForSession: Flow`, `getUnfinishedSessions` (ยังไม่จบ ใหม่สุดก่อน), `getLastSetTimeInSession` |
| Nutrition | `getNutritionForDate: Flow`, `insertNutrition`, `deleteNutrition`, `getNutritionXp/setNutritionXp`, `setNutritionXpEarned`, `getNutritionXpDay` |
| Routine | `getRoutines: Flow`, `insertRoutine`, `deleteRoutine` |
| Water | `getWaterForDate: Flow`, `insertWater`, `deleteWater` |
| อ่านครั้งเดียว | `getAllWorkoutsForUser`, `getAllNutritionForUser`, `getAllWaterForUser`, `getWorkoutsBetween`, `getNutritionBetween` |

query ช่วงเวลาใช้ `dateInMillis >= start AND dateInMillis <= end` (ปิดทั้งสองข้าง)
การลบใช้แค่ `id` ไม่เช็ก username

## 3. SharedPreferences — `glarmto/data/preferences/`

### `SessionManager` (prefs `glarmto_prefs`)
| key | ค่า |
|---|---|
| `current_username` | ผู้ใช้ที่ล็อกอินอยู่ (ไม่มี = ยังไม่ล็อกอิน) |
| `profile_setup_<username>` | ธงว่าตั้งโปรไฟล์แล้ว (สำเนาของ `user_log.profileSetup` เพื่ออ่านเร็วตอนเปิดแอป) |

- `loginUser`, `logoutUser` (ลบทั้ง username และธงของคนนั้น), `getCurrentUser`, `setProfileSetup`, `isProfileSetup`
- เป็น `open class` และ constructor รับ `Context?` เพื่อให้เทสต์สร้างตัวปลอมได้ (`SessionManager(null)`)

### `ThemeManager` (prefs `glarmto_theme_prefs`, key `app_theme`)
- ชื่อธีม 5 แบบเป็นค่าคงที่: `GlarmTo Classic`, `Ocean Flow`, `Neon Energy`, `Forest Ground`, `Aura 120Hz`
- `currentTheme: StateFlow<String>` อัปเดตผ่าน `OnSharedPreferenceChangeListener`
- `setTheme(name)` เขียน prefs แล้ว listener จะส่งค่าใหม่ให้ StateFlow

### `LanguageManager` (prefs `glarmto_language_prefs`, key `app_language`)
- ค่า `en` หรือ `th`; ครั้งแรกตามภาษาเครื่อง (ไทยถ้าเครื่องเป็นไทย ไม่งั้นอังกฤษ)
- `language: StateFlow`, `setLanguage`, `toggle`, `localizedContext(base)`; companion: `next`, `toggleLabel`, `localeFor`

### prefs อื่น
| ชื่อ | ใช้โดย | เก็บอะไร |
|---|---|---|
| `glarmto_product_cache` | `ProductCache` (max 300) | สินค้าที่เคยค้นเจอออนไลน์ |
| `glarmto_my_products` | `ProductCache` (max 5000) | สินค้าที่ผู้ใช้กรอกแคลอรีเองหลังสแกน |

## 4. Repository — `glarmto/data/repository/GlarmToRepository.kt`

constructor: `(dao, sessionManager, passwordIterations = 120_000)` (เทสต์ส่งรอบน้อยลงเพื่อให้เร็ว)

### ตัวช่วยช่วงเวลา
- `getDayRange(cal)` → (00:00:00.000, 23:59:59.999) ของวันนั้น
- `getMonthRange(cal)` → วันที่ 1 00:00 ถึงวันสุดท้าย 23:59:59.999

### Workout
| เมธอด | ทำอะไร |
|---|---|
| `getTodayWorkouts()`, `getWorkoutsForDay(ms)`, `getWorkoutsForRange(s,e)` | Flow ของเซตในช่วง |
| `getSmartSuggestion(name)` | เซตล่าสุดของท่านี้ (ใช้แนะนำน้ำหนัก) |
| `getWorkoutsBetweenRange(s,e)` | List ครั้งเดียว |
| `insertWorkout(w, awardXp=true)` | insert ด้วย `xpAwarded=0` → `awardXP(10)` → ถ้าได้ > 0 ค่อย `setWorkoutXp` |
| `deleteWorkout(id)` | อ่าน `xpAwarded` → ลบ → `revokeXP(ที่เคยได้)` |
| `copyWorkoutsFromPreviousDay(day, sessionId)` | คัดลอกทุกเซตของเมื่อวานมาวันนี้ (ไม่ได้ XP) |
| sessions | `insertWorkoutSession` (คืน id), `updateWorkoutSession`, `getWorkoutSessionsForDay/Range`, `getWorkoutsForSession`, `resumeOrCloseUnfinishedSessions` (คืนเซสชันค้างที่เริ่มไม่เกิน 12 ชม. ปิดที่เหลือ) |

### Nutrition / Water / Routine
`getTodayNutrition`, `getNutritionForDay/Range`, `insertNutrition` (ได้ 5 XP), `deleteNutrition` (หักคืน),
`copyNutritionFromPreviousDay`, `getWaterForDay`, `insertWater`, `deleteWater`, `getRoutines`, `insertRoutine`, `deleteRoutine`

### สถิติ
- `getPeriodTrainingStats(days)` → volume รวม และจำนวนเซต ของ `days` วันล่าสุด (รวมวันนี้)
- `getTrainingStreakDays()` → นับวันติดกันที่มีอย่างน้อย 1 เซต ย้อนจากวันนี้ (ถ้าวันนี้ยังไม่ซ้อมให้เริ่มนับจากเมื่อวาน) ดูย้อนหลังสูงสุด 400 วัน
  นับเฉพาะเซต ไม่นับอาหาร/น้ำ

### Export
- `exportUserDataJson()` → `GlarmToExport.toJson(...)`: username, user (เฉพาะเป้าแคลอรี/มาโคร/น้ำ), workouts, nutrition, water
- `exportUserDataCsv()` → CSV คอลัมน์ `type,id,username,dateInMillis,extras` (extras คั่นด้วย `;`)
- ไม่รวม sessions, routines, xp/level และ**ไม่มีฟังก์ชัน import**

### บัญชีผู้ใช้
- `register(user, pass)`: ถ้ามีชื่อนี้แล้ว → false; ไม่งั้น insert พร้อม hash แล้วล็อกอินให้ทันที (`setProfileSetup(false)`)
- `login(user, pass)` รับรหัส 3 รูปแบบ:
  1. hash ปกติ → verify; ถ้า hash ใช้รอบน้อยกว่าปัจจุบันจะ hash ใหม่ให้
  2. รหัสว่าง (บัญชีจากก่อนมีระบบรหัส) → รหัสแรกที่ไม่ว่างที่ใช้ล็อกอินจะกลายเป็นรหัสของบัญชี
  3. plaintext (เวอร์ชันเก่า) → เทียบแบบ constant-time แล้วเปลี่ยนเป็น hash
  สำเร็จแล้ว `sessionManager.loginUser` + คัดลอก `profileSetup` จาก DB ไป prefs
- `saveOnboardingProfile(age, isMale, weight, height, dailyGoal, goal, workoutDays)` — ใช้ในหน้า Onboarding แก้เฉพาะคอลัมน์เหล่านี้ + ตั้ง profileSetup (ไม่แตะรหัสผ่าน)
- `saveProfileSettings(...)` — ฟอร์มหน้า Profile แก้เฉพาะคอลัมน์ในฟอร์ม และคำนวณ `dailyGoal` ใหม่เฉพาะเมื่อค่าที่ใช้คิด TDEE เปลี่ยน
- `updateDailyGoal(kcal)` — แก้เป้าแคลอรีคอลัมน์เดียว
- `getUserFlow()`, `updateUser(user)` (แทนทั้งแถว + sync ธง profileSetup — **ไม่มีใครเรียกแล้ว** อย่าใช้กับโค้ดใหม่), `logout()`, `getCurrentUser()`, `isProfileSetup()`

### ระบบ XP
ค่าคงที่: `XP_PER_SET = 10`, `XP_PER_MEAL = 5`, `DAILY_XP_CAP = 300`

`awardXP(amount)` (ล็อกด้วย `Mutex` กันกดรัวแล้ว XP หาย):
1. อ่าน user
2. ถ้า `lastXPDate` < 00:00 วันนี้ → ถือว่า XP วันนี้ = 0
3. ให้ได้ไม่เกินเพดานที่เหลือของวัน (300 − ที่ได้แล้ว)
4. อัปเดต `xp`, `level = LevelMath.levelForXp(xp)`, `dailyXPEarned`, `lastXPDate = วันนี้` ผ่าน DAO `updateXp` (ไม่แตะคอลัมน์อื่น)
5. คืนจำนวน XP ที่ให้จริง

`revokeXP(amount, earnedOnDay)`: ลด xp (ไม่ต่ำกว่า 0) คำนวณ level ใหม่ และลด `dailyXPEarned` เฉพาะเมื่อ `lastXPDate` เป็นวันนี้ **และ** แถวที่ลบได้ XP มาวันนี้ (`earnedOnDay` = วันนี้; null = ไม่เช็กวัน ใช้ในเทสต์เก่า)
ตอนเพิ่มแถว repository บันทึก XP ที่ได้พร้อมวัน (`setWorkoutXpEarned` / `setNutritionXpEarned`)

สูตร level อยู่ใน [06-domain-logic.md](06-domain-logic.md#levelmath)
