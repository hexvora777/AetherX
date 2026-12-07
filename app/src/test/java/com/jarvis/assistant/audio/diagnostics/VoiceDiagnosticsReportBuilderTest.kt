package com.jarvis.assistant.audio.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceDiagnosticsReportBuilderTest {

    private fun sampleSnapshot(geminiStatus: String = "LIVE") = VoiceDiagnosticsReportBuilder.PipelineSnapshot(
        appVersion = "5.9.8 (598)",
        deviceInfo = "Vivo V2568 (Android 16 / API 36)",
        micPermission = "GRANTED",
        micHardware = "ACTIVE STREAMING • 16kHz",
        wakeWordStatus = "ONLINE",
        geminiStatus = geminiStatus,
        networkStatus = "CONNECTED • WI-FI",
        latency = "320 ms"
    )

    @Test
    fun healthyStateDoesNotTriggerErrorDetected() {
        val detected = VoiceDiagnosticsReportBuilder.hasDetectedError(
            lastError = "None",
            lastCrashTrace = "",
            connectionStatus = "LIVE",
            logs = listOf(
                VoicePipelineDiagnostics.DiagnosticLogEntry(
                    requestId = "req-1",
                    stage = "GEMINI_CONNECTED",
                    message = "Connected cleanly"
                )
            )
        )
        assertFalse(detected)
        assertEquals(
            VoiceDiagnosticsReportBuilder.HEALTHY_ERROR_PLACEHOLDER,
            VoiceDiagnosticsReportBuilder.resolveDisplayErrorText("None", "", "LIVE", emptyList())
        )
    }

    @Test
    fun runtimeVoiceErrorEnablesCopyAndIncludesErrorAndLogsInReport() {
        val logs = listOf(
            VoicePipelineDiagnostics.DiagnosticLogEntry(
                requestId = "turn-42",
                stage = "ERROR",
                message = "[GEMINI_AUDIO_INPUT] WebSocket closed 1006"
            )
        )
        assertTrue(
            VoiceDiagnosticsReportBuilder.hasDetectedError(
                lastError = "WebSocket closed 1006",
                lastCrashTrace = "",
                connectionStatus = "ERROR",
                logs = logs
            )
        )

        val report = VoiceDiagnosticsReportBuilder.buildErrorReport(
            snapshot = sampleSnapshot("ERROR"),
            lastError = "WebSocket closed 1006",
            lastErrorCode = "GEMINI_AUDIO_INPUT",
            lastCrashTrace = "",
            logs = logs
        )

        assertTrue(report.contains("=== ZARA AI VOICE DIAGNOSTICS ERROR REPORT ==="))
        assertTrue(report.contains("Code: GEMINI_AUDIO_INPUT"))
        assertTrue(report.contains("WebSocket closed 1006"))
        assertTrue(report.contains("[turn-42] [ERROR]"))
    }

    @Test
    fun persistedCrashTraceSurfacesErrorAndEnablesCopyAfterProcessRestart() {
        val crashTrace = """
            Time: 2026-12-07 10:00:00
            Version: 5.9.7 (597)
            Thread=DefaultDispatcher-worker-2
            java.lang.IllegalStateException: AudioRecord init failed
                at com.jarvis.assistant.audio.AudioRecorder.start(AudioRecorder.kt:42)
        """.trimIndent()

        assertTrue(
            VoiceDiagnosticsReportBuilder.hasDetectedError(
                lastError = "None",
                lastCrashTrace = crashTrace,
                connectionStatus = "STANDBY",
                logs = emptyList()
            )
        )

        val summary = VoiceDiagnosticsReportBuilder.resolveDisplayErrorText(
            lastError = "None",
            lastCrashTrace = crashTrace,
            connectionStatus = "STANDBY",
            logs = emptyList()
        )
        assertTrue(summary.contains("java.lang.IllegalStateException: AudioRecord init failed"))

        val report = VoiceDiagnosticsReportBuilder.buildErrorReport(
            snapshot = sampleSnapshot("STANDBY"),
            lastError = "None",
            lastErrorCode = "",
            lastCrashTrace = crashTrace,
            logs = emptyList()
        )
        assertTrue(report.contains("=== LAST CRASH TRACE ==="))
        assertTrue(report.contains("AudioRecord init failed"))
    }
}
