# 06 · ตรรกะและสูตรคำนวณ (`data/util/`)

ไฟล์ในโฟลเดอร์ `GlarmTo/app/src/main/java/com/example/glarmto/data/util/` เกือบทั้งหมดเป็น Kotlin ล้วน
ไม่ผูกกับหน้าจอ จึงเป็นส่วนที่มีเทสต์มากที่สุด ถ้าจะแก้สูตร ให้แก้ที่นี่และเพิ่มเทสต์ก่อน

(ส่วน barcode/OCR/OFF/ProductLookup อธิบายใน [07-ml-camera-barcode.md](07-ml-camera-barcode.md))

---

## HealthCalculator

### `calculateTdee(age, weight, height, isMale, workoutDays = 3, goal = "Maintain"): Int`
1. ถ้า age/weight/height ≤ 0 → คืน **2000**
2. BMR (Mifflin-St Jeor)
   - ชาย: `10w + 6.25h − 5a + 5`
   - หญิง: `10w + 6.25h − 5a − 161`
3. ตัวคูณกิจกรรมจากวันซ้อม/สัปดาห์: 0–1 → 1.2, 2–3 → 1.375, 4–5 → 1.55, 6+ → 1.725
4. `tdee = round(BMR × ตัวคูณ)`
5. เป้าหมาย: Cut → `max(tdee − 400, 1200)`, Bulk → `tdee + 400`, อื่นๆ → `tdee`

ตัวอย่าง: ชาย 25 ปี 70 กก. 175 ซม. ซ้อม 3 วัน Maintain → BMR = 700 + 1093.75 − 125 + 5 = 1673.75 → ×1.375 = 2301

### `macroGramsFromCalories(kcal, p%, c%, f%): Triple<Int,Int,Int>`
- ถ้า % รวมไม่ถึง 100 จะ normalize (หารด้วยผลรวม)
- โปรตีน/คาร์บ 4 kcal ต่อกรัม, ไขมัน 9 kcal ต่อกรัม

## LevelMath

- XP รวมที่ต้องมีเพื่ออยู่ level L: `totalXpThreshold(L) = floor(1000 × (1.1^(L−1) − 1))` (L ≤ 1 → 0)
- XP ที่ต้องใช้จาก L ไป L+1: `xpRequiredForNextLevel(L) = floor(100 × 1.1^(L−1))`
- `levelForXp(xp)`: เดาด้วย log แล้ววน loop ปรับให้ตรงกับ `totalXpThreshold` เป๊ะ (กันกรณีพอดีเกณฑ์แล้ว log ปัดผิด)

| Level | XP สะสมขั้นต่ำ | XP ไปเลเวลถัดไป |
|---|---|---|
| 1 | 0 | 100 |
| 2 | 100 | 110 |
| 3 | 210 | 121 |
| 5 | 464 | 146 |
| 10 | 1357 | 235 |

บวกกับเพดาน 300 XP/วัน (30 เซต หรือ 60 มื้อ) → ขึ้นจาก 1 ไป 10 ได้เร็วสุดราว 5 วัน

## RecoveryCalculator

โมเดลความล้า (ใช้ทั้งการ์ด Recovery และ AI Generator):

- แต่ละเซตที่ `ExerciseLibrary.classify` รู้จัก (ชื่อตรง หรือเดาจากคีย์เวิร์ด) เพิ่ม "ความเสียหาย" 0.15 ให้กล้ามเนื้อหลักของท่านั้น (สูงสุด 1.0)
- เซตที่เก่ากว่า 48 ชม. ไม่นับ
- ความเสียหายลดลงเป็นเส้นตรงจาก "เวลาของเซตล่าสุด" ของกล้ามนั้น: ลด 1.0 ต่อ 48 ชม.
- `% ฟื้นตัว = 1 − max(0, damage − เวลาที่ผ่าน/48ชม.)`
- คืน `Map<MuscleGroup, Float>` ครบทั้ง 6 กลุ่ม (ไม่เคยเล่น = 1.0)

"เวลาของเซต" คือ `performedAtMillis()` (`data/util/SetTime.kt`) = `loggedAtMillis` ถ้ามี ไม่งั้นใช้ `dateInMillis` (00:00 ของวัน) สำหรับแถวเก่า

## ExerciseLibrary / ExercisePresets / MuscleBalance / DisplayNames

- `MuscleGroup`: Chest, Back, Legs, Shoulders, Arms, Core
- `Equipment`: Barbell, Dumbbell, Machine, Cable, Bodyweight, None
- `ExerciseLibrary.exercises`: 34 ท่า (Chest 6, Back 6, Legs 7, Shoulders 5, Arms 6, Core 4) แต่ละท่ามีกล้ามหลักและอุปกรณ์
- `getMuscleFor(name)`: หาแบบชื่อตรงกัน (ไม่สนตัวพิมพ์)
- `classify(name)`: ชื่อตรงก่อน ไม่เจอค่อยเดาจากคีย์เวิร์ด regex เรียงจากเฉพาะไปกว้าง
  (Core → Legs → Arms → Shoulders → Back → Chest) เช่น "Leg Raises" เป็น Core ไม่ใช่ Legs
- `ExercisePresets.categories`: 5 หมวด 23 ท่า (ไม่มี Core) ใช้กับ autocomplete, routine, voice
- `MuscleBalance.radarScores(names)`: นับเซตต่อแกน 5 แกน (ไม่มี Core) หารด้วยแกนที่มากสุด → 0..1 (ใช้ `classify`)
- `DisplayNames.kt`: `MuscleGroup.labelRes()`, `Equipment.labelRes()`, `Goals` (ค่า "Cut"/"Maintain"/"Bulk" ที่เก็บใน DB และ `labelRes(goal)`)
  **หลักการ:** ค่าที่เก็บใน DB เป็นอังกฤษเสมอ แปลเฉพาะตอนแสดงผล

## WorkoutGenerator

`generateWorkout(availableTimeMins, equipmentConstraints, focusMuscles, texts, context = AiGeneratorContext(), now, random)`

1. **กรองท่า**: ถ้าเลือกอุปกรณ์ (และไม่ได้เลือก None) → ท่าที่ใช้อุปกรณ์นั้น หรือ Bodyweight; ถ้าเลือกกล้าม → เฉพาะกล้ามนั้น
2. **งบเวลา**: วินาที/เซต = ค่าที่เรียนรู้จากประวัติ (จำกัด 45–240) หรือ 120; หนึ่งท่าคิด 3 เซต
   → จำนวนท่า = round(เวลา / (วินาทีต่อเซต × 3)) จำกัด 2–8
3. **เลือกท่า**: ถ้าเลือกกล้าม เอาอย่างน้อยกล้ามละ 1 ท่าก่อน แล้วเติมจนครบโดยไม่ซ้ำ
   แต่ละครั้งเลือกท่าที่คะแนนสูงสุดของ `recovery × variety × balance × random(0..1)`
   - recovery = % ฟื้นตัวของกล้ามนั้น (ต่ำสุด 0.15)
   - variety = วันที่ผ่านมาตั้งแต่เล่นท่านี้ / 3 (0.15–1; ไม่เคยเล่น = 1)
   - balance = (ค่าเฉลี่ยเซต/กลุ่ม 7 วัน + 1)/(เซตของกลุ่มนี้ + 1) (0.4–2.5)
4. **Insight**: กล้ามที่ถูกเลือกเพราะสัปดาห์นี้ฝึกน้อย (< ครึ่งของค่าเฉลี่ย) จะมีข้อความบอก
5. สลับลำดับท่า
6. **จำนวนเซต/ท่า** = (เวลาทั้งหมด/วินาทีต่อเซต) / จำนวนท่า; ถ้ามีค่าเฉลี่ยเซต/ท่าจริงจากประวัติ เอามาเฉลี่ยกัน (และขึ้น insight) จำกัด 2–5
7. **ช่วงครั้ง** ตามอุปกรณ์: Bodyweight 15–20, Barbell 5–8, Machine 12–15, อื่นๆ 8–12
8. **กล้ามที่ผู้ใช้เลือกแต่ฟื้น < 50%**: ลด 1 เซต (ไม่ต่ำกว่า 2) และขึ้นคำเตือน
9. **Progressive overload** (`progressiveOverload`) ต่อท่า:
   - ไม่มีประวัติ → ไม่แนะนำน้ำหนัก + โน้ต "ครั้งแรก" (ยกเว้น bodyweight)
   - bodyweight ที่น้ำหนักเดิม 0 → แนะนำแค่จำนวนครั้ง
   - หยุดนิ่ง (≥ 3 เซตล่าสุด, ยังไม่ถึงครั้งบนสุด, น้ำหนักล่าสุด ≤ น้ำหนักแรก) → deload 90%
   - ถึงครั้งบนสุดของช่วงแล้ว → +2.5% ปัดตามขั้นอุปกรณ์ (บาร์ 2.5 กก., อื่น 1.25 กก.) ถ้าปัดแล้วไม่เพิ่มก็บวกหนึ่งขั้น
   - อื่นๆ → น้ำหนักเดิม ทำครั้งให้มากขึ้น
10. ชื่อแผน: "<กล้าม> Blast" (หรือ Full body)

ข้อความทุกอย่างผ่าน `AppTexts` จึงออกมาเป็นภาษาที่เลือก ส่ง `random` แบบ seed ได้ (เทสต์ `WorkoutGeneratorDeterminismTest`)

ข้อมูลเข้า (`AiGeneratorContext`) สร้างที่ `WorkoutViewModel.getAiGeneratorContext()`:
- ประวัติ 90 วัน, recovery จาก 72 ชม., เซตต่อกล้าม 7 วัน (ใช้ `classify`)
- สถิติรายท่า: น้ำหนัก/ครั้งล่าสุด, น้ำหนักสูงสุด, วันที่เล่นล่าสุด, 6 เซตล่าสุด
- วินาที/เซต = เวลาเซสชันที่จบแล้วรวม / จำนวนเซตในเซสชันเหล่านั้น
- เซต/ท่า = ค่าเฉลี่ยของ (เซต ÷ จำนวนท่าที่ต่างกัน) ในแต่ละเซสชัน

## CalorieBurnModel

`estimateCaloriesBurned(isMale, age, heightCm, weightKg, durationMinutes): Int`

```
kcal = −31.1504 − 0.9027·[ชาย] + 0.4986·อายุ − 0.1970·ส่วนสูง + 0.3067·น้ำหนัก + 7.1591·นาที
```
ปัดเป็นจำนวนเต็ม ไม่ต่ำกว่า 0; ถ้าค่าใดเป็น 0 หรือติดลบ คืน 0
ค่าสัมประสิทธิ์มาจาก `ml/train_calorie_model.py` (R² ≈ 0.93 บน holdout) ดู [07](07-ml-camera-barcode.md#โมเดลแคลอรี)

## PlateCalculator

`computeLoad(targetTotalKg, barKg, plateSizesKg): Result?`
- ต่อข้าง = (เป้า − บาร์)/2; เป้า ≤ 0 หรือบาร์ < 0 หรือเป้าน้อยกว่าบาร์ → null
- เรียงแผ่นจากหนักไปเบา ใส่แบบ greedy ให้มากที่สุดทีละขนาด
- `Result(weightPerSideKg, platesPerSide: List<(ขนาด, จำนวน)>, residualKg)`
- `isGoodEnough(result, tolerance = 0.25)`: เศษที่เหลือ ≤ 0.25 กก.

## PoseAngleMath

`getAngle(first, mid, last)`: มุมที่จุด `mid` (องศา 0–180) จาก atan2 ของสองเวกเตอร์ ถ้ามีจุดหาย → 0

## PasswordHasher

- PBKDF2-HMAC-SHA256 เขียนเอง (ไม่ใช้ `SecretKeyFactory` เพราะ Android < 8 ไม่มี และจัดการ non-ASCII ต่างกัน)
- salt สุ่ม 16 ไบต์, key 32 ไบต์, ค่าเริ่ม 120,000 รอบ (สูงสุดที่ยอมรับ 5,000,000 กันข้อมูลเสียทำให้ค้าง)
- รูปแบบที่เก็บ: `pbkdf2-sha256$<รอบ>$<salt hex>$<hash hex>`
- `hash`, `verify` (เทียบด้วย `MessageDigest.isEqual`), `isHashed`, `needsRehash`, `constantTimeEquals`
- เทสต์เทียบกับ test vector มาตรฐาน (`PasswordHasherTest`)

## CalendarDayUtils

- `localTodayStartMillis()`, `normalizeToLocalDayStart(ms)` → 00:00 ตามเวลาเครื่อง
- `localDayStartFromMaterialPickerUtc(ms)`: DatePicker ของ Material3 คืน 00:00 **UTC** ของวันที่เลือก ฟังก์ชันนี้อ่านปี/เดือน/วันแบบ UTC แล้วสร้าง 00:00 ของวันเดียวกันในเวลาท้องถิ่น
  (ถ้าไม่แปลง คนในไทย UTC+7 จะได้วันผิดในบางกรณี) **ทุกครั้งที่รับค่าจาก DatePicker ต้องผ่านฟังก์ชันนี้**
- `editableLocalRange(today)` = [00:00 ของ 7 วันก่อน, วันนี้ 23:59:59.999] (เลื่อนตามปฏิทิน ไม่พังวัน DST) ใช้ทุกหน้า; `isEditableDay(millis)` เช็กว่าอยู่ในช่วง; `isNotFutureDay` ใช้กับปฏิทิน; ค่าคงที่ `EDITABLE_DAYS_BACK = 7`

## TodayTracker
ดู [02-architecture.md](02-architecture.md#ระบบ-วันนี้-ที่ตามปฏิทิน)

## GlarmToExport

- JSON และ CSV สร้างด้วย `StringBuilder` เอง (escape เอง) เพื่อให้รันบน JVM ในเทสต์ได้
- JSON: `exportVersion: 2`, `username`, `user` (โปรไฟล์ทั้งหมด, xp/level, dailyGoal, macro%, น้ำ; ไม่มีรหัสผ่าน), `workouts[]` (รวม loggedAtMillis), `nutrition[]` (รวมมาโคร), `water[]`, `sessions[]`, `routines[]`
- CSV: บรรทัดแรก `# GlarmTo export`, header `type,id,username,dateInMillis,extras`
  - workout extras: `ชื่อ;น้ำหนัก;ครั้ง;sessionId;rpe`, nutrition: `ชื่อ;kcal;โปรตีน;คาร์บ;ไขมัน`, water: `มล.`
  - เซลล์ที่มี `,` `"` หรือขึ้นบรรทัดถูกครอบด้วย `"` และในชื่อท่า/อาหาร `\` กับ `;` จะมี `\` นำหน้า เพื่อไม่ให้ extras แยกผิด

## InstagramShareHelper

`shareToInstagramStory(context, username, level, streak, ข้อความต่างๆ, show* flags)`
- วาด Bitmap 1080×1920 พื้น #1A1A1A ข้อความกลางจอ: แบรนด์, @username, level, streak, เวลา, แคลอรี, สรุปเซต
- บันทึกเป็น `cacheDir/images/glarmto_story.png` → `FileProvider.getUriForFile` → `ACTION_SEND` image/png ผ่าน chooser
- ไม่ได้ส่งตรงไป Instagram แต่เปิด share sheet ทั่วไป

## NetworkUtil
`isInternetAvailable(context)`: มี network ที่เป็น Wi-Fi/Cellular/Ethernet หรือไม่ (ไม่ได้เช็กว่าออกเน็ตได้จริง)

## AppTexts / ResourceTexts
ดู [08-i18n-and-theme.md](08-i18n-and-theme.md)
