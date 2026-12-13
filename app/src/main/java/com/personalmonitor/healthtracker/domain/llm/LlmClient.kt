package com.personalmonitor.healthtracker.domain.llm

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL

/**
 * 一次 HTTP 请求的结果。`transportError` 非空表示根本没拿到响应。
 */
data class HttpResult(
    val code: Int,
    val body: String?,
    val transportError: String? = null,
)

interface HttpTransport {
    fun post(
        url: String,
        headers: Map<String, String>,
        body: String,
    ): HttpResult
}

sealed interface LlmOutcome {
    data class Content(
        val text: String,
    ) : LlmOutcome

    data class Error(
        val message: String,
    ) : LlmOutcome
}

/**
 * 用 JDK 自带的 HttpURLConnection 发 JSON POST，避免额外网络库。
 */
class UrlConnectionTransport(
    private val connectTimeoutMs: Int = 15_000,
    private val readTimeoutMs: Int = 60_000,
) : HttpTransport {
    override fun post(
        url: String,
        headers: Map<String, String>,
        body: String,
    ): HttpResult {
        var connection: HttpURLConnection? = null
        try {
            connection = URL(url).openConnection() as HttpURLConnection
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.connectTimeout = connectTimeoutMs
            connection.readTimeout = readTimeoutMs
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            for ((name, value) in headers) {
                connection.setRequestProperty(name, value)
            }
            connection.outputStream.use { output ->
                output.write(body.toByteArray(Charsets.UTF_8))
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            return HttpResult(code, text)
        } catch (_: SocketTimeoutException) {
            return HttpResult(-1, null, "请求超时，请检查网络或接口地址")
        } catch (e: Exception) {
            return HttpResult(-1, null, e.message ?: "网络请求失败")
        } finally {
            connection?.disconnect()
        }
    }
}

/**
 * OpenAI 兼容的 chat/completions 客户端：把原始文本交给模型抽取成 JSON。
 */
class LlmClient(
    private val config: LlmConfig,
    private val transport: HttpTransport = UrlConnectionTransport(),
) {
    suspend fun extract(
        rawText: String,
        quickFill: Boolean = false,
    ): LlmOutcome =
        withContext(Dispatchers.IO) {
            if (!config.isComplete) {
                return@withContext LlmOutcome.Error("请先在设置中完成大模型配置")
            }
            if (rawText.isBlank()) {
                return@withContext LlmOutcome.Error("请先输入要解析的文本")
            }
            val url = config.chatCompletionsUrl()
            if (url.isBlank()) {
                return@withContext LlmOutcome.Error("接口地址无效")
            }
            val result =
                transport.post(
                    url,
                    mapOf(
                        "Authorization" to "Bearer " + config.apiKey,
                        "Accept" to "application/json",
                    ),
                    LlmWire.buildRequestBody(
                        config.model,
                        LlmPrompts.EXTRACT_SYSTEM,
                        LlmPrompts.buildUserMessage(rawText, System.currentTimeMillis(), quickFill),
                    ),
                )
            val transportError = result.transportError
            if (transportError != null) {
                return@withContext LlmOutcome.Error(transportError)
            }
            val code = result.code
            if (code !in 200..299) {
                val apiMessage = LlmWire.parseErrorMessage(result.body)
                val message =
                    when (code) {
                        401 -> "鉴权失败（HTTP $code），请检查 API Key"
                        429 -> "请求过于频繁（HTTP 429），请稍后再试"
                        403 -> "鉴权失败（HTTP $code），请检查 API Key"
                        404 -> "接口不存在（HTTP 404），请检查接口地址是否包含 /v1"
                        else -> "请求失败（HTTP $code）" + (apiMessage?.let { "：$it" } ?: "")
                    }
                return@withContext LlmOutcome.Error(message)
            }
            val body = result.body
            if (body.isNullOrBlank()) {
                return@withContext LlmOutcome.Error("接口返回内容为空")
            }
            val content =
                LlmWire.parseContent(body)
                    ?: return@withContext LlmOutcome.Error("接口返回结构不符合预期，请确认填写的是 OpenAI 兼容地址")
            LlmOutcome.Content(content)
        }
}
