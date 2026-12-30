# Drowsiness Detector Android 👁️

[![Android CI](https://github.com/thelimmp/drowsiness-detector-android/actions/workflows/ci.yml/badge.svg)](https://github.com/thelimmp/drowsiness-detector-android/actions/workflows/ci.yml)
![Kotlin](https://img.shields.io/badge/Kotlin-Android%20API%2026%2B-7F52FF?style=flat-square&logo=kotlin&logoColor=white)
![CameraX](https://img.shields.io/badge/CameraX-ML%20Kit%20Face-3DDC84?style=flat-square&logo=android&logoColor=white)
![LiteRT](https://img.shields.io/badge/LiteRT%20INT8-37.6%20KB%20CNN-FF6F00?style=flat-square&logo=tensorflow&logoColor=white)
![Licencia: MIT](https://img.shields.io/badge/Licencia-MIT-10B981?style=flat-square)

Aplicación Android en **Kotlin** para la **detección de somnolencia en tiempo real 100 % en el dispositivo**, combinando **CameraX**, **ML Kit Face Detection** y una red **CNN cuantizada `INT8` de solo `37.6 KB`** ejecutada con **LiteRT (TensorFlow Lite)** — sin conexión a la nube, con alarma inmediata de audio/vibración y regla de histéresis de 3 segundos que ignora parpadeos normales.

> **📲 Descarga Android APK (`v1.0.0`, 61.4 MB):** [Drowsiness-Detector-v1.0.0.apk en Releases](https://github.com/thelimmp/drowsiness-detector-android/releases/tag/v1.0.0)

## Características principales

- **Visión por computadora *on-device*:** cámara frontal vía **CameraX** + detección facial y de ojos con **ML Kit** totalmente offline.
- **Preprocesamiento robusto:** recorte ocular en escala de grises `64×64` con estiramiento de autocontraste (percentiles `2–98`) y recorte opcional de brillos/reflejos.
- **CNN ultraligera (`37.6 KB`):** cuantización completa `INT8` (`uint8` I/O) ejecutada en 2 hilos de CPU con pérdida mínima frente a `float32` (`−0.16 %`).
- **Histéresis anti-falsas alarmas (`3 s`):** se activa solo si `≥ 80 %` de los frames en los últimos 3 segundos tienen ojos cerrados y se apaga al bajar de `< 50 %`, evitando disparos por parpadeos normales (`100–400 ms`).
- **Alarma inmediata multisensorial:** `AlarmPlayer` combina volumen máximo de alarma, tono de emergencia (`ToneGenerator`) y patrón continuo de vibración.

## Arquitectura *on-device*

```text
Cámara Frontal (CameraX)
        │
        ▼
ML Kit Face Detection (offline)
        │
        ▼
Recorte de ojos → 64×64 Grises
(+ Autocontraste P2–P98 y recorte de brillos)
        │
        ▼
CNN Cuantizada INT8 (modelo_ojos.tflite · 37.6 KB)
mediante LiteRT Interpreter (2 hilos CPU)
        │
        ▼
DrowsinessDetector (Ventana deslizante = 3.0 s)
• Activa alarma: ≥ 80 % ojos cerrados (mín. 8 frames)
• Desactiva: < 50 % (histéresis)
        │
        ▼
AlarmPlayer (Audio máx. + Tono + Vibración)
```

## Resultados y cuantización

Entrenado en `training/CNN_Ojos_TFLite_v2_final.ipynb` sobre **4,001 imágenes** (`Closed_Eyes` / `Open_Eyes`, conjunto de prueba **`n = 601`**):

### Métricas en prueba (`n = 601`, Keras `float32`)

| Accuracy | Precisión | Recall | F1-Score |
| :---: | :---: | :---: | :---: |
| **94.18 %** | **93.46 %** | **95.02 %** | **94.23 %** |

### Comparativa de cuantización TFLite

| Precisión | Tamaño | Δ Accuracy vs. `float32` | Δ Recall ojos cerrados | Elegido |
| :--- | :---: | :---: | :---: | :---: |
| `float32` | 112.6 KB | base | base | — |
| `float16` | 60.9 KB | — | — | — |
| **`int8` (`uint8` I/O)** | **37.6 KB** | **−0.16 %** | **−0.34 %** | **Sí** |

## Inicio rápido

### En Android Studio
1. Abre la carpeta **`android/`** en Android Studio.
2. Espera el *Gradle Sync* (`modelo_ojos.tflite` ya está integrado en `android/app/src/main/assets/`).
3. Conecta un dispositivo Android (API 26+, con cámara frontal) y pulsa **Run**.

### Desde consola

```bash
cd android
./gradlew testDebugUnitTest assembleDebug
```

## Pruebas y CI

En Windows PowerShell: `.\gradlew.bat testDebugUnitTest assembleDebug`.  
Ejecuta **9 pruebas JUnit 4** (`DrowsinessDetectorTest`: parpadeos normales, ventana incompleta, `minFrames`, histéresis `80%/50%`, expiración de ventana deslizante, `reset()`, parámetros personalizados y validación del modelo INT8). GitHub Actions (`.github/workflows/ci.yml`) compila y prueba el proyecto con **JDK 21**.

## Estructura del proyecto

```text
drowsiness-detector-android/
├── .github/workflows/ci.yml              # Android CI (JDK 21 + JUnit + assembleDebug)
├── android/
│   ├── app/src/main/assets/              # modelo_ojos.tflite (37.6 KB INT8)
│   ├── app/src/main/java/com/example/somnolencia/
│   │   ├── MainActivity.kt               # Cámara, recorte ocular y vista depuración
│   │   ├── EyeClassifier.kt              # Wrapper LiteRT + autocontraste P2-P98
│   │   ├── DrowsinessDetector.kt         # Ventana deslizante 3 s e histéresis
│   │   └── AlarmPlayer.kt                # Audio, tono de emergencia y vibración
│   └── app/src/test/java/.../            # 9 pruebas JUnit 4
├── training/                             # Notebook de entrenamiento y cuantización INT8
├── LICENSE
└── README.md
```

## Autor y Licencia

Desarrollado por **Andersson C.** ([@thelimmp](https://github.com/thelimmp)).  
Distribuido bajo la licencia [MIT](LICENSE).
