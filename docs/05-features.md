# 05 · ฟีเจอร์ทั้งหมด ทีละหน้าจอ

แต่ละหัวข้อบอก: ผู้ใช้เห็น/ทำอะไร → ไฟล์ที่เกี่ยวข้อง → ข้อมูลไหลอย่างไร → กฎและข้อจำกัด
> path ย่อ `glarmto/` = `GlarmTo/app/src/main/java/com/example/glarmto/`

---

## 1. Welcome / สมัคร / ล็อกอิน

**ไฟล์:** `ui/login/WelcomeScreen.kt`, `ui/login/RegisterScreen.kt`, `ui/login/LoginScreen.kt`,
`data/repository/GlarmToRepository.kt` (`register`, `login`), `data/util/PasswordHasher.kt`, `data/preferences/SessionManager.kt`

- **Welcome:** ชื่อแอป สโลแกน ปุ่ม Log in / Create account และปุ่มสลับภาษา (มุมขวาบน)
- **Register:** username, password, confirm password
  - ต้องกรอกครบ และ password ต้องตรงกับ confirm (ไม่มีกฎความยาว/ความซับซ้อน)
  - `repository.register()` → ถ้าชื่อซ้ำขึ้น "username taken"; สำเร็จแล้วล็อกอินให้ทันทีและไปหน้า Onboarding
- **Login:** username + password → `repository.login()` ขณะตรวจจะแสดงวงหมุน (hash 120,000 รอบใช้เวลาพอสมควร)
  - หน้านี้ไม่มีปุ่มย้อนกลับบนแถบบน (ใช้ปุ่ม back ของระบบ)
- ข้อความ error มาจาก `R.string.err_*`

## 2. Onboarding (ตั้งโปรไฟล์ครั้งแรก)

**ไฟล์:** `ui/onboarding/OnboardingScreen.kt`, `data/util/HealthCalculator.kt`

- กรอก: เพศ (ชิป), อายุ, น้ำหนัก, ส่วนสูง, เป้าหมาย (Cut/Maintain/Bulk), วันซ้อมต่อสัปดาห์ (slider 0–7)
- ทุกช่องตัวเลขต้อง > 0 ไม่งั้นขึ้นข้อความ error
- คำนวณ `dailyGoal = HealthCalculator.calculateTdee(...)` แล้วบันทึกผ่าน `repository.saveOnboardingProfile(...)` (แก้เฉพาะคอลัมน์โปรไฟล์ + `profileSetup = 1`)
- เสร็จแล้วไป Dashboard
- เดิมเคยสร้าง `UserEntity` ใหม่ทั้งแถวจนรหัสผ่านถูกล้าง แก้แล้ว ดู [10-review-findings.md](10-review-findings.md) ข้อ C1

## 3. Dashboard (แท็บ Home)

**ไฟล์:** `ui/dashboard/DashboardScreen.kt`, `ui/dashboard/DashboardViewModel.kt`,
`ui/workout/RecoveryViewModel.kt`, `ui/workout/RecoveryScreen.kt` (`RecoveryBarItem`),
`data/util/InstagramShareHelper.kt`, `data/util/GlarmToExport.kt`, `data/util/LevelMath.kt`

ส่วนต่างๆ จากบนลงล่าง:

| ส่วน | ข้อมูลมาจาก | หมายเหตุ |
|---|---|---|
| "Hello, ชื่อ" + ป้าย Lvl + แถบ XP | `vm.user` (`level`, `xp`) + `repository.getTotalXPThreshold/getXPRequiredForNextLevel` | แถบ = (xp − เกณฑ์ของเลเวลนี้) / XP ที่ต้องใช้ขึ้นเลเวลถัดไป |
| ไอคอนประวัติ | เมนู Daily / Monthly → `history?mode=...` | |
| ปุ่ม TH/EN | `LanguageToggleButton` | |
| ไอคอนธีม | เมนู 5 ธีม → `themeManager.setTheme` | ชื่อธีมไม่ได้แปล |
| ไอคอน Logout | `onLogout` ใน MainActivity | |
| ปุ่ม Share to IG Story | dialog เลือกสิ่งที่จะแสดง → `vm.shareToInstagramStory` | แคลอรีบนการ์ด = `CalorieBurnModel` รวมทุกเซสชันวันนี้ |
| ปุ่ม Export JSON | `vm.shareExportJson()` → share sheet เป็นข้อความ | มีฟังก์ชัน CSV ใน VM แต่ไม่มีปุ่ม |
| Training insights | `trainingStreakDays`, `periodTrainingStats` (ชิป 7/30 วัน) | ข้อความ "Volume: … · Sets: …" ยังเป็นอังกฤษตายตัว |
| Heatmap | `heatmapData` 91 ค่า (จำนวนเซตต่อวัน เก่าสุด→วันนี้) วาด 13 คอลัมน์ × 7 แถว | ยิ่งมีเซตมาก สียิ่งเข้ม (0, 1–2, 3–5, 6–9, 10+) |
| Water today | `todayWaterMl` / `waterGoalMl` | |
| Workout Summary | จำนวนเซตและ volume ของวันนี้ | |
| Nutrition Summary | kcal ที่กิน / เหลือ / เป้า | |
| Weekly Volume Progress | `weeklyVolume` 7 วัน แท่งสูงตามสัดส่วน, แท่งสูงสุดเป็นสีหลัก | ป้ายวันเป็นชื่อย่อวัน (ตามภาษาแอป) |
| Muscle Recovery (กดเพื่อกาง) | `RecoveryViewModel` | ดูหัวข้อ 4 |

ปุ่ม Export JSON และ Export CSV อยู่คู่กัน (กราฟเรดาร์สมดุลกล้ามเนื้อถูกถอดออกเพราะไม่เคยวาด; `MuscleBalance` ยังเก็บไว้)

## 4. Muscle Recovery (ในการ์ดบน Dashboard)

**ไฟล์:** `ui/workout/RecoveryViewModel.kt`, `ui/workout/RecoveryScreen.kt`, `data/util/RecoveryCalculator.kt`

- เมื่อกางการ์ด (และทุกครั้งที่กลับเข้าหน้าจอขณะกางอยู่) → `fetchAndCalculateRecovery()`
- ดึงเซต 72 ชม. ล่าสุด → `RecoveryCalculator.calculate` ได้ % ฟื้นตัวของ 6 กลุ่ม (Chest, Back, Legs, Shoulders, Arms, Core)
- แถบสี: เขียว ≥ 80%, ส้ม ≥ 40%, แดง < 40%; ต่ำกว่า 30% มีคำเตือน "ต้องพักก่อนเล่นหนัก"
- คำแนะนำ: มีกลุ่มที่ < 50% → บอกให้พักกลุ่มนั้นและแนะนำกลุ่มที่ > 90% (สุ่มหนึ่งกลุ่ม), ไม่มีกลุ่มที่ฟื้น → แนะนำวันพัก, ไม่มีกลุ่มล้า → "ฟื้นตัวเต็มที่"
- จัดท่าเข้ากล้ามเนื้อด้วย `ExerciseLibrary.classify` (ชื่อตรงก่อน ไม่งั้นเดาจากคีย์เวิร์ด) ท่าที่เดาไม่ได้จะไม่ถูกนับ

## 5. Workout (แท็บ Workout) — ไฟล์ใหญ่ที่สุด

**ไฟล์:** `ui/workout/WorkoutScreen.kt`, `ui/workout/WorkoutViewModel.kt`, `ui/workout/AiWorkoutGeneratorSheet.kt`,
`ui/workout/AiPoseTrackerScreen.kt`, `data/util/WorkoutGenerator.kt`, `data/util/CalorieBurnModel.kt`, `data/util/ExercisePresets.kt`

### 5.1 สถานะ "ยังไม่เริ่ม"
- หัวข้อ "Ready to crush it", การ์ดสรุปแคลอรีวันนี้ (เป้า/กินแล้ว/เหลือ)
- ปุ่ม **Start** → `vm.startWorkout()`: insert แถว `workout_sessions` (start = ตอนนี้, date = วันที่เลือก) แล้วเริ่ม stopwatch
- ถ้ามีเซสชันที่ยังไม่จบค้างอยู่ (แอปถูกปิดระหว่างซ้อม) และเริ่มไม่เกิน 12 ชม. หน้า Workout จะกลับมาอยู่ในเซสชันนั้นเอง; เก่ากว่านั้นถูกปิดให้อัตโนมัติ
- ปุ่ม **AI Workout** → เปิด `AiWorkoutGeneratorSheet` (ทำงานออฟไลน์ ไม่ต้องมีเน็ต)
- ปุ่ม **AI Form Tracker (camera)** → เปิด `AiPoseTrackerScreen` แทนทั้งหน้า เลือกท่าได้ 5 ท่า (`PoseExercise`) นับครั้งด้วย `RepCounter`
- ส่วนล่างแสดง "Logged sessions" ของวันที่เลือก (การ์ดกางได้: ชื่อ, จำนวนเซต, เวลา, ดาว, โน้ต, รายการเซต, ปุ่มลบ) และ "Uncategorized sets" (เซตที่ไม่อยู่ในเซสชันใดของวันนั้น)

### 5.2 เลือกวัน
- ไอคอนปฏิทิน → DatePicker → `vm.setSelectedDateFromMaterialPicker` (แปลง UTC ของ picker เป็น 00:00 ท้องถิ่น)
- ถ้าไม่ใช่วันนี้ มีปุ่ม "Go to today"
- **บันทึก/ลบได้เฉพาะวันนี้และย้อนหลัง 7 วัน** (`isWorkoutDateValid` → `CalendarDayUtils.isEditableDay`) วันอื่นขึ้นการ์ดแดงว่าวันนั้นล็อกแล้ว ปฏิทินเลือกวันอนาคตไม่ได้

### 5.3 ระหว่างเซสชัน
- การ์ดบนสุดแสดง stopwatch `⏱ mm:ss` (นับจาก `startTime` จริง จึงไม่คลาดเมื่อ coroutine สะดุด) และปุ่ม **Finish**
- ฟอร์มบันทึกเซต (แสดงเมื่อ `isWorkingOut && วันที่ถูกต้อง`):
  - ชื่อท่า + dropdown autocomplete 5 รายการจาก `ExercisePresets.allExercises`
  - เมื่อพิมพ์ชื่อท่า → `vm.fetchSmartSuggestion` ดูเซตล่าสุดของท่านั้น แล้วแนะนำตาม RPE ล่าสุด:
    RPE 1–7 → เพิ่ม 2.5 กก., 8–9 → น้ำหนักเดิม +1 ครั้ง, 10 → คงหรือลด 2.5 กก., ไม่มี RPE → "ทำให้ได้มากกว่าครั้งก่อน"
  - น้ำหนัก, ครั้ง, RPE (ตัวเลข 1–10 ไม่บังคับ)
  - แสดง 1RM โดยประมาณสด (Epley: `w × (1 + 0.0333 × reps)`, ถ้า reps = 1 ใช้ w)
  - **Add set** → `vm.addWorkout` (ผูก `sessionId` ปัจจุบัน) + สั่น + เริ่มนาฬิกาพักตาม `defaultRestSeconds` แล้วล้างน้ำหนัก/ครั้ง (เก็บชื่อท่าไว้)
  - **Copy last** → เติมฟอร์มจากเซตล่าสุดในรายการ
  - **Copy all sets from yesterday** → `repository.copyWorkoutsFromPreviousDay` (ไม่ได้ XP)
- ไมโครโฟน → ดูหัวข้อ 5.5
- ปุ่ม Load routine / Next (แสดงเมื่อผู้ใช้มี routine อย่างน้อย 1 อัน หรือมีคิวจาก AI Workout ค้างอยู่) → เลือก routine แล้วเติมชื่อท่าแรก ส่วนที่เหลือเข้าคิว `routineQueue` กดอีกครั้งเพื่อเลื่อนไปท่าถัดไป
- รายการ "Current session sets" แสดงเฉพาะเซตของเซสชันนี้ พร้อม 1RM และ RPE

### 5.4 นาฬิกาพัก + Picture-in-Picture
- state อยู่ใน `WorkoutViewModel` (`restTimeSeconds`, `initialRestTime`, `isTimerRunning`) นับถอยหลังจาก "เวลาจบ" ตามนาฬิกาจริง จึงอยู่รอดเมื่อสลับแท็บ/เปิด Pose tracker
- การ์ด Resting: progress bar, ปุ่ม −30s (`cutRestTime`, เหลืออย่างน้อย 1 วินาที), +30s (`addRestTime`), Skip (`stopRestTimer`)
- ถ้ากด Home ระหว่างนาฬิกาเดิน → `MainActivity.onUserLeaveHint` → `enterPictureInPictureMode` (อัตราส่วน 3:2, Android 8+)
- ในโหมด PiP หน้าจอวาดแค่ไอคอนนาฬิกา + เวลาที่เหลือตัวใหญ่

### 5.5 บันทึกด้วยเสียง
- เช็กเน็ต → เปิด `RecognizerIntent.ACTION_RECOGNIZE_SPEECH` ด้วยภาษาเดียวกับแอป
- ผลลัพธ์ผ่าน `parseVoiceCommand(text)` (หัวไฟล์ `WorkoutScreen.kt`):
  1. ดึงตัวเลขทั้งหมด ดูคำหน่วยที่ตามหลัง: น้ำหนัก (`kg, kilo, กิโล, โล, ปอนด์, lbs`), ครั้ง (`reps, rep, ครั้ง, ที, sets, เซต`)
  2. มีตัวเลขเดียว → เป็นจำนวนครั้ง น้ำหนัก 0 (bodyweight); ถ้าเป็นหน่วยน้ำหนักชัดเจน → reps = 1
  3. มีหลายตัวแต่ไม่มีหน่วย → ตัวที่มากกว่าเป็นน้ำหนัก
  4. ตัดตัวเลข/หน่วย/คำเชื่อม (`for, with, ทำ, เล่น, น้ำหนัก`) ที่เหลือคือชื่อท่า แล้วจับคู่กับ `ExercisePresets` (ตรงทั้งคำ / มีอยู่ในกัน) ไม่เจอก็ใช้คำที่พูดแบบตัวแรกพิมพ์ใหญ่
  5. คืน `Triple(ชื่อท่า, น้ำหนัก, ครั้ง)` หรือ null
- ถ้าแกะได้ → **บันทึกเซตทันที** + เริ่มนาฬิกาพัก; แกะไม่ได้ → ใส่ข้อความที่พูดลงช่องชื่อท่า

### 5.6 จบเซสชัน
- Finish → dialog สรุป: แคลอรีที่เผาผลาญโดยประมาณจาก `CalorieBurnModel` (เพศ อายุ ส่วนสูง น้ำหนัก นาที), ชื่อเซสชัน, โน้ต, ดาวความเหนื่อยและความพอใจ (1–5 ค่าเริ่ม 3)
- Save & Finish → `vm.endWorkout(...)` อัปเดตแถว session (end, duration, ชื่อ, โน้ต, ดาว) → ล้าง state → confetti 2 วินาที
- ชื่อว่าง → ตั้งเป็น "dd MMM Workout"

### 5.7 AI Workout Generator
**ไฟล์:** `ui/workout/AiWorkoutGeneratorSheet.kt`, `data/util/WorkoutGenerator.kt`, `WorkoutViewModel.getAiGeneratorContext()`
- ผู้ใช้เลือก: เวลา 10–120 นาที (slider ทีละ 10), อุปกรณ์ (ไม่เลือก = ทั้งหมด), กล้ามเนื้อเป้าหมาย (ไม่เลือก = ทั้งตัว)
- กด Generate → `fetchContext()` ดึงประวัติ 90 วัน สร้าง `AiGeneratorContext` (ความฟื้นตัว, จำนวนเซตต่อกลุ่มใน 7 วัน, สถิติรายท่า, วินาทีต่อเซตจริง, เซตต่อท่าจริง) → `WorkoutGenerator.generateWorkout`
- แสดงตัวอย่าง: ชื่อแผน, นาที/จำนวนท่า, คำเตือน (กล้ามที่เลือกแต่ยังล้า), insight, รายการท่า `เซต × ช่วงครั้ง @ น้ำหนักแนะนำ` + โน้ต
- Regenerate หรือ Start workout → สร้างคิวที่มีชื่อท่าซ้ำตามจำนวนเซต, เริ่มเซสชัน, เติมท่าแรก
- อัลกอริทึมละเอียดอยู่ใน [06-domain-logic.md](06-domain-logic.md#workoutgenerator)

### 5.8 AI Form Tracker (กล้องเช็กท่า)
ดู [07-ml-camera-barcode.md](07-ml-camera-barcode.md#pose-tracker)

## 6. Nutrition (แท็บ Nutrition)

**ไฟล์:** `ui/nutrition/NutritionScreen.kt`, `ui/nutrition/NutritionViewModel.kt`, `ui/nutrition/AnimatedWaterGlass.kt`,
`ui/camera/CameraScannerScreen.kt`, `data/util/CalendarDayUtils.kt`, `data/util/HealthCalculator.kt`

- หัวข้อ "Nutrition on <วัน>" + ปฏิทิน (เลือกได้เฉพาะวันที่อยู่ในช่วงแก้ไขได้)
- **ช่วงที่แก้ไขได้ = วันนี้และย้อนหลัง 7 วัน** (`CalendarDayUtils.isEditableDay`) เหมือนหน้า Workout; ปฏิทินเลือกวันเก่าได้ (ดูอย่างเดียว) แต่วันอนาคตไม่ได้
  ดูอาหารของวันที่ผ่านมาแล้วต้องไปหน้า History ถ้าวันที่เลือกหลุดช่วงนี้ (เช่นเปิดค้างไว้หลายวัน) ฟอร์มจะถูกแทนด้วยการ์ดแดง "แก้ย้อนหลังไม่ได้"
- เป้าแคลอรี: กดดินสอเพื่อแก้ตัวเลขเอง → `vm.updateDailyGoal` (บันทึกโปรไฟล์จะคำนวณใหม่ทับค่านี้เฉพาะเมื่อแก้ อายุ/เพศ/น้ำหนัก/ส่วนสูง/วันซ้อม/เป้าหมาย)
- Copy yesterday → คัดลอกอาหารของวันก่อนวันที่เลือก (ไม่ได้ XP)
- การ์ด progress: กินแล้ว/เหลือ, มาโครที่กินไปแล้ว (ถ้ามี) และมาโครเป้าหมายเป็นกรัม (คำนวณจาก % ในโปรไฟล์)
- การ์ดน้ำ: แก้วน้ำแอนิเมชัน, ยอดรวม/เป้า, ปุ่ม +250 / +500 มล., รายการแต่ละแก้ว (ลบได้)
- ฟอร์มเพิ่มอาหาร: ชื่อ (ว่าง = "Quick add"), kcal (> 0), โปรตีน/คาร์บ/ไขมัน กรัม (ไม่บังคับ) → `vm.addNutrition` (ได้ 5 XP)
- **Scan barcode** / **Scan label** → `CameraScannerScreen` แทนทั้งหน้า (ดู 07)
  - ได้ผลที่มีแคลอรี → เติมชื่อ+kcal ในฟอร์ม (ถ้าเป็นค่าต่อ 100 ก. ชื่อจะต่อท้ายด้วย "(per 100 g)")
  - รู้แค่ชื่อ หรือเลือก "Enter manually" → จำบาร์โค้ดไว้ใน `barcodeToRemember` เมื่อผู้ใช้กด Add จะ `productLookup.remember(barcode, ...)` ครั้งหน้าสแกนจะเจอเลย
- รายการอาหารของวัน (ลบได้ถ้าอยู่ในช่วงแก้ไขได้)
- สแกนแล้วเติมโปรตีน/คาร์บ/ไขมันให้ด้วย และบันทึกลงรายการ; แต่ละรายการแสดงมาโครของตัวเอง

## 7. Routines (แท็บ Routines)

**ไฟล์:** `ui/routines/RoutinesScreen.kt`, `ui/routines/RoutineViewModel.kt`
- รายการ routine (ชื่อ + ท่าเรียงลำดับ) ปุ่มลบ
- FAB + → dialog 2 ขั้น: (1) ตั้งชื่อ (2) ค้นและแตะเพิ่มท่าจาก `ExercisePresets` (แสดงทีละ 5) ลบออกได้ → Save
- แก้ไข routine เดิมไม่ได้ (ต้องลบแล้วสร้างใหม่) และเพิ่มท่าที่ไม่อยู่ใน preset ไม่ได้
- ใช้งานจริงที่หน้า Workout (ปุ่ม Load routine)

## 8. History (เข้าจากไอคอนบน Dashboard)

**ไฟล์:** `ui/history/HistoryScreen.kt`, `ui/history/HistoryViewModel.kt`
- โหมด daily/monthly มาจาก argument ของ route; ปฏิทินบนแถบบนเลือกวัน (โหมดเดือนใช้เดือนของวันที่เลือก)
- แสดงเซสชัน (กางดูรายละเอียดได้), เซตนอกเซสชัน, และอาหาร; โหมดเดือนจัดกลุ่มตามวัน (ใหม่ → เก่า)
- **ลบเซตได้เฉพาะวันนี้และย้อนหลัง 7 วัน** (กติกาเดียวกับหน้าอื่น เซตเก่ากว่านั้นไม่มีปุ่มลบ) อาหารลบไม่ได้ในหน้านี้
- ไม่แสดงน้ำดื่ม

## 9. Profile & Calculators (แท็บที่ 5, route `calculator`)

**ไฟล์:** `ui/calculator/CalculatorScreen.kt`, `ui/calculator/CalculatorViewModel.kt`, `data/util/PlateCalculator.kt`, `data/util/HealthCalculator.kt`

แท็บย่อย 3 แท็บ:

1. **My Profile**
   - การ์ด Level: เลข level, แถบ XP, XP วันนี้ /300, XP รวม
   - ข้อมูล: username, อายุ, เพศ, น้ำหนัก, ส่วนสูง, เป้าหมาย, วันซ้อม, เวลาพัก, BMI + หมวด (< 18.5, < 25, < 30, ≥ 30), รูป avatar ตามเพศ
   - เป้าแคลอรี, มาโคร (กรัม + %), เป้าน้ำ
   - Edit profile → ฟอร์มแก้ทั้งหมด (รวม % มาโคร และเป้าน้ำ 500–10,000 มล.) → `vm.updateProfile` → `repository.saveProfileSettings` (แก้เฉพาะคอลัมน์ในฟอร์ม; คำนวณ TDEE ใหม่เมื่อค่าที่ใช้คิด TDEE เปลี่ยนเท่านั้น)
2. **1RM Calculator** — Epley เหมือนหน้า Workout
3. **Plate Load** — น้ำหนักบาร์ (ค่าเริ่ม 20), น้ำหนักรวมเป้าหมาย (100), รายการแผ่น (`25,20,15,10,5,2.5,1.25`) → `PlateCalculator.computeLoad`
   แสดง "ต่อข้าง X กก.: แผ่น..." หรือเตือนถ้าเหลือเศษเกิน 0.25 กก.

## 10. ภาษาและธีม
- ปุ่ม TH/EN อยู่หน้า Welcome และ Dashboard เปลี่ยนทันทีทั้งแอปโดยไม่ restart
- ธีม 5 แบบเลือกจาก Dashboard; Aura มีพื้นหลังเคลื่อนไหว
- รายละเอียด: [08-i18n-and-theme.md](08-i18n-and-theme.md)

## 11. App Widget

**ไฟล์:** `ui/widget/GlarmToWidget.kt`, `ui/widget/GlarmToWidgetReceiver.kt`, `res/xml/glarmto_widget_info.xml`, `res/layout/glarmto_widget_initial.xml`
- Widget บนหน้าโฮม แสดงของวันนี้: จำนวนเซต + streak, kcal ที่กิน/เป้า, น้ำ/เป้า (ไม่มีคนล็อกอิน = ข้อความทักทาย) ตามภาษาที่เลือกในแอป แตะแล้วเปิดแอป
- อัปเดตเมื่อออกจากแอป (`MainActivity.onStop` → `updateAll`) และระบบอัปเดตทุก 1 ชม. ข้อมูลจาก `GlarmToRepository.getTodaySummary()`

## ตารางสรุป: ฟีเจอร์ → ไฟล์หลัก

| ฟีเจอร์ | UI | ตรรกะ/ข้อมูล |
|---|---|---|
| สมัคร/ล็อกอิน | `ui/login/*` | `GlarmToRepository.register/login`, `PasswordHasher`, `SessionManager` |
| ตั้งโปรไฟล์/TDEE | `ui/onboarding/OnboardingScreen`, `ui/calculator/CalculatorScreen` | `HealthCalculator`, `CalculatorViewModel` |
| XP/Level | Dashboard, Profile | `GlarmToRepository.awardXP/revokeXP`, `LevelMath` |
| Streak/Heatmap/กราฟ | `DashboardScreen` | `DashboardViewModel`, `GlarmToRepository.getTrainingStreakDays` |
| เซสชันการซ้อม | `WorkoutScreen` | `WorkoutViewModel`, ตาราง `workout_sessions` |
| บันทึกเซต | `WorkoutScreen` | `WorkoutViewModel.addWorkout`, ตาราง `workout_log` |
| แนะนำน้ำหนักจาก RPE | `WorkoutScreen` | `WorkoutViewModel.fetchSmartSuggestion` |
| บันทึกด้วยเสียง | `WorkoutScreen` | `parseVoiceCommand` |
| นาฬิกาพัก/PiP | `WorkoutScreen`, `MainActivity` | `WorkoutViewModel` (rest timer) |
| แคลอรีที่เผาผลาญ | `WorkoutScreen` (dialog Finish) | `CalorieBurnModel`, `ml/train_calorie_model.py` |
| AI Workout | `AiWorkoutGeneratorSheet` | `WorkoutGenerator`, `WorkoutViewModel.getAiGeneratorContext`, `RecoveryCalculator` |
| กล้องเช็กท่า | `AiPoseTrackerScreen` | `PoseAngleMath`, `CameraSession` |
| Muscle Recovery | `DashboardScreen` + `RecoveryBarItem` | `RecoveryViewModel`, `RecoveryCalculator` |
| อาหาร/น้ำ | `NutritionScreen`, `AnimatedWaterGlass` | `NutritionViewModel`, `CalendarDayUtils` |
| สแกนบาร์โค้ด | `CameraScannerScreen` | `ProductLookup`, `BarcodeNormalizer`, `BarcodeScanGate`, `ProductCache`, `ProductDataset`, `OpenFoodFactsApi`, `assets/thai_products.tsv` |
| สแกนฉลาก | `CameraScannerScreen` | `NutritionOcrParser` |
| Routines | `RoutinesScreen` | `RoutineViewModel`, ตาราง `routine_log` |
| ประวัติ | `HistoryScreen` | `HistoryViewModel` |
| 1RM / Plate | `CalculatorScreen` | `PlateCalculator` |
| แชร์ IG | `DashboardScreen` | `InstagramShareHelper`, FileProvider |
| Export | `DashboardScreen` | `GlarmToExport` |
| ภาษา | `LanguageToggleButton`, `LanguageProvider` | `LanguageManager`, `AppTexts` |
| ธีม | `DashboardScreen` เมนู, `ui/theme/*` | `ThemeManager` |
| Widget | `ui/widget/*` | – |
