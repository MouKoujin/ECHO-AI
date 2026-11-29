package com.echoai.app

import android.content.Context
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

data class ChatLine(val role: String, val content: String)

object AiEngine {
    private val http = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun online(
        endpoint: String,
        apiKey: String,
        model: String,
        systemPrompt: String,
        history: List<ChatLine>
    ): String = withContext(Dispatchers.IO) {
        require(endpoint.isNotBlank()) { "Enter an API endpoint in Settings." }
        require(apiKey.isNotBlank()) { "Enter your provider API key in Settings." }
        require(model.isNotBlank()) { "Enter a model name in Settings." }

        val messages = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", systemPrompt))
            history.takeLast(30).forEach {
                put(JSONObject().put("role", it.role).put("content", it.content))
            }
        }
        val body = JSONObject()
            .put("model", model)
            .put("messages", messages)
            .put("temperature", 0.9)
            .put("stream", false)
            .toString()
            .toRequestBody("application/json; charset=utf-8".toMediaType())

        val url = endpoint.trimEnd('/') + "/chat/completions"
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $apiKey")
            .header("Content-Type", "application/json")
            .post(body)
            .build()

        http.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val detail = runCatching { JSONObject(raw).optString("error", raw) }.getOrDefault(raw)
                error("Provider error ${response.code}: $detail")
            }
            val json = JSONObject(raw)
            json.getJSONArray("choices")
                .getJSONObject(0)
                .getJSONObject("message")
                .getString("content")
        }
    }

    suspend fun offline(context: Context, modelFile: File, prompt: String): String =
        withContext(Dispatchers.IO) {
            require(modelFile.exists()) { "Import a compatible offline .task model in Settings first." }
            val options = LlmInference.LlmInferenceOptions.builder()
                .setModelPath(modelFile.absolutePath)
                .setMaxTokens(768)
                .setTopK(40)
                .setTemperature(0.9f)
                .build()
            val inference = LlmInference.createFromOptions(context, options)
            try {
                inference.generateResponse(prompt)
            } finally {
                inference.close()
            }
        }
}
