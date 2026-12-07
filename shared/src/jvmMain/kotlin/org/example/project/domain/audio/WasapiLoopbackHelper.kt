package org.example.project.domain.audio

import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Compila (una sola vez en %TEMP%) y ejecuta un helper ligero C# sobre Windows Core Audio (WASAPI).
 * Intenta primero captura autoconvertida a 16kHz Mono PCM; si el driver/auricular Bluetooth/USB
 * rechaza AUTOCONVERTPCM, hace fallback automático al formato nativo del mezclador (GetMixFormat)
 * convirtiendo IEEE Float / Int16 multicanal a PCM 16kHz, 16-bit, Mono hacia stdout.
 */
internal object WasapiLoopbackHelper {

    private const val HELPER_VERSION = "v2"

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
        IntPtr mixFormatPtr = IntPtr.Zero;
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

            bool nativeMixMode = false;
            int srcRate = 16000;
            int srcChannels = 1;
            int srcBits = 16;
            bool srcIsFloat = false;

            uint autoFlags = AUDCLNT_STREAMFLAGS_LOOPBACK | AUDCLNT_STREAMFLAGS_AUTOCONVERTPCM | AUDCLNT_STREAMFLAGS_SRC_DEFAULT_QUALITY;
            hr = audioClient.Initialize(AUDCLNT_SHAREMODE_SHARED, autoFlags, 5000000, 0, formatPtr, IntPtr.Zero);
            if (hr != 0) {
                // Fallback universal: usar el formato nativo del mezclador sin AUTOCONVERTPCM
                hr = audioClient.GetMixFormat(out mixFormatPtr);
                if (hr != 0 || mixFormatPtr == IntPtr.Zero) return 4;

                WAVEFORMATEX mix = (WAVEFORMATEX)Marshal.PtrToStructure(mixFormatPtr, typeof(WAVEFORMATEX));
                srcRate = (int)mix.nSamplesPerSec;
                srcChannels = (int)mix.nChannels;
                srcBits = (int)mix.wBitsPerSample;
                // En Windows WASAPI shared mode, GetMixFormat suele ser IEEE float 32-bit (wFormatTag=3 o 0xFFFE con 32 bits)
                srcIsFloat = (mix.wFormatTag == 3) || (mix.wFormatTag == 0xFFFE && srcBits == 32);
                nativeMixMode = true;

                hr = audioClient.Initialize(AUDCLNT_SHAREMODE_SHARED, AUDCLNT_STREAMFLAGS_LOOPBACK, 5000000, 0, mixFormatPtr, IntPtr.Zero);
                if (hr != 0) return 4;
            }

            Guid iidCapture = new Guid("C8ADBD64-E71E-48A0-A4DE-185C395CD317");
            object captureObj;
            hr = audioClient.GetService(ref iidCapture, out captureObj);
            if (hr != 0 || captureObj == null) return 5;
            IAudioCaptureClient captureClient = (IAudioCaptureClient)captureObj;

            hr = audioClient.Start();
            if (hr != 0) return 6;

            Stream stdout = Console.OpenStandardOutput();
            byte[] silence40ms = new byte[1280]; // 40ms @ 16kHz 16-bit mono
            byte[] tempBuf = new byte[65536];
            int idleTicks = 0;

            while (true) {
                uint packetFrames;
                hr = captureClient.GetNextPacketSize(out packetFrames);
                if (hr != 0) break;

                if (packetFrames == 0) {
                    Thread.Sleep(20);
                    idleTicks++;
                    if (idleTicks >= 2) {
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

                    if (framesToRead > 0) {
                        if (!nativeMixMode) {
                            int byteCount = (int)(framesToRead * 2);
                            if (tempBuf.Length < byteCount) tempBuf = new byte[byteCount];
                            if ((dwFlags & AUDCLNT_BUFFERFLAGS_SILENT) != 0) {
                                Array.Clear(tempBuf, 0, byteCount);
                            } else {
                                Marshal.Copy(dataPtr, tempBuf, 0, byteCount);
                            }
                            stdout.Write(tempBuf, 0, byteCount);
                        } else {
                            int bytesPerFrame = srcChannels * (srcBits / 8);
                            int rawByteCount = (int)framesToRead * bytesPerFrame;
                            if (tempBuf.Length < rawByteCount) tempBuf = new byte[rawByteCount];
                            if ((dwFlags & AUDCLNT_BUFFERFLAGS_SILENT) != 0) {
                                Array.Clear(tempBuf, 0, rawByteCount);
                            } else {
                                Marshal.Copy(dataPtr, tempBuf, 0, rawByteCount);
                            }
                            byte[] pcm16k = ConvertTo16kMono(tempBuf, (int)framesToRead, srcRate, srcChannels, srcBits, srcIsFloat);
                            if (pcm16k.Length > 0) {
                                stdout.Write(pcm16k, 0, pcm16k.Length);
                            }
                        }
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
            if (formatPtr != IntPtr.Zero) Marshal.FreeHGlobal(formatPtr);
            if (mixFormatPtr != IntPtr.Zero) Marshal.FreeCoTaskMem(mixFormatPtr);
        }
    }

    static byte[] ConvertTo16kMono(byte[] raw, int frameCount, int srcRate, int channels, int bits, bool isFloat) {
        if (frameCount <= 0 || srcRate <= 0 || channels <= 0) return new byte[0];
        float[] mono = new float[frameCount];
        int bytesPerSample = bits / 8;
        int frameStride = channels * bytesPerSample;

        for (int f = 0; f < frameCount; f++) {
            float sum = 0f;
            int fOffset = f * frameStride;
            for (int c = 0; c < channels; c++) {
                int sOffset = fOffset + c * bytesPerSample;
                float sample = 0f;
                if (isFloat && bits == 32) {
                    sample = BitConverter.ToSingle(raw, sOffset);
                } else if (bits == 16) {
                    sample = BitConverter.ToInt16(raw, sOffset) / 32768f;
                } else if (bits == 32) {
                    sample = BitConverter.ToInt32(raw, sOffset) / 2147483648f;
                }
                sum += sample;
            }
            mono[f] = sum / channels;
        }

        double ratio = (double)srcRate / 16000.0;
        int outSamples = Math.Max(1, (int)(frameCount / ratio));
        byte[] outBytes = new byte[outSamples * 2];

        for (int i = 0; i < outSamples; i++) {
            double pos = i * ratio;
            int idx0 = Math.Min((int)pos, frameCount - 1);
            int idx1 = Math.Min(idx0 + 1, frameCount - 1);
            double frac = pos - idx0;
            double val = mono[idx0] + (mono[idx1] - mono[idx0]) * frac;
            int pcm = (int)Math.Round(val * 32767.0);
            if (pcm > 32767) pcm = 32767;
            if (pcm < -32768) pcm = -32768;
            outBytes[i * 2] = (byte)(pcm & 0xFF);
            outBytes[i * 2 + 1] = (byte)((pcm >> 8) & 0xFF);
        }
        return outBytes;
    }
}
""".trimIndent()

    fun startLoopbackProcess(): Process? {
        val osName = System.getProperty("os.name").orEmpty().lowercase()
        if (!osName.contains("win")) return null

        val exeFile = ensureCompiledHelperExe() ?: return null
        val proc = runCatching {
            ProcessBuilder(exeFile.absolutePath)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start()
        }.getOrNull() ?: return null

        // Esperar brevemente para comprobar que el dispositivo WASAPI abrió sin error de inicialización
        Thread.sleep(90L)
        if (!proc.isAlive) {
            println("[JTraductor WASAPI] El proceso salió prematuramente (código ${proc.exitValue()}), usando respaldo.")
            return null
        }
        return proc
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
