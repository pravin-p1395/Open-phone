package com.phoneuse.app

import com.phoneuse.i18n.tr
import com.phoneuse.model.ChatCompletionsClient
import com.phoneuse.model.ClaudeClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * The "Test" button under an API key: sends one tiny real message to the provider. A 2xx answer with a reply
 * means the key, the address and the model all work; anything else is shown with the provider's own reason.
 */
object ApiTester {
    sealed interface Result {
        data class Ok(val model: String, val reply: String) : Result
        data class Failed(val message: String) : Result
    }

    private val JSON = "application/json".toMediaType()
    private const val PROMPT = "Reply with just the word OK."
    private const val ANTHROPIC_URL = "https://api.anthropic.com/v1/messages"

    /** The Chat Completions base URL of [mode]; [compatibleBase] for the "Other" provider. Null for Claude/ChatGPT. */
    fun baseUrl(mode: AuthMode, compatibleBase: String): String? = when (mode) {
        AuthMode.API_KEY -> "https://api.openai.com/v1/"
        AuthMode.GROK -> ModelProviders.XAI_BASE_URL
        AuthMode.GEMINI -> ModelProviders.GEMINI_BASE_URL
        AuthMode.COMPATIBLE -> compatibleBase.takeIf { it.isNotBlank() }
        else -> null
    }

    suspend fun test(mode: AuthMode, baseUrl: String?, apiKey: String, chosenModel: String, http: OkHttpClient): Result =
        withContext(Dispatchers.IO) {
            val client = http.newBuilder().callTimeout(40, TimeUnit.SECONDS).readTimeout(40, TimeUnit.SECONDS).build()
            try {
                if (mode == AuthMode.CLAUDE) {
                    claude(apiKey, client)
                } else if (baseUrl == null) {
                    Result.Failed(tr("Enter the server address first", "서버 주소를 먼저 넣어 주세요"))
                } else {
                    chat(mode, baseUrl, apiKey, chosenModel, client)
                }
            } catch (e: IOException) {
                Result.Failed(tr("No internet, or the server did not answer", "인터넷이 없거나 서버가 응답하지 않아요") + " (${e.message ?: ""})")
            } catch (e: Exception) {
                Result.Failed(e.message ?: e.javaClass.simpleName)
            }
        }

    private fun chat(mode: AuthMode, baseUrl: String, apiKey: String, chosen: String, http: OkHttpClient): Result {
        val endpoint = ChatCompletionsClient.Endpoint(baseUrl, tr("The API key was refused", "API 키가 거부됐어요"))
        // A list that cannot be read (a key problem shows up in the message below) just means no model to pick from.
        val listed = runCatching { ChatCompletionsClient.listModels(endpoint, apiKey, http) }.getOrDefault(emptyList())
        val model = pickModel(mode, chosen, listed)
            ?: return Result.Failed(tr("No model found. Pick one from the model menu in the chat screen, then test again.", "모델을 찾지 못했어요. 대화 화면의 모델 메뉴에서 고른 뒤 다시 테스트해 주세요."))
        val body = buildJsonObject {
            put("model", model)
            put("messages", buildJsonArray {
                add(buildJsonObject {
                    put("role", "user")
                    put("content", PROMPT)
                })
            })
        }.toString()
        val request = Request.Builder()
            .url(baseUrl + "chat/completions")
            .apply { if (apiKey.isNotBlank()) header("Authorization", "Bearer $apiKey") }
            .post(body.toRequestBody(JSON))
            .build()
        http.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) return Result.Failed(describe(response.code, text))
            val reply = runCatching {
                Json.parseToJsonElement(text).jsonObject["choices"]!!.jsonArray[0].jsonObject["message"]!!
                    .jsonObject["content"]?.jsonPrimitive?.contentOrNull
            }.getOrNull()
            return Result.Ok(model, reply.orEmpty().trim().take(60))
        }
    }

    private fun claude(apiKey: String, http: OkHttpClient): Result {
        val model = ClaudeClient.LIGHT_MODEL
        val body = buildJsonObject {
            put("model", model)
            put("max_tokens", 16)
            put("messages", buildJsonArray {
                add(buildJsonObject {
                    put("role", "user")
                    put("content", PROMPT)
                })
            })
        }.toString()
        val request = Request.Builder()
            .url(ANTHROPIC_URL)
            .header("x-api-key", apiKey)
            .header("anthropic-version", "2023-06-01")
            .post(body.toRequestBody(JSON))
            .build()
        http.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) return Result.Failed(describe(response.code, text))
            val reply = runCatching {
                Json.parseToJsonElement(text).jsonObject["content"]!!.jsonArray[0].jsonObject["text"]?.jsonPrimitive?.contentOrNull
            }.getOrNull()
            return Result.Ok(model, reply.orEmpty().trim().take(60))
        }
    }

    /** The model the user chose if this server has it; else the provider's default; else a cheap-looking listed one. */
    private fun pickModel(mode: AuthMode, chosen: String, listed: List<String>): String? {
        val default = ModelProviders.defaultModel(mode)
        return when {
            chosen.isNotBlank() && (listed.isEmpty() || chosen in listed) -> chosen
            default.isNotBlank() && default in listed -> default
            listed.isEmpty() -> default.takeIf { it.isNotBlank() }
            else -> listed.firstOrNull { it.endsWith(":free") }
                ?: listed.firstOrNull { id -> CHEAP_HINTS.any { id.contains(it, ignoreCase = true) } }
                ?: listed.first()
        }
    }

    private val CHEAP_HINTS = listOf("mini", "flash", "small", "instant", "lite", "haiku")

    private fun describe(code: Int, body: String): String {
        val reason = runCatching {
            val error = Json.parseToJsonElement(body).jsonObject["error"]
            when (error) {
                is JsonObject -> error["message"]?.jsonPrimitive?.contentOrNull
                is JsonPrimitive -> error.contentOrNull
                else -> null
            }
        }.getOrNull() ?: body.take(200)
        val head = when (code) {
            401, 403 -> tr("The API key was refused", "API 키가 거부됐어요")
            402 -> tr("No credit left on this account", "계정에 크레딧이 없어요")
            404 -> tr("Address or model not found", "주소나 모델을 찾지 못했어요")
            429 -> tr("Too many requests, or the limit is used up", "요청이 너무 많거나 한도를 다 썼어요")
            else -> tr("The server returned an error", "서버가 오류를 돌려줬어요")
        }
        return "$head (HTTP $code)" + if (reason.isNotBlank()) ": $reason" else ""
    }
}
