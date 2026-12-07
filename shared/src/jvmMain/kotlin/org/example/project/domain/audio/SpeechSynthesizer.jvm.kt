package org.example.project.domain.audio

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

actual class SpeechSynthesizer actual constructor() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val requestCounter = AtomicLong(0L)
    private val pendingCompletions = ConcurrentHashMap<Long, CompletableDeferred<Unit>>()

    private val daemonLock = Any()
    private var daemonProcess: Process? = null
    private var daemonWriter: BufferedWriter? = null

    @Volatile
    private var macProcess: Process? = null

    init {
        val osName = System.getProperty("os.name").orEmpty().lowercase()
        if (osName.contains("win")) {
            // Precalentar el motor System.Speech en segundo plano al abrir la app (0ms de espera al traducir)
            scope.launch {
                runCatching { ensureWindowsTtsDaemon() }
            }
        }
    }

    actual suspend fun speak(text: String, languageTag: String) {
        if (text.isBlank()) return
        stop()

        withContext(Dispatchers.IO) {
            val osName = System.getProperty("os.name").orEmpty().lowercase()
            if (osName.contains("win")) {
                speakOnWindowsFast(text, languageTag)
            } else if (osName.contains("mac")) {
                speakOnMac(text)
            }
        }
    }

    private suspend fun speakOnWindowsFast(text: String, languageTag: String) {
        val id = requestCounter.incrementAndGet()
        val deferred = CompletableDeferred<Unit>()
        pendingCompletions[id] = deferred

        try {
            val writer = ensureWindowsTtsDaemon()
            if (writer == null) {
                pendingCompletions.remove(id)
                return
            }

            val b64Text = Base64.getEncoder().encodeToString(text.toByteArray(Charsets.UTF_8))
            val safeLang = languageTag.replace("|", "").trim()

            val sent = synchronized(daemonLock) {
                runCatching {
                    writer.write("SPEAK|$id|$safeLang|$b64Text")
                    writer.newLine()
                    writer.flush()
                    true
                }.getOrDefault(false)
            }

            if (!sent) {
                resetDeadDaemon()
                return
            }

            withTimeoutOrNull(25_000L) {
                deferred.await()
            }
        } finally {
            pendingCompletions.remove(id)
        }
    }

    private fun ensureWindowsTtsDaemon(): BufferedWriter? {
        synchronized(daemonLock) {
            val existingProc = daemonProcess
            val existingWriter = daemonWriter
            if (existingProc != null && existingProc.isAlive && existingWriter != null) {
                return existingWriter
            }

            val proc = startCompiledCSharpTtsDaemon() ?: startPersistentPowerShellTtsDaemon() ?: return null
            val writer = BufferedWriter(OutputStreamWriter(proc.outputStream, Charsets.UTF_8))
            daemonProcess = proc
            daemonWriter = writer

            scope.launch {
                val reader = BufferedReader(InputStreamReader(proc.inputStream, Charsets.UTF_8))
                try {
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.startsWith("DONE|")) {
                            val id = line.removePrefix("DONE|").trim().toLongOrNull()
                            if (id != null) {
                                pendingCompletions.remove(id)?.complete(Unit)
                            }
                        }
                    }
                } catch (_: Exception) {
                } finally {
                    pendingCompletions.values.forEach { it.complete(Unit) }
                    pendingCompletions.clear()
                }
            }

            return writer
        }
    }

    private fun resetDeadDaemon() {
        synchronized(daemonLock) {
            runCatching { daemonWriter?.close() }
            runCatching { daemonProcess?.destroyForcibly() }
            daemonWriter = null
            daemonProcess = null
        }
    }

    private fun startCompiledCSharpTtsDaemon(): Process? {
        val tempDir = File(System.getProperty("java.io.tmpdir"), "jtraductor_audio")
        if (!tempDir.exists()) tempDir.mkdirs()

        val exeFile = File(tempDir, "tts_daemon_v2.exe")
        if (!exeFile.exists() || exeFile.length() <= 2048L) {
            val winDir = System.getenv("WINDIR") ?: "C:\\Windows"
            val frameworkDirs = listOf(
                File("$winDir\\Microsoft.NET\\Framework64\\v4.0.30319"),
                File("$winDir\\Microsoft.NET\\Framework\\v4.0.30319")
            )
            val fwDir = frameworkDirs.firstOrNull { File(it, "csc.exe").exists() } ?: return null
            val cscExe = File(fwDir, "csc.exe")
            val speechDllCandidates = listOf(
                File(fwDir, "WPF\\System.Speech.dll"),
                File(fwDir, "System.Speech.dll")
            )
            val speechDll = speechDllCandidates.firstOrNull { it.exists() } ?: return null

            val csFile = File(tempDir, "tts_daemon_v2.cs")
            csFile.writeText(CSHARP_TTS_DAEMON_SOURCE, Charsets.UTF_8)

            val compileProc = runCatching {
                ProcessBuilder(
                    cscExe.absolutePath,
                    "/nologo",
                    "/optimize+",
                    "/target:exe",
                    "/r:${speechDll.absolutePath}",
                    "/out:${exeFile.absolutePath}",
                    csFile.absolutePath
                ).redirectErrorStream(true).start()
            }.getOrNull() ?: return null

            compileProc.inputStream.bufferedReader().use { it.readText() }
            val ok = compileProc.waitFor(12, TimeUnit.SECONDS) && compileProc.exitValue() == 0 && exeFile.exists()
            if (!ok) return null
        }

        return runCatching {
            ProcessBuilder(exeFile.absolutePath)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start()
        }.getOrNull()
    }

    private fun startPersistentPowerShellTtsDaemon(): Process? {
        val psDaemonScript = """
            [Console]::InputEncoding = [System.Text.Encoding]::UTF8
            [Console]::OutputEncoding = [System.Text.Encoding]::UTF8
            Add-Type -AssemblyName System.Speech
            ${'$'}synth = New-Object System.Speech.Synthesis.SpeechSynthesizer
            ${'$'}synth.SetOutputToDefaultAudioDevice()
            ${'$'}synth.Volume = 100
            ${'$'}synth.Rate = 1
            while ((${'$'}line = [Console]::In.ReadLine()) -ne ${'$'}null) {
                if (${'$'}line -eq 'STOP') {
                    ${'$'}synth.SpeakAsyncCancelAll()
                    continue
                }
                if (${'$'}line.StartsWith('SPEAK|')) {
                    ${'$'}parts = ${'$'}line.Split('|', 4)
                    if (${'$'}parts.Length -eq 4) {
                        ${'$'}id = ${'$'}parts[1]
                        ${'$'}lang = ${'$'}parts[2]
                        ${'$'}text = [System.Text.Encoding]::UTF8.GetString([System.Convert]::FromBase64String(${'$'}parts[3]))
                        ${'$'}synth.SpeakAsyncCancelAll()
                        if (${'$'}lang) {
                            try {
                                ${'$'}c = [System.Globalization.CultureInfo]::GetCultureInfo(${'$'}lang)
                                ${'$'}v = ${'$'}synth.GetInstalledVoices(${'$'}c) | Where-Object { ${'$'}_.Enabled }
                                if (${'$'}v.Count -gt 0) { ${'$'}synth.SelectVoice(${'$'}v[0].VoiceInfo.Name) }
                            } catch {}
                        }
                        ${'$'}synth.Speak(${'$'}text)
                        [Console]::Out.WriteLine("DONE|${'$'}id")
                        [Console]::Out.Flush()
                    }
                }
            }
        """.trimIndent()

        val encoded = Base64.getEncoder().encodeToString(psDaemonScript.toByteArray(Charsets.UTF_16LE))
        return runCatching {
            ProcessBuilder(
                "powershell.exe",
                "-NoProfile",
                "-NonInteractive",
                "-ExecutionPolicy",
                "Bypass",
                "-EncodedCommand",
                encoded
            ).redirectError(ProcessBuilder.Redirect.DISCARD).start()
        }.getOrNull()
    }

    private suspend fun speakOnMac(text: String) {
        val process = runCatching {
            ProcessBuilder("say", text).redirectErrorStream(true).start()
        }.getOrNull() ?: return
        macProcess = process
        try {
            runInterruptible { process.waitFor(25, TimeUnit.SECONDS) }
        } finally {
            if (macProcess === process) {
                macProcess = null
            }
            if (process.isAlive) {
                process.destroyForcibly()
            }
        }
    }

    actual fun stop() {
        val writer = synchronized(daemonLock) { daemonWriter }
        if (writer != null) {
            synchronized(daemonLock) {
                runCatching {
                    writer.write("STOP")
                    writer.newLine()
                    writer.flush()
                }
            }
        }
        pendingCompletions.values.forEach { it.complete(Unit) }
        pendingCompletions.clear()

        val proc = macProcess
        macProcess = null
        if (proc != null && proc.isAlive) {
            runCatching { proc.destroyForcibly() }
        }
    }

    actual fun release() {
        stop()
        resetDeadDaemon()
        scope.cancel()
    }

    companion object {
        private val CSHARP_TTS_DAEMON_SOURCE = """
using System;
using System.Globalization;
using System.IO;
using System.Speech.Synthesis;
using System.Text;

class TtsDaemon {
    static Prompt activePrompt = null;
    static string activeId = null;
    static readonly object syncLock = new object();

    static void Main() {
        Console.InputEncoding = Encoding.UTF8;
        Console.OutputEncoding = Encoding.UTF8;

        using (SpeechSynthesizer synth = new SpeechSynthesizer()) {
            try {
                synth.SetOutputToDefaultAudioDevice();
            } catch {
                return;
            }
            synth.Volume = 100;
            synth.Rate = 1;

            synth.SpeakCompleted += (sender, e) => {
                lock (syncLock) {
                    if (activePrompt != null && object.ReferenceEquals(e.Prompt, activePrompt) && activeId != null) {
                        Console.Out.WriteLine("DONE|" + activeId);
                        Console.Out.Flush();
                        activePrompt = null;
                        activeId = null;
                    }
                }
            };

            string line;
            while ((line = Console.In.ReadLine()) != null) {
                if (line == "STOP") {
                    lock (syncLock) {
                        if (activeId != null) {
                            Console.Out.WriteLine("DONE|" + activeId);
                            Console.Out.Flush();
                            activePrompt = null;
                            activeId = null;
                        }
                    }
                    synth.SpeakAsyncCancelAll();
                    continue;
                }
                if (line.StartsWith("SPEAK|")) {
                    string[] parts = line.Split(new char[] { '|' }, 4);
                    if (parts.Length < 4) continue;

                    string id = parts[1];
                    string lang = parts[2];
                    string text;
                    try {
                        text = Encoding.UTF8.GetString(Convert.FromBase64String(parts[3]));
                    } catch {
                        Console.Out.WriteLine("DONE|" + id);
                        Console.Out.Flush();
                        continue;
                    }

                    synth.SpeakAsyncCancelAll();
                    SelectBestVoice(synth, lang);

                    lock (syncLock) {
                        if (activeId != null) {
                            Console.Out.WriteLine("DONE|" + activeId);
                            Console.Out.Flush();
                        }
                        activeId = id;
                        activePrompt = synth.SpeakAsync(text);
                    }
                }
            }
        }
    }

    static void SelectBestVoice(SpeechSynthesizer synth, string langTag) {
        if (string.IsNullOrEmpty(langTag)) return;
        try {
            CultureInfo culture = CultureInfo.GetCultureInfo(langTag);
            foreach (InstalledVoice v in synth.GetInstalledVoices(culture)) {
                if (v.Enabled) {
                    synth.SelectVoice(v.VoiceInfo.Name);
                    return;
                }
            }
            CultureInfo neutral = CultureInfo.GetCultureInfo(culture.TwoLetterISOLanguageName);
            foreach (InstalledVoice v in synth.GetInstalledVoices(neutral)) {
                if (v.Enabled) {
                    synth.SelectVoice(v.VoiceInfo.Name);
                    return;
                }
            }
        } catch {}
    }
}
        """.trimIndent()
    }
}
