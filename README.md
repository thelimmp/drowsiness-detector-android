# Drowsiness Detector Android 👁️

[![Android CI](https://github.com/thelimmp/drowsiness-detector-android/actions/workflows/ci.yml/badge.svg)](https://github.com/thelimmp/drowsiness-detector-android/actions/workflows/ci.yml)
![Kotlin](https://img.shields.io/badge/Kotlin-Android%20API%2026%2B-7F52FF?style=flat-square&logo=kotlin&logoColor=white)
![CameraX](https://img.shields.io/badge/CameraX-ML%20Kit%20Face-3DDC84?style=flat-square&logo=android&logoColor=white)
![LiteRT](https://img.shields.io/badge/LiteRT%20INT8-37.6%20KB%20CNN-FF6F00?style=flat-square&logo=tensorflow&logoColor=white)
![License: MIT](https://img.shields.io/badge/License-MIT-green?style=flat-square)

Real-time, **100% on-device Android drowsiness detector** in **Kotlin** combining **CameraX**, **ML Kit Face Detection**, and a full **INT8 quantized CNN (`37.6 KB`)** running via **LiteRT (TensorFlow Lite)** — zero cloud calls, instant audio/vibration alerts, and a sliding-window hysteresis rule that ignores normal blinks.

> **📲 Download Android APK (`v1.0.0`, ~61 MB):** [Drowsiness Detector Releases](https://github.com/thelimmp/drowsiness-detector-android/releases/tag/v1.0.0)

**Author:** Andersson C. ([@thelimmp](https://github.com/thelimmp))

---

## On-Device Pipeline

```text
Front Camera (CameraX)
        │
        ▼
ML Kit Face Detection (offline eye landmarks)
        │
        ▼
Eye Crop → 64×64 Grayscale
(+ P2–P98 Auto-Contrast & optional Highlight Clipping)
        │
        ▼
INT8 Quantized CNN (modelo_ojos.tflite · 37.6 KB)
via LiteRT Interpreter (2 CPU threads)
        │
        ▼
DrowsinessDetector (Sliding Window = 3.0 s)
• Trigger alarm: ≥ 80% closed frames (min 8 frames)
• Release alarm: < 50% closed frames (hysteresis)
• Normal blinks (100–400 ms) are ignored
        │
        ▼
AlarmPlayer (Max Alarm Audio + Emergency Tone + Vibration)
```

---

## Model Performance & INT8 Quantization

Trained in `training/CNN_Ojos_TFLite_v2_final.ipynb` on **4,001 eye images** (`Closed_Eyes` / `Open_Eyes`, held-out test set **`n = 601`**):

### Test Set Metrics (`n = 601`, Keras `float32`)

| Accuracy | Precision | Recall | F1-Score |
| :---: | :---: | :---: | :---: |
| **94.18%** | **93.46%** | **95.02%** | **94.23%** |

### TFLite Quantization Comparison

| Precision | Size | Accuracy Delta vs `float32` | Closed-Eye Recall Delta | Selected |
| :--- | :---: | :---: | :---: | :---: |
| `float32` | 112.6 KB | baseline | baseline | — |
| `float16` | 60.9 KB | — | — | — |
| **`int8` (`uint8` I/O)** | **37.6 KB** | **−0.16%** | **−0.34%** | **Yes** |

---

## Build & Run

### 1. Android Studio
1. Open the **`android/`** folder in Android Studio.
2. Wait for Gradle Sync (`modelo_ojos.tflite` is already bundled inside `android/app/src/main/assets/`).
3. Connect an Android device (API 26+, front camera required) and click **Run**.

### 2. Command Line (Unit Tests & Debug Build)

```bash
cd android
./gradlew testDebugUnitTest assembleDebug
```

On Windows PowerShell:

```powershell
cd android
.\gradlew.bat testDebugUnitTest assembleDebug
```

---

## Repository Structure

```text
drowsiness-detector-android/
├── .github/workflows/ci.yml              # GitHub Actions CI (JDK 21 + JUnit + assembleDebug)
├── android/
│   ├── app/src/main/
│   │   ├── assets/modelo_ojos.tflite     # INT8 quantized CNN (37.6 KB)
│   │   └── java/com/example/somnolencia/
│   │       ├── MainActivity.kt           # CameraX stream, eye crop, debug preview UI
│   │       ├── EyeClassifier.kt          # LiteRT wrapper, P2-P98 auto-contrast & highlight clip
│   │       ├── DrowsinessDetector.kt     # 3s sliding window + 80%/50% hysteresis
│   │       └── AlarmPlayer.kt            # Alarm audio, ToneGenerator & vibration pattern
│   └── app/src/test/java/com/example/somnolencia/
│       └── DrowsinessDetectorTest.kt     # 9 JUnit 4 tests (blinks, hysteresis, window, asset)
├── training/
│   └── CNN_Ojos_TFLite_v2_final.ipynb    # Training, evaluation & INT8 TFLite export notebook
├── LICENSE
└── README.md
```

---

## Resumen en Español

Aplicación Android en **Kotlin** para la detección de somnolencia en tiempo real **100% en el dispositivo**, combinando **CameraX**, **ML Kit Face Detection** y una red **CNN cuantizada `INT8` de solo `37.6 KB`** (`94.18%` accuracy, `95.02%` recall, apenas `-0.16%` frente a `float32`). Incluye ventana deslizante de **3 segundos con histéresis (`80% / 50%`)** para ignorar parpadeos normales, alarma sonora + vibración, pruebas JUnit y CI. Descarga el APK en [**Releases `v1.0.0`**](https://github.com/thelimmp/drowsiness-detector-android/releases/tag/v1.0.0).

---

## License

Released under the [MIT License](LICENSE) by **Andersson C.** (`@thelimmp`).
