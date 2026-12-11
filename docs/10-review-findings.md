# 10 · ผลรีวิวโค้ด (ปัญหาที่พบ)

เอกสารนี้**ชี้ปัญหาอย่างเดียว ยังไม่ได้แก้โค้ด** (ตามที่ตกลงกัน) เรียงจากร้ายแรงมากไปน้อย
แต่ละข้อมีที่อยู่ในโค้ด อาการ และแนวทางแก้ที่แนะนำ

> path ย่อ `glarmto/` = `GlarmTo/app/src/main/java/com/example/glarmto/` เลขบรรทัดอ้างอิงจาก commit dc54072

ระดับ:
- 🔴 **Critical** — ความปลอดภัย/ข้อมูลเสีย ควรแก้ก่อนปล่อยเวอร์ชันถัดไป
- 🟠 **High** — บั๊กที่ผู้ใช้เจอแน่ๆ หรือฟีเจอร์ใช้ไม่ได้ในบางกรณี
- 🟡 **Medium** — ผลลัพธ์ผิดเพี้ยน/ไม่สอดคล้อง
- ⚪ **Low** — คุณภาพโค้ด, โค้ดที่ไม่ได้ใช้, ความไม่เรียบร้อย

สถานะ "ยืนยันแล้ว" = อ่านโค้ดแล้วเห็นชัด, "ควรทดสอบบนเครื่อง" = น่าจะเป็นแต่ยังไม่ได้รันจริง

---

## 🔴 Critical

### C1. Onboarding ล้างรหัสผ่าน → ใครก็ล็อกอินบัญชีนั้นได้ ✅ แก้แล้ว

> **แก้แล้ว:** หน้า Onboarding เปลี่ยนไปเรียก `GlarmToRepository.saveOnboardingProfile(...)`
> ซึ่งใช้ DAO `saveOnboardingProfile` (`UPDATE user_log SET age, isMale, weight, height, dailyGoal, goal, workoutDays, profileSetup = 1`)
> แก้เฉพาะคอลัมน์โปรไฟล์ รหัสผ่าน/XP/ค่าอื่นไม่ถูกแตะ มีเทสต์ `OnboardingProfileTest` (4) และ `OnboardingProfileRoomTest` (2 รันกับ SQL จริง)
> **บัญชีเก่าที่รหัสว่างอยู่แล้ว:** `login` ไม่ยอมรับรหัสว่าง และรหัสแรกที่ล็อกอินสำเร็จจะถูกเก็บเป็นรหัสของบัญชี (hash) ทันที จากนั้นเปลี่ยนได้ที่โปรไฟล์ > บัญชี (ทำได้เท่านี้แบบออฟไลน์ เพราะแอปไม่มีทางรู้ว่าใครเป็นเจ้าของบัญชีนั้น)

รายละเอียดเดิมของปัญหา:
- **ที่:** `ui/onboarding/OnboardingScreen.kt` บรรทัด 146–157
- **อาการ:** หลังสมัคร แอปพาไปหน้า Onboarding ซึ่งสร้าง `UserEntity(username, age, ...)` **ใหม่ทั้งก้อน** แล้วเรียก `repository.updateUser(user)`
  (Room `@Update` แทนทุกคอลัมน์) ฟิลด์ที่ไม่ได้ใส่จึงกลับเป็นค่า default:
  `password = ""`, `createdAt = ตอนนี้`, `xp`, `level`, มาโคร, เป้าน้ำ, `defaultRestSeconds` ฯลฯ
- **ผลร้าย:** `GlarmToRepository.login` ถือว่าบัญชีที่รหัสว่างคือ "บัญชีเก่าก่อนมีระบบรหัส" และ**รับรหัสอะไรก็ได้ที่ไม่ว่าง**แล้วตั้งเป็นรหัสใหม่
  ⇒ ทุกบัญชีที่สมัครผ่านแอปเวอร์ชันนี้ ใครก็ล็อกอินได้ (และยึดบัญชีโดยตั้งรหัสใหม่) เจ้าของตัวจริงจะล็อกอินไม่ได้อีก
- **ไม่มีเทสต์ครอบ** (`PasswordAuthTest` ทดสอบแค่ repository)
- **แนวทางแก้:**
  1. อ่าน user ปัจจุบันแล้ว `user.copy(age = ..., ..., profileSetup = true)` ก่อน `updateUser` หรือ
  2. เพิ่ม DAO `@Query("UPDATE user_log SET age=..., ... WHERE username=:u")` ที่แก้เฉพาะคอลัมน์โปรไฟล์ (ปลอดภัยกว่า)
  3. เพิ่มเทสต์: register → บันทึก onboarding → login ด้วยรหัสผิดต้องไม่ผ่าน
  4. คิดเรื่องผู้ใช้ที่โดนไปแล้ว: บัญชีที่ `password = ""` และ `createdAt` ใหม่กว่าวันที่ปล่อย migration 11→12 ไม่ใช่บัญชีเก่าจริง อาจบังคับตั้งรหัสใหม่แทนการรับรหัสอะไรก็ได้

### C2. บัญชี `admin` จาก migration และบัญชีรหัสว่างถูกยึดได้ (ยืนยันแล้ว — โดยการออกแบบ)
- **ที่:** `data/local/AppDatabase.kt` (MIGRATION_1_2 ใส่ `admin`), `GlarmToRepository.login`
- คนแรกที่ล็อกอินชื่อ `admin` ด้วยรหัสใดก็ได้จะได้บัญชีนั้น (รวมข้อมูลเก่าที่ migrate มาเป็นของ admin)
- ความเสี่ยงต่ำเพราะเป็นแอปออฟไลน์ในเครื่องเดียว แต่ควรรู้ไว้ แนวทาง: ให้ตั้งรหัสใหม่ผ่านหน้าจอที่บอกชัดว่า "บัญชีนี้ยังไม่มีรหัส"

---

## 🟠 High

### H1. เซตแสดงซ้ำใน "Uncategorized sets" ✅ แก้แล้ว

> **แก้แล้ว:** ทั้งสองหน้าจอใช้ `SessionGrouping.unmatchedSessionIds(workoutsBySession.keys, sessions)` (`data/util/SessionGrouping.kt`)
> ซึ่งคำนวณจากรายการเซสชันโดยตรง เทสต์: `SessionGroupingTest` (4) ยังไม่ได้ดูบนเครื่องจริง

รายละเอียดเดิมของปัญหา:
- **ที่:** `ui/workout/WorkoutScreen.kt` 997–1173, `ui/history/HistoryScreen.kt` 52, 145, 219
- `matchedSessionIds.add(...)` อยู่**ใน lambda ของ `items { }`** ซึ่ง LazyColumn เรียกทีหลังตอนวาดแต่ละแถว
  แต่ `unmatchedIds = workoutsBySession.keys.filter { it !in matchedSessionIds }` ถูกคำนวณ**ตอนสร้าง DSL** ซึ่งตอนนั้น set ยังว่าง
  ⇒ ทุก sessionId ถูกถือว่า "ไม่ตรง" เซตของทุกเซสชันจะไปโผล่ซ้ำในการ์ด Uncategorized
- **แนวทางแก้:** คำนวณนอก LazyColumn: `val sessionIds = sessions.map { it.sessionId }.toSet()` แล้ว `unmatched = workouts.filter { it.sessionId !in sessionIds }`

### H2. คิว AI Workout เลื่อนท่าไม่ได้ถ้าผู้ใช้ไม่มี routine ✅ แก้แล้ว

> **แก้แล้ว:** ปุ่มแสดงเมื่อ `customRoutines.isNotEmpty() || routineQueue.isNotEmpty()` (ยังไม่มีเทสต์ UI และยังไม่ได้ลองบนเครื่อง)

รายละเอียดเดิมของปัญหา:
- **ที่:** `ui/workout/WorkoutScreen.kt` ~753
- ปุ่ม Load routine / Next ถูกแสดงภายใต้ `if (customRoutines.isNotEmpty())` แต่ AI Workout ก็ใช้ `routineQueue` เดียวกัน
  ผู้ใช้ใหม่ที่ไม่เคยสร้าง routine จะเห็นแค่ท่าแรกของแผน AI
- **แนวทางแก้:** แสดงปุ่ม Next เมื่อ `routineQueue.isNotEmpty()` แยกจากปุ่ม Load routine

### H3. เซสชันที่กำลังซ้อมหายง่าย ✅ แก้แล้ว

> **แก้แล้ว:**
> - เมื่อ `WorkoutViewModel` ถูกสร้าง (เช่นเปิดแอปใหม่หลังระบบฆ่า process) จะเรียก `repository.resumeOrCloseUnfinishedSessions()`
>   เซสชันล่าสุดที่ยังไม่จบและเริ่มไม่เกิน 12 ชม. (`RESUME_SESSION_WITHIN_MS`) จะกลับมาเป็นเซสชันที่กำลังซ้อม (stopwatch นับต่อจากเวลาเริ่มจริง)
>   ที่เหลือจะถูกปิดให้อัตโนมัติ: เวลาจบ = เซตสุดท้าย (หรือเวลาเริ่มถ้าไม่มี) ชื่อ default แบบเดียวกับตอนกด Finish
> - กด Start ระหว่างกำลังกู้เซสชันจะไม่สร้างเซสชันซ้อน
> - นาฬิกาพักย้ายไปอยู่ใน `WorkoutViewModel` (`startRestTimer`, `addRestTime`, `cutRestTime`, `stopRestTimer`) นับถอยหลังจากเวลาจบจริง จึงไม่รีเซ็ตเมื่อสลับแท็บ/เปิด Pose tracker และไม่คลาดเมื่อ coroutine สะดุด; กด Finish แล้วหยุดนาฬิกาด้วย
> - เซสชันบันทึกลงวันที่เริ่มเสมอ แม้ผู้ใช้จะเปลี่ยนไปดูวันอื่นระหว่างซ้อม (เดิมใช้วันที่กำลังดูอยู่ตอนกด Finish)
>
> เทสต์: `UnfinishedSessionTest` (5), `WorkoutSessionRestoreTest` (5) นาฬิกาพักเก็บเวลาจบไว้ใน SharedPreferences (`SessionManager.saveRestTimer`) จึงนับต่อได้แม้ระบบฆ่า process (เทสต์ `RestTimerPersistTest`) ยังไม่ได้ลองฆ่า process บนเครื่องจริง

รายละเอียดเดิมของปัญหา:
- เซสชันที่ active อยู่แค่ในหน่วยความจำของ `WorkoutViewModel` (`activeSessionId`, `startTime`)
  ถ้าระบบฆ่า process (พักนานแล้วเปิดแอปอื่น) แถว session ใน DB ค้างที่ `endTimeInMillis = null`, `durationSeconds = 0` ตลอดไป และหน้าจอกลับเป็น "ยังไม่เริ่ม"
- นาฬิกาพักเก็บใน `remember` ของ `WorkoutScreen` ⇒ สลับแท็บหรือเปิด Pose tracker (หน้าจอ `return` ก่อนถึง `remember`) แล้วนาฬิการีเซ็ต
- ใน `WorkoutViewModel` มี `setRestTimer`, `startRestTimer`, `stopRestTimer`, `addRestTime` อยู่แล้วแต่**ไม่มีใครเรียก**
- **แนวทางแก้:** ย้ายนาฬิกาพักไปใช้ชุดใน VM; ตอนเปิดหน้า Workout ให้หา session ล่าสุดที่ `endTimeInMillis IS NULL` แล้วกู้กลับ (หรือถามว่าจะจบ/ทำต่อ)

### H4. เวลาของเซตคือ 00:00 ไม่ใช่เวลาจริง ทำให้ Recovery/AI คลาด ✅ แก้แล้ว

> **แก้แล้ว:** เพิ่มคอลัมน์ `workout_log.loggedAtMillis` (DB version 14, `MIGRATION_13_14`)
> - เซตใหม่: บันทึกวันนี้ = เวลาตอนกด, บันทึกย้อนไปเมื่อวาน = เที่ยงวันของวันนั้น (`SetTime.loggedAtFor`); เซตที่คัดลอกมาก็ใช้กติกาเดียวกัน
> - แถวเก่า: migration ใส่เวลาเริ่มของเซสชันให้เซตที่อยู่ในเซสชัน ที่เหลือเป็น 0 (= ใช้วันเหมือนเดิม)
> - `RecoveryCalculator` และ `getAiGeneratorContext` ใช้ `performedAtMillis()` (เวลาจริง ถ้าไม่รู้ใช้วัน)
>
> เทสต์: `SetTimeTest` (5) + 2 กรณีใหม่ใน `DatabaseMigrationTest`

รายละเอียดเดิมของปัญหา:
- `WorkoutEntity.dateInMillis` = 00:00 ของวันที่เลือก
- `RecoveryCalculator` และ `WorkoutGenerator` ใช้ค่านี้เป็น "เวลาที่เล่น" ⇒ ซ้อมตอน 20:00 จะถูกคิดว่าผ่านไปแล้ว 20 ชม. ตั้งแต่บันทึก การ์ด Recovery จึงบอกว่าฟื้นตัวมากเกินจริง
- **แนวทางแก้:** เพิ่มคอลัมน์ `createdAtMillis` (migration 13→14) ใช้กับ recovery; หรือใช้ `startTimeInMillis` ของเซสชันที่เซตอยู่

---

## 🟡 Medium

### M1. กติกา XP ช่องโหว่: ลบของเก่าแล้วได้โควต้าวันนี้คืน ✅ แก้แล้ว

> **แก้แล้ว:** เซต/มื้ออาหารเก็บ `xpAwardedOn` (00:00 ของวันที่ได้ XP, DB version 15) ตอนลบ `revokeXP(amount, earnedOnDay)` หัก XP รวมเสมอ
> แต่คืนโควต้าวันนี้เฉพาะเมื่อ XP นั้นได้มา**วันนี้** แถวเก่าที่ไม่รู้วัน (0) ไม่คืนโควต้า (เทสต์ `XpDayAndMacrosTest`; ปรับ 2 กรณีใน `XpLedgerTest` ตามกติกาใหม่)

รายละเอียดเดิมของปัญหา:
- `revokeXP` ลด `dailyXPEarned` ถ้า `lastXPDate` เป็นวันนี้ ไม่ว่ารายการที่ลบจะเป็นของวันไหน
  ⇒ ลบเซตเมื่อวาน (ที่ได้ XP เมื่อวาน) ทำให้วันนี้ได้ XP เกิน 300
- แนวทาง: หักโควต้าวันนี้เฉพาะเมื่อรายการนั้นได้ XP วันนี้ (ต้องเก็บวันที่ได้ XP ต่อแถว หรือเทียบ `dateInMillis` กับวันนี้แบบคร่าวๆ)

### M2. กฎแก้ไขย้อนหลังไม่สอดคล้องกัน ✅ แก้แล้ว

> **แก้แล้ว (กติกาที่เจ้าของโปรเจกต์เลือก: ย้อนหลัง 7 วัน ห้ามล่วงหน้า):** ทุกหน้าใช้ `CalendarDayUtils.editableLocalRange` / `isEditableDay`
> = วันนี้และย้อนหลัง 7 วันตามปฏิทิน (8 วันรวมวันนี้) Workout และ Nutrition เพิ่ม/ลบ/คัดลอกได้ในช่วงนี้ History แสดงปุ่มลบเฉพาะเซตในช่วงนี้
> ปฏิทินทุกหน้าเลือกวันอนาคตไม่ได้ (`isNotFutureDay`) แต่เปิดดูวันเก่ากว่า 7 วันได้แบบอ่านอย่างเดียว ข้อความเตือนสองภาษาอัปเดตแล้ว
> ยังบังคับแค่ที่ UI (repository ไม่เช็ก) และยังไม่ได้ลองบนเครื่องจริง

รายละเอียดเดิมของปัญหา:
| หน้าจอ | เพิ่ม | ลบ |
|---|---|---|
| Workout | วันนี้ + เมื่อวาน | วันนี้ + เมื่อวาน |
| History | – | **ทุกวัน** |
| Nutrition | วันนี้ ถึง +7 วันข้างหน้า (**อดีตไม่ได้**) | ช่วงเดียวกัน |
- ควรตัดสินใจกติกาเดียว (เช่น "แก้ได้ย้อนหลัง N วัน") แล้วใส่ไว้ที่เดียวใน util
- ต้องถามเจ้าของโปรเจกต์: Nutrition บันทึกล่วงหน้า 7 วันได้แต่ย้อนหลังไม่ได้ เป็นความตั้งใจไหม (คนมักลืมบันทึกมื้อเย็นเมื่อวาน)

### M3. บันทึกทั้งแถว user จากสำเนาเก่า ทับ XP/เป้าที่เพิ่งเปลี่ยน ✅ แก้แล้ว

> **แก้แล้ว:** ไม่มีโค้ดในแอปเขียน user ทั้งแถวอีกแล้ว ทุกการบันทึกแก้เฉพาะคอลัมน์ของตัวเอง:
> - หน้า Profile → `repository.saveProfileSettings(...)` → DAO `updateProfileSettings`
> - แก้เป้าแคลอรีในหน้า Nutrition → `repository.updateDailyGoal(...)` → DAO `updateDailyGoal`
> - `awardXP` / `revokeXP` → DAO `updateXp` (xp, level, dailyXPEarned, lastXPDate)
> - เป้าแคลอรีคำนวณใหม่**เฉพาะเมื่อ**ค่าที่ใช้คิด TDEE เปลี่ยน (อายุ เพศ น้ำหนัก ส่วนสูง วันซ้อม เป้าหมาย) ถ้าแก้แค่เวลาพัก/มาโคร/น้ำ เป้าที่ตั้งเองจะยังอยู่
>
> เทสต์: `ProfileSettingsTest` (7) `GlarmToRepository.updateUser` ยังมีอยู่แต่ไม่มีใครเรียกแล้ว

รายละเอียดเดิมของปัญหา:
- `CalculatorViewModel.updateProfile` และ `NutritionViewModel.updateDailyGoal` ทำ `user.copy(...)` จาก StateFlow แล้ว `updateUser` ทั้งแถว
  ถ้าระหว่างนั้นมีการได้ XP (คนละ coroutine) ค่า XP ใหม่จะถูกทับด้วยค่าเก่า (โอกาสน้อยแต่เป็นไปได้)
- บันทึกโปรไฟล์คำนวณ `dailyGoal` ใหม่เสมอ ⇒ เป้าแคลอรีที่ผู้ใช้ตั้งเองในหน้า Nutrition หายเงียบๆ
- แนวทาง: DAO update เฉพาะคอลัมน์ (ตามแนวเดียวกับ C1), และถามผู้ใช้ก่อนทับเป้าที่ตั้งเอง หรือมีธง "ตั้งเอง"

### M4. ปุ่ม AI Workout บังคับต้องมีเน็ต ✅ แก้แล้ว

> **แก้แล้ว:** ลบการเช็กเน็ตของปุ่ม AI Workout (ปุ่มไมโครโฟนยังเช็กเหมือนเดิม)

- `WorkoutScreen.kt` 455 เช็ก `NetworkUtil.isInternetAvailable` ก่อนเปิด generator ทั้งที่ `WorkoutGenerator` ทำงานออฟไลน์ 100%
- แนวทาง: ลบเงื่อนไขนี้ (ส่วนบันทึกเสียงบรรทัด 733 ยังพอเข้าใจได้ เพราะ speech-to-text บางเครื่องต้องใช้เน็ต)

### M5. สแกนได้โปรตีน/คาร์บ/ไขมัน แต่ทิ้งไป ✅ แก้แล้ว

> **แก้แล้ว:** `nutrition_log` + `protein`, `carbs`, `fat` (กรัม, DB version 15) สแกนแล้วเติมให้ ฟอร์มมีช่องกรอกเอง (ไม่บังคับ)
> การ์ด progress แสดง "กินไปแล้ว" ของแต่ละมาโคร และแต่ละรายการแสดงมาโครของตัวเอง; คัดลอกจากเมื่อวานได้มาโครด้วย บาร์โค้ดที่จำไว้ก็จำมาโครด้วย
> Export JSON/CSV มีมาโครแล้ว (L3) และเห็นช่องใหม่บน emulator แล้ว

รายละเอียดเดิมของปัญหา:
- `BarcodeNutrition` มีมาโคร แต่ `NutritionEntity` เก็บแค่ `calories` ⇒ การ์ดมาโครในหน้า Nutrition แสดงแค่ "เป้าหมาย" ไม่มี "กินไปแล้ว"
- แนวทาง: เพิ่มคอลัมน์ protein/carbs/fat (migration) แล้วแสดง progress ของมาโคร

### M6. Recovery/Generator ไม่รู้จักท่าที่ชื่อไม่ตรงเป๊ะ ✅ แก้แล้ว

> **แก้แล้ว:** `RecoveryCalculator` และ weekly balance ใน `getAiGeneratorContext` ใช้ `ExerciseLibrary.classify` (เทสต์ `MediumFixesTest`)

- `RecoveryCalculator` และ weekly balance ใช้ `ExerciseLibrary.getMuscleFor` (ชื่อต้องตรง) แต่ radar ใช้ `classify` (เดาจากคีย์เวิร์ด)
- ท่าที่พิมพ์เอง เช่น "Incline DB Press" หรือคำที่ได้จากเสียงภาษาไทย จะไม่ถูกนับความล้าเลย
- แนวทาง: ใช้ `classify` ทุกที่ (มีเทสต์ `ExerciseClassificationTest` รองรับแล้ว)

### M7. `getAiGeneratorContext` อาจ crash เมื่อไม่มีผู้ใช้ ✅ แก้แล้ว

> **แก้แล้ว:** ใช้ `firstOrNull() ?: emptyList()` (เทสต์ `MediumFixesTest`)

- `WorkoutViewModel.kt` 323 เรียก `.first()` บน Flow ที่ repository คืน `emptyFlow()` เมื่อไม่มีผู้ใช้ ⇒ `NoSuchElementException`
- เกิดยากในทางปฏิบัติ (ต้องอยู่หน้า Workout โดยไม่มี session) แต่ควรใช้ `firstOrNull() ?: emptyList()`

### M8. Streak และ "วันนี้/เมื่อวาน" ลบทีละ 24 ชม. ✅ แก้แล้ว

> **แก้แล้ว:** streak (`previousDayStart`) และ `isWorkoutDateValid` เลื่อนทีละวันด้วย `Calendar.add(DAY_OF_YEAR)` ยังไม่มีเทสต์วันเปลี่ยนเวลา (ต้องคุมเขตเวลา/วันที่ของเครื่อง)

- `getTrainingStreakDays` และ `isWorkoutDateValid` ลบ `24*60*60*1000` แทนการใช้ `Calendar.add(DAY_OF_MONTH, -1)`
- ประเทศไทยไม่มี daylight saving จึงไม่เจอ แต่ผู้ใช้ในประเทศที่มีจะเห็น streak ขาด/วันเพี้ยนปีละ 2 วัน

### M9. แคลอรีบนการ์ด IG Story = นาที × 5 ✅ แก้แล้ว

> **แก้แล้ว:** ใช้ `CalorieBurnModel` รวมทีละเซสชัน ให้ตรงกับ dialog ตอนจบ (ไม่มีเทสต์ เป็นโค้ดใน composable)

- `DashboardViewModel.shareToInstagramStory` ไม่ได้ใช้ `CalorieBurnModel` ทำให้ตัวเลขไม่ตรงกับ dialog ตอนจบเซสชัน

### M10. `MainActivity` คำนวณหน้าเริ่มระหว่าง composition ✅ แก้แล้ว

> **แก้แล้ว:** `startDest` คำนวณครั้งเดียวด้วย `remember` นอก `LanguageProvider`/`GlarmToTheme` ยังไม่ได้ดูอาการเดิมบนเครื่อง

- `startDestination` อ่านจาก session ภายใน `setContent` ถ้า recomposition ที่ระดับนั้นเกิดขึ้น (เช่นเปลี่ยนธีมที่ห่อ `MainScreen`) อาจทำให้ NavHost ได้ start destination ใหม่
- ลองเปลี่ยนธีมหลังล็อกอินแล้วดูว่ายังอยู่หน้าเดิมไหม ถ้ามีปัญหาให้ `remember` ค่า start destination ครั้งเดียว

---

## ⚪ Low

### L1. ข้อความภาษาอังกฤษที่ยังตายตัว (ไม่ผ่านระบบแปล) ✅ แก้แล้ว

> **แก้แล้ว:** Volume/Sets บน Dashboard, ชื่อเซสชัน default, ข้อความ 1RM และชื่อธีมทั้ง 5 ย้ายไป strings.xml ทั้งสองภาษา (ชื่อธีมที่เก็บใน preferences ไม่เปลี่ยน) ส่วน "RPE" และ "@ …kg" เป็นตัวย่อ/หน่วย จึงคงไว้

| ที่ | ข้อความ |
|---|---|
| `ui/dashboard/DashboardScreen.kt` ~290 | `"Volume: … kg · Sets: …"` |
| `ui/workout/WorkoutViewModel.kt` ~230 | ชื่อเซสชัน default `" Workout"` |
| `ui/workout/WorkoutScreen.kt` ~976–978 | `"(1RM: … kg)"`, `"RPE"` |
| `ui/workout/AiWorkoutGeneratorSheet.kt` | `"@ …kg"` |
| เมนูธีม | ชื่อธีม 5 แบบ |
`NoHardcodedUiTextTest` จับไม่ได้เพราะอยู่ในรูป string template/`Text(variable)`

### L2. โค้ดที่ไม่ได้ใช้ / ทำไม่เสร็จ ✅ แก้แล้ว

> **แก้แล้ว:** ลบ `radarChartData` (เลิก query 30 วันที่ไม่ได้ใช้; `MuscleBalance` ยังอยู่และมีเทสต์ เผื่อทำกราฟเรดาร์), ลบ `refreshGoal` และ dialog ไม่มีเน็ตที่ไม่เคยเปิดในหน้า Nutrition, เพิ่มปุ่ม Export CSV ข้างปุ่ม JSON, `LoginScreen` มีปุ่มย้อนกลับใช้ `onBack`, ลบ dependency `pose-detection-accurate`

- `DashboardViewModel.radarChartData` คำนวณทุกครั้งแต่ไม่ถูกวาด (`MuscleBalance` จึงเป็นโค้ดตาย)
- `DashboardViewModel.shareExportCsv` ไม่มีปุ่ม
- `refreshGoal` ว่างเปล่า
- `showNoInternetDialog` ใน Nutrition ไม่เคยถูกตั้งเป็น true
- `LoginScreen` รับ `onBack` แต่ไม่ได้ใช้ และมีคอมเมนต์เก่าค้าง
- ~~ชุดนาฬิกาพักใน `WorkoutViewModel`~~ ตอนนี้ใช้งานแล้ว (H3)
- dependency `pose-detection-accurate` ไม่ได้ใช้ (เพิ่มขนาด APK)

### L3. Export ไม่ครบ และไม่มี import ✅ แก้แล้ว

> **แก้แล้ว:** JSON `exportVersion: 2` มีโปรไฟล์ (อายุ น้ำหนัก ส่วนสูง เพศ เป้าหมาย วันซ้อม เวลาพัก) xp/level, sessions, routines, `loggedAtMillis` และมาโครอาหาร (ไม่มีรหัสผ่าน) CSV ใส่มาโครท้ายช่อง extras ของอาหาร
> **Import:** ปุ่ม "นำเข้าข้อมูลสำรอง JSON" บน Dashboard อ่านไฟล์ v1/v2 (`GlarmToImport` + `MiniJson`) แล้วเพิ่มแถวเข้าบัญชีที่ล็อกอิน (`importUserData`): เซตผูกกับเซสชันใหม่, ข้ามแถวที่มีอยู่แล้ว (นำเข้าซ้ำไม่เพิ่ม), ไม่ให้ XP, XP รวมเป็นของไฟล์ถ้ามากกว่า, โปรไฟล์จากไฟล์แทนของเดิม (เทสต์ `ImportBackupTest`)

- JSON ไม่มี sessions, routines, xp/level/โปรไฟล์ ⇒ ใช้เป็น backup จริงไม่ได้ (ยิ่งสำคัญเพราะปิด auto backup ไว้)

### L4. Widget คงที่ ✅ แก้แล้ว

> **แก้แล้ว:** แสดงเซตวันนี้ + streak, kcal ที่กิน/เป้า, น้ำ/เป้า ของผู้ใช้ที่ล็อกอิน (`getTodaySummary`, เทสต์ `TodaySummaryTest`) แตะแล้วเปิดแอป อัปเดตเมื่อแอปไปอยู่เบื้องหลัง (`MainActivity.onStop`) และทุกชั่วโมง

- แสดงข้อความ 2 บรรทัด ไม่มีข้อมูลจริง และแอปไม่เคยสั่ง `updateAll`

### L5. Pose tracker ✅ แก้แล้ว

> **แก้แล้ว:** นับครั้ง squat (`SquatRepCounter`: ลงต่ำกว่า 90° แล้วยืนเกิน 160° = 1 ครั้ง) และแสดงบนจอ, ใช้ขาข้างที่กล้องเห็นชัดกว่า, วาดโครงกระดูกด้วย scale เดียวกันสองแกน + offset แบบ FILL_CENTER (`FillCenterTransform`), เขียน state บน main thread, log tag `AiPoseTracker` (เทสต์ `SquatTrackingTest`)
> **เพิ่ม:** เลือกท่าได้ 5 ท่า (squat, lunge, วิดพื้น, ม้วนแขน, ดันไหล่) ผ่าน `PoseExercise` + `RepCounter` เปลี่ยนท่าแล้วนับใหม่ **ยังไม่ได้ลองกับกล้องจริง** (มุมที่ตั้งไว้อาจต้องจูน)

- รองรับเฉพาะ Squat ขาซ้าย, ไม่นับครั้ง
- scale X/Y แยกกันโดยไม่คิด crop ของ `FILL_CENTER` ⇒ เส้นโครงกระดูกอาจเลื่อน
- เขียน Compose state จาก thread ของกล้อง (ควร post ไป main)
- log tag คัดลอกมาจาก scanner (`"Scanner"`)

### L6. `CLAUDE.md` ล้าสมัย ✅ แก้แล้ว

> **แก้แล้ว:** อัปเดต DB version 15, `ALL_MIGRATIONS`, `languageManager`/`productLookup`, util ใหม่, `ui/util/` และกติกาสองภาษา

- บอก DB version 12 (จริง 15), ไม่พูดถึง `ui/util/`, `LanguageManager`, `productLookup` และระบบสองภาษา

### L7. บัญชีผู้ใช้ ✅ แก้แล้ว

> **แก้แล้ว:** บัญชีใหม่ต้องมีรหัสอย่างน้อย 6 ตัว (`MIN_PASSWORD_LENGTH`, บัญชีเก่าใช้ได้ตามเดิม), ชื่อถูก trim และชื่อที่ต่างแค่ตัวพิมพ์ใหญ่เล็กถือว่าซ้ำ; login ด้วยตัวพิมพ์ไหนก็ได้แล้วเข้าบัญชีชื่อจริง (DAO `findUserIgnoreCase`, เทสต์ `AccountRulesTest`)
> **เพิ่ม:** แท็บ "บัญชี" ในหน้าโปรไฟล์ (`ui/calculator/AccountSettings.kt`): เปลี่ยนรหัส (ต้องใส่รหัสเดิม) และลบบัญชี (ต้องใส่รหัส ลบข้อมูลทุกตารางของผู้ใช้นั้น แล้วกลับหน้า welcome) `changePassword` / `deleteAccount` ใน repository

- ไม่มีกฎความยาวรหัสผ่าน (รหัส 1 ตัวอักษรก็ได้)
- username แยกตัวพิมพ์ใหญ่เล็ก (`Grace` ≠ `grace`) และไม่ได้ trim ช่องว่าง
- ไม่มีทางเปลี่ยนรหัส/ลบบัญชี

### L8. โค้ดซ้ำ / ไฟล์ใหญ่ ✅ แก้แล้ว

> **แก้แล้ว:** `OneRepMax.epley()` ใช้ทั้ง 3 ที่ (เทสต์ `OneRepMaxTest`), โค้ดหา 00:00 ที่ซ้ำใน Repository/History/Calculator/Workout เปลี่ยนไปใช้ `CalendarDayUtils`
> **แยกไฟล์:** `WorkoutScreen.kt` จาก 1,291 เหลือ ~800 บรรทัด ย้ายออกไป `VoiceCommandParser.kt`, `RestTimerViews.kt` (การ์ดนาฬิกาพัก + PiP), `WorkoutDialogs.kt` (Finish, เลือก routine, confetti), `SessionCard.kt`

- สูตร Epley 1RM ซ้ำ 3 ที่ (Workout ฟอร์ม, Workout รายการ, Calculator) ⇒ ย้ายเป็น `OneRepMax.epley()` ใน util
- การหา 00:00 ของวันเขียนซ้ำหลายที่ ทั้งที่มี `CalendarDayUtils`
- `WorkoutScreen.kt` 1,322 บรรทัด ควรแยกเป็น `ActiveSessionCard`, `SetLogForm`, `RestTimerCard`, `SessionList`, `FinishDialog`

### L9. เล็กๆ น้อยๆ ✅ แก้แล้ว

> **แก้แล้ว:** `FileOutputStream.use {}`, `ProductCache.put` เป็น `@Synchronized`, สี avatar/BMI/เลเวลในโปรไฟล์ใช้สีจากธีม, `ExampleInstrumentedTest` ใช้ package จริง, CSV ใส่ `\` หน้า `;` ในชื่อ
> **ปล่อยเวอร์ชัน:** `versionCode = 2`, `versionName = "1.1"`; `assembleRelease` (minify + shrink) build ผ่าน แต่ยังไม่ได้ sign/ติดตั้งตัว release ต้อง sign ด้วย key ของคุณเองก่อนอัปโหลด และต้องเพิ่ม versionCode ทุกครั้งที่ปล่อย

- `InstagramShareHelper` เขียนไฟล์ด้วย `FileOutputStream` โดยไม่ใช้ `use {}` (ถ้า compress throw ไฟล์จะไม่ถูกปิด)
- `ProductCache.put` ไม่ thread-safe (อ่าน index → เขียน index) ถ้าบันทึกพร้อมกันสองตัวอาจทำ index หาย
- avatar และข้อความ BMI ในโปรไฟล์ใช้สีขาวตายตัว
- ~~`versionCode = 1`~~ ตอนนี้ 2 — ต้องเพิ่มทุกครั้งก่อนอัปโหลด Play Store
- `ExampleInstrumentedTest` คาด package `com.example.glarmto` แต่ applicationId จริงคือ `com.graceiscoming.glarmto` ⇒ fail บนเครื่อง
- `proguard-rules.pro` ว่าง: release build เปิด minify แล้ว ควรลองติดตั้ง release จริงสักครั้งว่า ML Kit/Room/Glance ไม่พัง
- ~~DatePicker ของ Nutrition พึ่งช่วง 7 วัน~~ ตอนนี้ทุกหน้าใช้ `isNotFutureDay` (แก้พร้อม M2)
- `GlarmToExport` CSV: ชื่อที่มี `;` จะทำให้ช่อง extras แยกผิด

---

## ลำดับการแก้ที่แนะนำ

1. ~~C1~~ แก้แล้ว — เหลือเรื่องบัญชีเก่าที่รหัสว่างไปแล้ว
2. ~~H1, H2~~ แก้แล้ว
3. ~~M3~~ แก้แล้ว
4. ~~H3, H4~~ แก้แล้ว
5. ~~M1–M10~~ แก้ครบแล้ว
6. ~~L1–L9~~ แก้ครบแล้ว

**ทดสอบบน emulator (11 ธ.ค. 2026):** ติดตั้ง build ใหม่ทับแอปที่มี DB version 13 → migrate เป็น 15 ได้ ผู้ใช้เดิมยังอยู่ ไม่ crash หน้า Dashboard, โปรไฟล์ > บัญชี และ Nutrition แสดงผลถูก ยังไม่ได้ลอง: กล้อง (pose/สแกน), PiP, widget บนหน้าโฮม, import ไฟล์จริง, release build ที่ sign แล้ว
