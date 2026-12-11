# 07 · ML, กล้อง, บาร์โค้ด และสคริปต์ข้อมูล

ทุกอย่างที่เป็น "AI" ในแอปทำงาน**ในเครื่อง** ยกเว้นการค้นสินค้าออนไลน์ (Open Food Facts) และ speech-to-text (แอปของระบบ)

| ความสามารถ | เทคโนโลยี | ไฟล์ |
|---|---|---|
| สแกนบาร์โค้ด | ML Kit Barcode Scanning + CameraX | `ui/camera/CameraScannerScreen.kt` |
| อ่านฉลากโภชนาการ | ML Kit Text Recognition (Latin) + regex | `CameraScannerScreen.kt`, `data/util/NutritionOcrParser.kt` |
| เช็กท่า Squat | ML Kit Pose Detection (stream mode) | `ui/workout/AiPoseTrackerScreen.kt`, `data/util/PoseAngleMath.kt` |
| ประเมินแคลอรีที่เผาผลาญ | Linear regression (ค่าคงที่ในโค้ด) | `data/util/CalorieBurnModel.kt`, `ml/train_calorie_model.py` |
| สร้างแผนซ้อม | กฎ + น้ำหนักสุ่ม (ไม่ใช่ ML) | `data/util/WorkoutGenerator.kt` |
| แกะคำสั่งเสียง | กฎ + regex | `parseVoiceCommand` ใน `ui/workout/WorkoutScreen.kt` |

---

## CameraSession — การคืนทรัพยากรกล้อง

ไฟล์: `ui/camera/CameraSession.kt` ใช้ทั้งในตัวสแกนและกล้องเช็กท่า

ปัญหาที่แก้: เดิมปิดหน้าสแกนแล้วกล้องยัง bind อยู่กับ nav entry (ไฟกล้องยังติด, ยังวิเคราะห์ภาพ) และ detector/executor รั่ว

- สร้างด้วย `remember { CameraSession() }` และ `DisposableEffect { onDispose { cameraSession.close() } }`
- `analysisExecutor` thread เดียวสำหรับ `ImageAnalysis`
- `own(detector)` ลงทะเบียนสิ่งที่ต้อง `close()`
- `onUnbind(action)` เก็บวิธี unbind use case ของกล้อง
- `close()` เรียกได้หลายครั้ง/จากทุก thread; ของที่ลงทะเบียนหลังปิดแล้วจะถูกปิดทันที
  (รองรับกรณี future ของ `ProcessCameraProvider` เสร็จหลังผู้ใช้ปิดหน้าจอไปแล้ว)

รูปแบบการตั้งกล้องในทั้งสองหน้าจอ:
1. `AndroidView { PreviewView }` แล้ว `ProcessCameraProvider.getInstance(ctx).addListener { ... }`
2. ถ้า session ปิดแล้ว → return
3. สร้าง `Preview` + `ImageAnalysis(STRATEGY_KEEP_ONLY_LATEST)` + detector (`cameraSession.own(...)`)
4. `unbindAll()` → `bindToLifecycle(lifecycleOwner, selector, preview, analysis)` → `onUnbind { unbind(preview, analysis) }`
5. ทุกเฟรมต้อง `imageProxy.close()` เมื่อเสร็จ (ใน `addOnCompleteListener`)

สิทธิ์กล้องใช้ `rememberPermissionState(Manifest.permission.CAMERA)` ของ accompanist ขอทันทีที่เปิด ถ้าไม่ให้แสดงปุ่ม Grant permission

## สแกนบาร์โค้ด

### บนหน้าจอ (`CameraScannerScreen`, mode = `BARCODE`)
1. กล้องหลัง ทุกเฟรม → `BarcodeScanning.getClient().process(image)`
2. เจอบาร์โค้ด → `barcodeGate.tryBegin(raw)` (ไม่ผ่าน = มีการค้นอยู่แล้ว หรือเคยไม่เจอบาร์โค้ดนี้)
3. `productLookup.lookup(raw)` ใน coroutine
   - `Found` → `onResult(product, raw)` กลับไปหน้า Nutrition
   - `NotFound` / `NotFoundOffline` → dialog "ไม่พบสินค้า" (ข้อความต่างกันถ้าเป็นเพราะออฟไลน์) ปุ่ม **Enter manually** (ส่งบาร์โค้ดกลับไปให้จำ) หรือ **Scan another**
4. มีข้อความเครดิต Open Food Facts ใต้คำแนะนำ (เงื่อนไขของ ODbL)

### `BarcodeScanGate` — กันการค้นซ้ำ
- ค้นได้ทีละครั้ง (`busy`)
- บาร์โค้ดที่เคย "ไม่พบ" จะถูกเพิกเฉยตลอดการสแกนรอบนั้น
- หลังไม่พบ ประตูยังปิดจนกว่าผู้ใช้กดปิด dialog
- ทุกเมธอด `@Synchronized` เพราะเฟรมมาจาก thread กล้อง ส่วนผลลัพธ์จัดการบน main

### `BarcodeNormalizer`
- `normalize`: ตัวเลขล้วนเท่านั้น; 8/13 หลักใช้ตามนั้น, 12 หลัก (UPC-A) → เติม 0 ข้างหน้า, 14 หลัก (GTIN-14) ขึ้นต้น 0 → ตัดออก; อื่นๆ → null
- `candidates`: รูปมาตรฐาน และถ้าเป็น 13 หลักขึ้นต้น 0 จะลองแบบ 12 หลักด้วย

### `ProductLookup` — ลำดับแหล่งข้อมูล (ถูกสุดก่อน)
สร้างใน `GlarmToApplication.productLookup`

| ลำดับ | แหล่ง | คลาส | หมายเหตุ |
|---|---|---|---|
| 1 | ของที่ผู้ใช้กรอกเอง | `ProductCache` (prefs `glarmto_my_products`, 5000 รายการ) | ชนะทุกแหล่ง |
| 2 | cache ผลออนไลน์ | `ProductCache` (prefs `glarmto_product_cache`, 300 รายการ) | |
| 3 | ฐานข้อมูลในแอป | `AssetProductDataset` อ่าน `assets/thai_products.tsv` | โหลดทั้งไฟล์เข้า HashMap ครั้งแรกที่ค้น |
| 4 | Open Food Facts | `OpenFoodFactsApi` | เฉพาะเมื่อ `NetworkUtil.isInternetAvailable` |

กฎพิเศษ:
- สินค้าที่รู้แค่ชื่อ (`nutritionKnown = false`) จากแหล่ง 3 ยังลองออนไลน์ต่อ ถ้าออนไลน์ไม่มีข้อมูลดีกว่า/ต่อไม่ได้ ก็คืนชื่อนั้น
- ผลออนไลน์ที่มีโภชนาการ → เก็บลง cache (แหล่ง 2)
- ต่อเน็ตไม่ได้/timeout (`IOException`) → `NotFoundOffline`
- `remember(barcode, product)` → บันทึกลงแหล่ง 1 (ตั้ง `nutritionKnown = true`, `per100g = false`)

### `ProductCache`
- เก็บหนึ่งบรรทัดต่อสินค้า key `p_<บาร์โค้ด>` ค่า = ฟิลด์ 7 ช่องคั่นด้วยอักขระ `\u001F`
- key `index` เก็บลำดับบาร์โค้ด (ใหม่สุดท้ายสุด) เกินจำนวนสูงสุดลบตัวเก่าสุดทิ้ง
- ทดสอบได้โดยไม่ใช้ Android ผ่าน interface `KeyValueStore`

### `ProductDataset` / `thai_products.tsv`
- คอลัมน์ (tab): `code, name, brand, serving_g, kcal_100g, protein_100g, carbs_100g, fat_100g` (4 ช่องหลังว่างได้ = รู้แค่ชื่อ)
- บรรทัดที่ผิดรูปถูกข้าม, บาร์โค้ดซ้ำใช้บรรทัดแรก (ไฟล์เรียงตามความนิยม)
- `ProductRecord.toNutrition()`: ถ้ารู้ขนาดหนึ่งหน่วยบริโภค → คูณ `serving/100` เป็นค่าต่อหน่วย; ไม่รู้ → ค่าต่อ 100 ก. และตั้ง `per100g = true`
- ชื่อที่แสดง = "ชื่อ (แบรนด์)" ถ้าชื่อยังไม่มีแบรนด์อยู่

### `OpenFoodFactsApi`
- `GET https://world.openfoodfacts.org/api/v2/product/<code>.json?fields=code,product_name,product_name_th,brands,serving_quantity,nutriments`
- header `User-Agent: GlarmTo/1.0 (...)` (OFF ขอให้ระบุตัว), timeout 6 วินาที
- 200 → แปลง JSON, 404 → ลองบาร์โค้ดรูปถัดไป, อื่นๆ → `IOException`
- `parseProduct`:
  - `status != 1` หรือไม่มี product/nutriments → null
  - ใช้ค่า `_serving` ถ้ามี; ไม่มีแต่รู้ `serving_quantity` (3–2000 ก.) → คูณค่า `_100g`; ไม่รู้เลย → ค่าต่อ 100 ก. (`per100g = true`)
  - พลังงาน: `energy-kcal` → `energy-kj`/`energy` ÷ 4.184 → คำนวณจากมาโคร (4/4/9)
  - ชื่อ: `product_name_th` ก่อน แล้ว `product_name`
  - มีชื่อแต่ไม่มีพลังงาน → `nutritionKnown = false`

### `BarcodeNutrition` (data class ที่ส่งกลับไปหน้า Nutrition)
`productName, calories, protein, carbs, fats, per100g, nutritionKnown`

## อ่านฉลากโภชนาการ (OCR)

1. mode = `OCR` → `TextRecognition` (ตัวอักษรละติน) ทุกเฟรม
2. มีข้อความ → `NutritionOcrParser.parseNutritionFromLabel(text)`
3. ถ้าได้ `calories > 0` หรือ `protein > 0` → รับผลทันที (`onResult(parsed, null)`)

`NutritionOcrParser`:
- รวมทุกบรรทัดเป็นบรรทัดเดียว และลบแถวย่อยที่ทำให้สับสน (`saturated fat`, `trans fat`, `calories from fat`, `ไขมันอิ่มตัว`, `ไขมันทรานส์`)
- แคลอรี: หา "ตัวเลข + kcal/กิโลแคลอรี" ก่อน ไม่เจอค่อยหา "energy/calories/พลังงาน/แคลอรี + ตัวเลข" (ถ้าหน่วยเป็น kJ/กิโลจูล หาร 4.184)
- โปรตีน/คาร์บ/ไขมัน: คำที่เป็นป้าย (อังกฤษ/ไทย) ตามด้วยตัวเลขภายใน 20 ตัวอักษรที่ไม่ใช่ตัวเลข และต้องไม่วิ่งข้ามไปป้ายของสารอาหารอื่น
- ไขมัน: `total fat`/`ไขมันทั้งหมด` ก่อน แล้วค่อย `fat`/`ไขมัน`
- ชื่อสินค้าว่าง (หน้าจอใส่ "Scanned label" ตามภาษา)

หมายเหตุ: ใช้ `TextRecognizerOptions.DEFAULT_OPTIONS` ซึ่งเป็นโมเดลอักษรละติน ข้อความภาษาไทยบนฉลากอาจอ่านไม่ออก regex ภาษาไทยจึงอาจไม่ได้ใช้งานจริงบ่อย

## Pose Tracker

ไฟล์: `ui/workout/AiPoseTrackerScreen.kt`

1. กล้อง**หน้า**, `PoseDetectorOptions.STREAM_MODE` (ใช้โมเดล base ไม่ได้ใช้ accurate แม้จะมี dependency)
2. คำนวณ scale จากขนาดภาพ (สลับกว้าง/สูงถ้าหมุน 90/270) เทียบกับขนาด `PreviewView`
3. ทุกผลลัพธ์:
   - เก็บ `Pose` ไว้วาด
   - ใช้ **สะโพก–เข่า–ข้อเท้าซ้าย** (ต้องมี inFrameLikelihood > 0.8 ที่สะโพกและเข่า) → `PoseAngleMath.getAngle`
   - มุม < 90° → "Good depth", < 140° → "Go lower", ไม่งั้น "Standing"; มองไม่เห็น → "Make sure legs are visible"
4. Canvas วาดเส้นแขน ลำตัว ขา และจุดข้อต่อ โดยกลับแกน X (กล้องหน้าเป็นภาพกระจก)
5. ปุ่ม X ปิดกลับไปหน้า Workout

ข้อจำกัด: รองรับเฉพาะ Squat และขาซ้าย, ไม่นับจำนวนครั้ง, ไม่ได้บันทึกอะไรลง DB, การ scale แยกแกน X/Y ไม่ได้คิดการ crop ของ `FILL_CENTER` ทำให้โครงกระดูกอาจเลื่อนจากตัวคนเล็กน้อย

## โมเดลแคลอรี

- ข้อมูล: `GlarmTo/ml/calories.csv` (15,000 แถว: Gender, Age, Height, Weight, Duration, Heart_Rate, Body_Temp → Calories)
- สคริปต์: `GlarmTo/ml/train_calorie_model.py`
  - ตัด Heart_Rate และ Body_Temp ทิ้ง (แอปไม่มีเซนเซอร์)
  - fit OLS ด้วย `numpy.linalg.lstsq`, แบ่ง 80/20 (seed 42) เพื่อรายงาน R²/RMSE แล้ว fit ใหม่ด้วยข้อมูลทั้งหมด
  - พิมพ์บรรทัด `private const val ...` ให้ copy ไปแทนใน `CalorieBurnModel.kt`
- วิธีเทรนใหม่:

```powershell
cd D:\GlarmTo\GlarmTo\ml
```

```powershell
pip install numpy pandas
```

```powershell
python train_calorie_model.py
```

ข้อควรรู้: ชุดข้อมูลนี้มาจากกิจกรรมแบบคาร์ดิโอสั้นๆ (ส่วนใหญ่ ≤ 30 นาที) การใช้กับเวทเทรนนิ่ง 60–90 นาทีเป็นการ extrapolate ตัวเลขจึงเป็นค่าประมาณคร่าวๆ เท่านั้น

## สคริปต์สร้างฐานข้อมูลสินค้าไทย

- ไฟล์: `GlarmTo/tools/build_thai_products.py` (เทสต์: `tools/test_build_thai_products.py`)
- อินพุต: ไฟล์ export ทั้งหมดของ Open Food Facts `en.openfoodfacts.org.products.csv.gz` (~1.3 GB)
- เลือกสินค้าที่ติดแท็กขายในไทย **หรือ** บาร์โค้ดขึ้นต้น `885` (รหัส GS1 ของไทย)
- เก็บแค่คอลัมน์ที่แอปใช้ ทำความสะอาด tab/ขึ้นบรรทัด เรียงตามความนิยม สูงสุด 30,000 แถว (ค่าเริ่ม)
- เขียนทับ `app/src/main/assets/thai_products.tsv`

```powershell
python tools/build_thai_products.py en.openfoodfacts.org.products.csv.gz
```

(รันจาก `GlarmTo/`) เมื่ออัปเดตไฟล์ ให้รันเทสต์ `ThaiProductsAssetTest` และ `ProductDatasetTest` อีกครั้ง
และคงไฟล์ `OPEN_FOOD_FACTS_NOTICE.txt` ไว้ตามเงื่อนไข ODbL
