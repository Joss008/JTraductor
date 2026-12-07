# JTraductor — Intérprete y Traductor de Voz IA en Tiempo Real

Aplicación multiplataforma (**Android** + **Windows Desktop JVM** + **Backend Ktor opcional**) construida con **Kotlin Multiplatform (KMP)** y **Compose Multiplatform**, maximizando la lógica compartida en `commonMain`.

## Módulos del Proyecto

- **`:shared` (`commonMain`, `androidMain`, `jvmMain`, `iosMain`)**:
  - **Modo Conversacional Único (Intérprete y Cara a Cara 180°)**: inicia con un toque, detecta pausas automáticamente (`~0.95 s`), traduce con baja latencia (`thinkingBudget = 0` sobre modelos Gemini Flash-Lite / Flash con rotación automática) y deja el micrófono abierto en modo bilingüe para que **cualquiera de los dos hablantes** intervenga libremente en cualquier orden.
  - **Modo Reunión / Llamada en Vivo**:
    - En **Windows Desktop** captura directamente la salida de audio del PC mediante **WASAPI Loopback** (`16 kHz`, `16-bit`, `Mono`) para subtitular videollamadas (Zoom, Meet, Teams) o videos incluso usando auriculares, o permite alternar al micrófono.
    - Segmentación inteligente por pausas naturales y cola de solapamiento para no cortar palabras a la mitad, con modo **Ventana Flotante (`Always on Top`)**.
  - **Audio y Voz Nativa (`expect` / `actual`)**:
    - `WavEncoder` en `commonMain` (PCM 16kHz 16-bit Mono + RMS en vivo).
    - `AudioRecorder`: `AudioRecord` en Android y `TargetDataLine` + `WasapiLoopbackHelper` en JVM.
    - `SpeechSynthesizer`: `TextToSpeech` en Android y demonio persistente `System.Speech` de respuesta inmediata en Windows.
- **`:androidApp`**: Aplicación Android nativa con permisos en tiempo real (`RECORD_AUDIO`), soporte TTS en Android 11+ (`<queries>`) y reglas R8/ProGuard listas.
- **`:desktopApp`**: Aplicación de escritorio Compose Desktop con soporte de ventana flotante y empaquetado `.msi` / `.dmg` / `.deb`.
- **`:server`**: Servidor intermedio Ktor Netty (`GET /health`, `POST /api/interpret`) con soporte opcional de `Bearer Token` y `Dockerfile` listo para despliegue en nube.

## Configuración Rápida

1. Copia [local.properties.example](local.properties.example) como `local.properties` (ignorado en Git por `.gitignore`), **o** configura tu conexión directamente desde el botón de **Ajustes (⚙️)** dentro de la aplicación:
   - **Gemini API Key directa**: pega tu clave `AIza...` de Google AI Studio.
   - **Endpoint + Token**: conecta contra `:server` local (`http://localhost:8080`) o tu URL desplegada en la nube.

## Comandos de Validación y Ejecución (Windows PowerShell)

```powershell
# 1. Ejecutar toda la suite de pruebas unitarias + compilar Android APK + Desktop + Server
.\gradlew.bat :shared:jvmTest :androidApp:assembleDebug :desktopApp:jar :server:installDist

# 2. Abrir aplicación de escritorio (Windows)
.\gradlew.bat :desktopApp:run

# 3. (Opcional) Levantar servidor Backend Ktor en puerto 8080
.\gradlew.bat :server:run

# 4. (Opcional) Generar instalador nativo .msi para Windows
.\gradlew.bat :desktopApp:packageMsi
```
