package com.jarvis.assistant.network

import android.util.Base64
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * High-reliability REST client for Gemini generateContent API.
 * Used for text chat and as an ultra-fast fallback whenever Gemini Live WebSocket encounters
 * timeouts, connection drops, or model errors, guaranteeing Zara always generates a response.
 */
object GeminiRestClient {
    private const val TAG = "GeminiRestClient"
    private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private fun resolveRestTextModel(model: String): String {
        val cleanModel = model.removePrefix("models/").trim()
        return when {
            cleanModel.isBlank() ||
            cleanModel.contains("live", ignoreCase = true) ||
            cleanModel.contains("agent", ignoreCase = true) ||
            cleanModel.contains("tts", ignoreCase = true) -> "gemini-3.8-flash"
            else -> cleanModel
        }
    }

    suspend fun generateContent(
        apiKey: String,
        prompt: String,
        systemInstruction: String? = null,
        model: String = "gemini-3.8-flash",
        history: List<Pair<String, String>> = emptyList()
    ): Result<String> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Gemini API key is missing"))
        }
        if (prompt.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Prompt is empty"))
        }

        val contentsArray = JSONArray().apply {
            for ((userMsg, assistantReply) in history.takeLast(6)) {
                if (userMsg.isNotBlank() && !userMsg.startsWith("[Non-Owner")) {
                    put(JSONObject().apply {
                        put("role", "user")
                        put("parts", JSONArray().put(JSONObject().put("text", userMsg)))
                    })
                }
                if (assistantReply.isNotBlank() &&
                    assistantReply != "(Audio response)" &&
                    assistantReply != "Thinking..."
                ) {
                    put(JSONObject().apply {
                        put("role", "model")
                        put("parts", JSONArray().put(JSONObject().put("text", assistantReply)))
                    })
                }
            }
            put(JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().put(JSONObject().put("text", prompt)))
            })
        }

        executeGenerateContent(apiKey, contentsArray, systemInstruction, resolveRestTextModel(model))
    }

    /**
     * Generates a text reply directly from captured 16kHz mono PCM audio using Gemini multimodal
     * understanding. Ensures Tamil, Tanglish, and English voice turns always get a real answer
     * even when offline Vosk (en-US) produces no transcript and Gemini Live WebSocket is unavailable.
     */
    suspend fun generateContentFromAudio(
        apiKey: String,
        pcm16kAudio: ByteArray,
        systemInstruction: String? = null,
        model: String = "gemini-3.8-flash"
    ): Result<String> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Gemini API key is missing"))
        }
        if (pcm16kAudio.size < 320) {
            return@withContext Result.failure(IllegalArgumentException("Audio buffer is empty"))
        }

        val wavBytes = wrapPcmInWav(pcm16kAudio, sampleRate = 16000, channels = 1)
        val audioBase64 = Base64.encodeToString(wavBytes, Base64.NO_WRAP)

        val contentsArray = JSONArray().apply {
            put(JSONObject().apply {
                put("role", "user")
                put("parts", JSONArray().apply {
                    put(JSONObject().apply {
                        put("inlineData", JSONObject().apply {
                            put("mimeType", "audio/wav")
                            put("data", audioBase64)
                        })
                    })
                    put(JSONObject().apply {
                        put("text", "Listen to this user voice message carefully (it may be Tamil, Tanglish, Hindi, or English) and reply naturally, concisely, and warmly in the same language.")
                    })
                })
            })
        }

        executeGenerateContent(apiKey, contentsArray, systemInstruction, resolveRestTextModel(model))
    }

    private fun executeGenerateContent(
        apiKey: String,
        contentsArray: JSONArray,
        systemInstruction: String?,
        primaryModel: String
    ): Result<String> {
        val candidateModels = listOf(primaryModel, "gemini-3.8-flash", "gemini-2.5-flash").distinct()
        var lastFailure: Throwable? = null

        for (targetModel in candidateModels) {
            try {
                val url = "$BASE_URL/$targetModel:generateContent?key=$apiKey"
                val jsonBody = JSONObject().apply {
                    put("contents", contentsArray)
                    if (!systemInstruction.isNullOrBlank()) {
                        put("systemInstruction", JSONObject().apply {
                            put("parts", JSONArray().put(JSONObject().put("text", systemInstruction)))
                        })
                    }
                    put("generationConfig", JSONObject().apply {
                        if (!targetModel.contains("3.8")) {
                            put("temperature", 0.7)
                        }
                        put("maxOutputTokens", 1200)
                    })
                }

                val mediaType = "application/json; charset=utf-8".toMediaType()
                val requestBody = jsonBody.toString().toRequestBody(mediaType)
                val request = Request.Builder()
                    .url(url)
                    .post(requestBody)
                    .build()

                httpClient.newCall(request).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        Log.e(TAG, "Gemini REST error ($targetModel) HTTP ${resp.code}: $body")
                        lastFailure = IOException("HTTP ${resp.code}: $body")
                        // Retry next fallback model on 400/404 model/param errors; fail fast on 401/403 auth
                        if (resp.code == 401 || resp.code == 403) {
                            return Result.failure(lastFailure!!)
                        }
                        return@use
                    }

                    val jsonResponse = JSONObject(body)
                    val candidates = jsonResponse.optJSONArray("candidates")
                    if (candidates != null && candidates.length() > 0) {
                        val content = candidates.getJSONObject(0).optJSONObject("content")
                        val parts = content?.optJSONArray("parts")
                        if (parts != null) {
                            val sb = StringBuilder()
                            for (i in 0 until parts.length()) {
                                val part = parts.getJSONObject(i)
                                if (part.optBoolean("thought", false)) continue
                                val text = part.optString("text", "")
                                if (text.isNotEmpty()) sb.append(text)
                            }
                            val finalReply = sb.toString().trim()
                            if (finalReply.isNotBlank()) {
                                return Result.success(finalReply)
                            }
                        }
                    }
                    lastFailure = IOException("Empty response from Gemini REST API ($targetModel)")
                }
            } catch (e: Exception) {
                Log.e(TAG, "executeGenerateContent ($targetModel) exception: ${e.message}", e)
                lastFailure = e
            }
        }
        return Result.failure(lastFailure ?: IOException("Gemini REST request failed"))
    }

    /**
     * Wraps raw 16-bit Mono PCM bytes with a standard 44-byte RIFF/WAVE header.
     * If the bytes already contain a valid RIFF header, they are returned as-is.
     */
    fun wrapPcmInWav(pcmData: ByteArray, sampleRate: Int = 24000, channels: Int = 1): ByteArray {
        if (pcmData.size > 44 &&
            pcmData[0] == 'R'.code.toByte() &&
            pcmData[1] == 'I'.code.toByte() &&
            pcmData[2] == 'F'.code.toByte() &&
            pcmData[3] == 'F'.code.toByte()
        ) {
            return pcmData // Already a WAV container
        }

        val totalAudioLen = pcmData.size.toLong()
        val totalDataLen = totalAudioLen + 36
        val longSampleRate = sampleRate.toLong()
        val bitsPerSample = 16
        val byteRate = (longSampleRate * channels * bitsPerSample / 8)

        val header = ByteArray(44)
        header[0] = 'R'.code.toByte()
        header[1] = 'I'.code.toByte()
        header[2] = 'F'.code.toByte()
        header[3] = 'F'.code.toByte()
        header[4] = (totalDataLen and 0xffL).toByte()
        header[5] = ((totalDataLen shr 8) and 0xffL).toByte()
        header[6] = ((totalDataLen shr 16) and 0xffL).toByte()
        header[7] = ((totalDataLen shr 24) and 0xffL).toByte()
        header[8] = 'W'.code.toByte()
        header[9] = 'A'.code.toByte()
        header[10] = 'V'.code.toByte()
        header[11] = 'E'.code.toByte()
        header[12] = 'f'.code.toByte() // 'fmt ' chunk
        header[13] = 'm'.code.toByte()
        header[14] = 't'.code.toByte()
        header[15] = ' '.code.toByte()
        header[16] = 16 // 4 bytes: size of 'fmt ' chunk
        header[17] = 0
        header[18] = 0
        header[19] = 0
        header[20] = 1 // format = 1 (PCM)
        header[21] = 0
        header[22] = channels.toByte()
        header[23] = 0
        header[24] = (longSampleRate and 0xffL).toByte()
        header[25] = ((longSampleRate shr 8) and 0xffL).toByte()
        header[26] = ((longSampleRate shr 16) and 0xffL).toByte()
        header[27] = ((longSampleRate shr 24) and 0xffL).toByte()
        header[28] = (byteRate and 0xffL).toByte()
        header[29] = ((byteRate shr 8) and 0xffL).toByte()
        header[30] = ((byteRate shr 16) and 0xffL).toByte()
        header[31] = ((byteRate shr 24) and 0xffL).toByte()
        header[32] = (channels * bitsPerSample / 8).toByte() // block align
        header[33] = 0
        header[34] = bitsPerSample.toByte() // bits per sample
        header[35] = 0
        header[36] = 'd'.code.toByte() // 'data' chunk
        header[37] = 'a'.code.toByte()
        header[38] = 't'.code.toByte()
        header[39] = 'a'.code.toByte()
        header[40] = (totalAudioLen and 0xffL).toByte()
        header[41] = ((totalAudioLen shr 8) and 0xffL).toByte()
        header[42] = ((totalAudioLen shr 16) and 0xffL).toByte()
        header[43] = ((totalAudioLen shr 24) and 0xffL).toByte()

        val wavBytes = ByteArray(44 + pcmData.size)
        System.arraycopy(header, 0, wavBytes, 0, 44)
        System.arraycopy(pcmData, 0, wavBytes, 44, pcmData.size)
        return wavBytes
    }

    /**
     * Synthesizes speech using Gemini's native neural audio generation.
     * Returns audio bytes formatted with a standard WAV container header,
     * ready for native Android AudioTrack / MediaPlayer playback.
     */
    suspend fun synthesizeSpeech(
        apiKey: String,
        voiceName: String,
        text: String,
        model: String = "gemini-3.8-flash-tts"
    ): Result<ByteArray> = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Gemini API key is missing"))
        }
        val cleanText = text.trim()
        if (cleanText.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Text is blank"))
        }

        val cleanModel = model.removePrefix("models/").trim()
        val preferred = if (cleanModel.contains("tts")) cleanModel else "gemini-3.8-flash-tts"
        val candidateModels = listOf(
            preferred,
            "gemini-3.8-flash-tts",
            "gemini-3.8-flash-lite-tts",
            "gemini-2.5-flash-preview-tts"
        ).distinct()

        val liveVoice = com.jarvis.assistant.audio.ZaraVoicePreferenceManager.getGeminiLiveVoiceName(voiceName)
        var lastError: Throwable? = null

        for (targetModel in candidateModels) {
            try {
                val url = "$BASE_URL/$targetModel:generateContent?key=$apiKey"
                val jsonBody = JSONObject().apply {
                    put("contents", JSONArray().apply {
                        put(JSONObject().apply {
                            put("role", "user")
                            put("parts", JSONArray().put(JSONObject().put("text", cleanText)))
                        })
                    })
                    put("generationConfig", JSONObject().apply {
                        put("responseModalities", JSONArray().put("AUDIO"))
                        put("speechConfig", JSONObject().apply {
                            put("voiceConfig", JSONObject().apply {
                                put("prebuiltVoiceConfig", JSONObject().apply {
                                    put("voiceName", liveVoice)
                                })
                            })
                        })
                    })
                }

                val mediaType = "application/json; charset=utf-8".toMediaType()
                val requestBody = jsonBody.toString().toRequestBody(mediaType)
                val request = Request.Builder()
                    .url(url)
                    .post(requestBody)
                    .build()

                httpClient.newCall(request).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        Log.e(TAG, "synthesizeSpeech ($targetModel) HTTP error ${resp.code}: $body")
                        lastError = IOException("HTTP ${resp.code}: $body")
                        if (resp.code == 401 || resp.code == 403) {
                            return@withContext Result.failure(lastError!!)
                        }
                        return@use
                    }

                    val jsonResponse = JSONObject(body)
                    val candidates = jsonResponse.optJSONArray("candidates")
                    if (candidates != null && candidates.length() > 0) {
                        val parts = candidates.getJSONObject(0).optJSONObject("content")?.optJSONArray("parts")
                        if (parts != null) {
                            for (i in 0 until parts.length()) {
                                val part = parts.getJSONObject(i)
                                val inlineData = part.optJSONObject("inlineData")
                                if (inlineData != null) {
                                    val base64Data = inlineData.optString("data")
                                    if (base64Data.isNotBlank()) {
                                        val decoded = Base64.decode(base64Data, Base64.DEFAULT)
                                        val wavBytes = wrapPcmInWav(decoded, sampleRate = 24000, channels = 1)
                                        return@withContext Result.success(wavBytes)
                                    }
                                }
                            }
                        }
                    }
                    lastError = IOException("No audio content in Gemini TTS response ($targetModel)")
                }
            } catch (e: Exception) {
                Log.e(TAG, "synthesizeSpeech ($targetModel) exception: ${e.message}", e)
                lastError = e
            }
        }
        Result.failure(lastError ?: IOException("Speech synthesis failed"))
    }
}
