package org.example.project.domain.audio

import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Compila (una sola vez en %TEMP%) y ejecuta un helper ligero C# sobre Windows Core Audio (WASAPI)
 * usando AUDCLNT_STREAMFLAGS_LOOPBACK + AUDCLNT_STREAMFLAGS_AUTOCONVERTPCM para capturar
 * en tiempo real el audio de salida del PC (Zoom, Meet, Teams, YouTube, auriculares o altavoces)
 * directamente en formato PCM 16kHz, 16-bit, Mono hacia stdout, sin requerir "Mezcla estéreo".
 */
internal object WasapiLoopbackHelper {

    private const val HELPER_VERSION = "v1"

    private val CSHARP_SOURCE = """
using System;
using System.IO;
using System.Runtime.InteropServices;
using System.Threading;

[StructLayout(LayoutKind.Sequential)]
struct WAVEFORMATEX {
    public ushort wFormatTag;
    public ushort nChannels;
    public uint nSamplesPerSec;
    public uint nAvgBytesPerSec;
    public ushort nBlockAlign;
    public ushort wBitsPerSample;
    public ushort cbSize;
}

[ComImport, Guid("BCDE0395-E52F-467C-8E3D-C4579291692E")]
class MMDeviceEnumeratorComObject {}

[ComImport, Guid("A95664D2-9614-4F35-A746-DE8DB63617E6"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
interface IMMDeviceEnumerator {
    [PreserveSig] int EnumAudioEndpoints(int dataFlow, int dwStateMask, out IntPtr ppDevices);
    [PreserveSig] int GetDefaultAudioEndpoint(int dataFlow, int role, out IMMDevice ppEndpoint);
}

[ComImport, Guid("D666063F-1587-4E43-81F1-B948E807363F"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
interface IMMDevice {
    [PreserveSig] int Activate(ref Guid iid, int dwClsCtx, IntPtr pActivationParams, [MarshalAs(UnmanagedType.IUnknown)] out object ppInterface);
}

[ComImport, Guid("1CB9AD4C-DBFA-4C32-B178-C2F568A703B2"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
interface IAudioClient {
    [PreserveSig] int Initialize(int shareMode, uint streamFlags, long hnsBufferDuration, long hnsPeriodicity, IntPtr pFormat, IntPtr audioSessionGuid);
    [PreserveSig] int GetBufferSize(out uint pNumBufferFrames);
    [PreserveSig] int GetStreamLatency(out long phnsLatency);
    [PreserveSig] int GetCurrentPadding(out uint pNumPaddingFrames);
    [PreserveSig] int IsFormatSupported(int shareMode, IntPtr pFormat, out IntPtr ppClosestMatch);
    [PreserveSig] int GetMixFormat(out IntPtr ppDeviceFormat);
    [PreserveSig] int GetDevicePeriod(out long phnsDefaultDevicePeriod, out long phnsMinimumDevicePeriod);
    [PreserveSig] int Start();
    [PreserveSig] int Stop();
    [PreserveSig] int Reset();
    [PreserveSig] int SetEventHandle(IntPtr eventHandle);
    [PreserveSig] int GetService(ref Guid riid, [MarshalAs(UnmanagedType.IUnknown)] out object ppv);
}

[ComImport, Guid("C8ADBD64-E71E-48A0-A4DE-185C395CD317"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
interface IAudioCaptureClient {
    [PreserveSig] int GetBuffer(out IntPtr ppData, out uint pNumFramesToRead, out uint pdwFlags, out ulong pu64DevicePosition, out ulong pu64QPCPosition);
    [PreserveSig] int ReleaseBuffer(uint numFramesRead);
    [PreserveSig] int GetNextPacketSize(out uint pNumFramesInNextPacket);
}

class Program {
    const int eRender = 0;
    const int eConsole = 0;
    const int CLSCTX_ALL = 23;
    const int AUDCLNT_SHAREMODE_SHARED = 0;
    const uint AUDCLNT_STREAMFLAGS_LOOPBACK = 0x00020000;
    const uint AUDCLNT_STREAMFLAGS_AUTOCONVERTPCM = 0x80000000;
    const uint AUDCLNT_STREAMFLAGS_SRC_DEFAULT_QUALITY = 0x08000000;
    const uint AUDCLNT_BUFFERFLAGS_SILENT = 0x2;

    [MTAThread]
    static int Main() {
        IntPtr formatPtr = IntPtr.Zero;
        IAudioClient audioClient = null;
        try {
            IMMDeviceEnumerator enumerator = (IMMDeviceEnumerator)(new MMDeviceEnumeratorComObject());
            IMMDevice device;
            int hr = enumerator.GetDefaultAudioEndpoint(eRender, eConsole, out device);
            if (hr != 0 || device == null) return 2;

            Guid iidAudioClient = new Guid("1CB9AD4C-DBFA-4C32-B178-C2F568A703B2");
            object clientObj;
            hr = device.Activate(ref iidAudioClient, CLSCTX_ALL, IntPtr.Zero, out clientObj);
            if (hr != 0 || clientObj == null) return 3;
            audioClient = (IAudioClient)clientObj;

            WAVEFORMATEX wfx = new WAVEFORMATEX();
            wfx.wFormatTag = 1; // WAVE_FORMAT_PCM
            wfx.nChannels = 1;  // Mono
            wfx.nSamplesPerSec = 16000;
            wfx.wBitsPerSample = 16;
            wfx.nBlockAlign = 2;
            wfx.nAvgBytesPerSec = 32000;
            wfx.cbSize = 0;

            formatPtr = Marshal.AllocHGlobal(Marshal.SizeOf(typeof(WAVEFORMATEX)));
            Marshal.StructureToPtr(wfx, formatPtr, false);

            uint flags = AUDCLNT_STREAMFLAGS_LOOPBACK | AUDCLNT_STREAMFLAGS_AUTOCONVERTPCM | AUDCLNT_STREAMFLAGS_SRC_DEFAULT_QUALITY;
            hr = audioClient.Initialize(AUDCLNT_SHAREMODE_SHARED, flags, 5000000, 0, formatPtr, IntPtr.Zero);
            if (hr != 0) return 4;

            Guid iidCapture = new Guid("C8ADBD64-E71E-48A0-A4DE-185C395CD317");
            object captureObj;
            hr = audioClient.GetService(ref iidCapture, out captureObj);
            if (hr != 0 || captureObj == null) return 5;
            IAudioCaptureClient captureClient = (IAudioCaptureClient)captureObj;

            hr = audioClient.Start();
            if (hr != 0) return 6;

            Stream stdout = Console.OpenStandardOutput();
            byte[] silence40ms = new byte[1280]; // 40ms @ 16kHz 16-bit mono
            byte[] tempBuf = new byte[32000];
            int idleTicks = 0;

            while (true) {
                uint packetFrames;
                hr = captureClient.GetNextPacketSize(out packetFrames);
                if (hr != 0) break;

                if (packetFrames == 0) {
                    Thread.Sleep(20);
                    idleTicks++;
                    if (idleTicks >= 2) {
                        // Inyectar silencio explícito cuando no suena audio para que el detector de pausas reaccione al instante
                        stdout.Write(silence40ms, 0, silence40ms.Length);
                        stdout.Flush();
                        idleTicks = 0;
                    }
                    continue;
                }

                idleTicks = 0;
                while (packetFrames > 0) {
                    IntPtr dataPtr;
                    uint framesToRead;
                    uint dwFlags;
                    ulong devPos;
                    ulong qpcPos;
                    hr = captureClient.GetBuffer(out dataPtr, out framesToRead, out dwFlags, out devPos, out qpcPos);
                    if (hr != 0) break;

                    int byteCount = (int)(framesToRead * 2);
                    if (byteCount > 0) {
                        if (tempBuf.Length < byteCount) {
                            tempBuf = new byte[byteCount];
                        }
                        if ((dwFlags & AUDCLNT_BUFFERFLAGS_SILENT) != 0) {
                            Array.Clear(tempBuf, 0, byteCount);
                        } else {
                            Marshal.Copy(dataPtr, tempBuf, 0, byteCount);
                        }
                        stdout.Write(tempBuf, 0, byteCount);
                    }

                    captureClient.ReleaseBuffer(framesToRead);
                    stdout.Flush();

                    hr = captureClient.GetNextPacketSize(out packetFrames);
                    if (hr != 0) break;
                }
            }
            return 0;
        } catch {
            return 0;
        } finally {
            if (audioClient != null) {
                try { audioClient.Stop(); } catch {}
            }
            if (formatPtr != IntPtr.Zero) {
                Marshal.FreeHGlobal(formatPtr);
            }
        }
    }
}
""".trimIndent()

    fun startLoopbackProcess(): Process? {
        val osName = System.getProperty("os.name").orEmpty().lowercase()
        if (!osName.contains("win")) return null

        val exeFile = ensureCompiledHelperExe() ?: return null
        return runCatching {
            ProcessBuilder(exeFile.absolutePath)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start()
        }.getOrNull()
    }

    @Synchronized
    private fun ensureCompiledHelperExe(): File? {
        val tempDir = File(System.getProperty("java.io.tmpdir"), "jtraductor_audio")
        if (!tempDir.exists()) tempDir.mkdirs()

        val exeFile = File(tempDir, "wasapi_loopback_$HELPER_VERSION.exe")
        if (exeFile.exists() && exeFile.length() > 2048L) {
            return exeFile
        }

        val csFile = File(tempDir, "wasapi_loopback_$HELPER_VERSION.cs")
        csFile.writeText(CSHARP_SOURCE, Charsets.UTF_8)

        val winDir = System.getenv("WINDIR") ?: "C:\\Windows"
        val cscCandidates = listOf(
            File("$winDir\\Microsoft.NET\\Framework64\\v4.0.30319\\csc.exe"),
            File("$winDir\\Microsoft.NET\\Framework\\v4.0.30319\\csc.exe")
        )
        val cscExe = cscCandidates.firstOrNull { it.exists() } ?: return null

        val compileProcess = runCatching {
            ProcessBuilder(
                cscExe.absolutePath,
                "/nologo",
                "/optimize+",
                "/target:exe",
                "/out:${exeFile.absolutePath}",
                csFile.absolutePath
            ).redirectErrorStream(true).start()
        }.getOrNull() ?: return null

        val output = compileProcess.inputStream.bufferedReader().use { it.readText() }
        val finished = compileProcess.waitFor(15, TimeUnit.SECONDS)
        if (!finished || compileProcess.exitValue() != 0 || !exeFile.exists()) {
            println("[JTraductor WASAPI] Error compilando helper C#: $output")
            return null
        }

        println("[JTraductor WASAPI] Helper de captura de audio del sistema listo: ${exeFile.absolutePath}")
        return exeFile
    }
}
