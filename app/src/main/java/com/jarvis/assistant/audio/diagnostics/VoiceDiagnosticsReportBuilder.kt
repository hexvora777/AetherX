package com.jarvis.assistant.audio.diagnostics

/**
 * Builds structured, human-readable Voice Diagnostics error & telemetry reports
 * for one-click clipboard export when errors or crash traces are detected.
 */
object VoiceDiagnosticsReportBuilder {

    const val HEALTHY_ERROR_PLACEHOLDER = "No active errors reported. System healthy."

    data class PipelineSnapshot(
        val appVersion: String,
        val deviceInfo: String,
        val micPermission: String,
        val micHardware: String,
        val wakeWordStatus: String,
        val geminiStatus: String,
        val networkStatus: String,
        val latency: String
    )

    fun isRealErrorMessage(lastError: String): Boolean {
        val trimmed = lastError.trim()
        return trimmed.isNotEmpty() &&
            !trimmed.equals("None", ignoreCase = true) &&
            !trimmed.equals(HEALTHY_ERROR_PLACEHOLDER, ignoreCase = true)
    }

    fun hasDetectedError(
        lastError: String,
        lastCrashTrace: String,
        connectionStatus: String,
        logs: List<VoicePipelineDiagnostics.DiagnosticLogEntry>
    ): Boolean {
        if (isRealErrorMessage(lastError)) return true
        if (lastCrashTrace.isNotBlank()) return true
        if (connectionStatus.contains("ERROR", ignoreCase = true) ||
            connectionStatus.contains("FAIL", ignoreCase = true)
        ) {
            return true
        }
        return logs.any {
            it.stage.equals("ERROR", ignoreCase = true) ||
                it.stage.equals(VoicePipelineDiagnostics.PipelineStage.FAILURE_REASON.name, ignoreCase = true)
        }
    }

    fun resolveDisplayErrorText(
        lastError: String,
        lastCrashTrace: String,
        connectionStatus: String,
        logs: List<VoicePipelineDiagnostics.DiagnosticLogEntry>
    ): String {
        if (isRealErrorMessage(lastError)) {
            return lastError.trim()
        }
        val latestErrorLog = logs.firstOrNull {
            it.stage.equals("ERROR", ignoreCase = true) ||
                it.stage.equals(VoicePipelineDiagnostics.PipelineStage.FAILURE_REASON.name, ignoreCase = true)
        }
        if (latestErrorLog != null && latestErrorLog.message.isNotBlank()) {
            return "[${latestErrorLog.stage}] ${latestErrorLog.message}"
        }
        if (connectionStatus.contains("ERROR", ignoreCase = true) ||
            connectionStatus.contains("FAIL", ignoreCase = true)
        ) {
            return "Gemini Live Status: ${connectionStatus.trim()}"
        }
        if (lastCrashTrace.isNotBlank()) {
            val summary = extractCrashSummary(lastCrashTrace)
            return "Previous crash detected: $summary"
        }
        return HEALTHY_ERROR_PLACEHOLDER
    }

    fun extractCrashSummary(crashTrace: String): String {
        val lines = crashTrace.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()
        if (lines.isEmpty()) return "Crash trace recorded"
        return lines.firstOrNull { line ->
            !line.startsWith("===") &&
                !line.startsWith("Time:") &&
                !line.startsWith("Version:") &&
                !line.startsWith("Device:") &&
                !line.startsWith("Thread=") &&
                !line.startsWith("at ")
        } ?: lines.first()
    }

    fun buildErrorReport(
        snapshot: PipelineSnapshot,
        lastError: String,
        lastErrorCode: String,
        lastCrashTrace: String,
        logs: List<VoicePipelineDiagnostics.DiagnosticLogEntry>
    ): String {
        val sb = StringBuilder()
        sb.appendLine("=== ZARA AI VOICE DIAGNOSTICS ERROR REPORT ===")
        sb.appendLine("App: ${snapshot.appVersion}")
        sb.appendLine("Device: ${snapshot.deviceInfo}")
        sb.appendLine()
        sb.appendLine("=== PIPELINE STATUS ===")
        sb.appendLine("Microphone Permission: ${snapshot.micPermission}")
        sb.appendLine("Microphone Hardware: ${snapshot.micHardware}")
        sb.appendLine("Wake-Word Engine: ${snapshot.wakeWordStatus}")
        sb.appendLine("Gemini Live WebSocket: ${snapshot.geminiStatus}")
        sb.appendLine("Network Connectivity: ${snapshot.networkStatus}")
        sb.appendLine("Round-Trip Latency: ${snapshot.latency}")
        sb.appendLine()
        sb.appendLine("=== DETECTED ERROR ===")
        val errorSummary = resolveDisplayErrorText(lastError, lastCrashTrace, snapshot.geminiStatus, logs)
        if (lastErrorCode.isNotBlank() && isRealErrorMessage(lastError)) {
            sb.appendLine("Code: $lastErrorCode")
        }
        sb.appendLine(errorSummary)

        if (lastCrashTrace.isNotBlank()) {
            sb.appendLine()
            sb.appendLine("=== LAST CRASH TRACE ===")
            sb.appendLine(lastCrashTrace.trim())
        }

        if (logs.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("=== RECENT TELEMETRY LOGS ===")
            for (entry in logs.take(20)) {
                sb.appendLine("[${entry.formattedTime}] [${entry.requestId}] [${entry.stage}] ${entry.message}")
            }
        }
        return sb.toString().trimEnd()
    }

    fun buildLogsReport(
        lastCrashTrace: String,
        logs: List<VoicePipelineDiagnostics.DiagnosticLogEntry>
    ): String {
        val sb = StringBuilder()
        if (lastCrashTrace.isNotBlank()) {
            sb.appendLine("=== LAST CRASH TRACE ===")
            sb.appendLine(lastCrashTrace.trim())
            sb.appendLine()
        }
        sb.appendLine("=== STRUCTURED TELEMETRY LOGS ===")
        if (logs.isEmpty()) {
            sb.appendLine("Waiting for voice pipeline events...")
        } else {
            for (entry in logs.take(30)) {
                sb.appendLine("[${entry.formattedTime}] [${entry.requestId}] [${entry.stage}]")
                sb.appendLine(entry.message)
                sb.appendLine()
            }
        }
        return sb.toString().trimEnd()
    }
}
