package com.volkangercek.asistan

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class Message(val role: String, val text: String)

object ClaudeClient {
    private const val SYSTEM =
        "Sen Jarvis adında sesli bir asistansın. Kullanıcıyla Türkçe konuş. " +
        "Cevapların sesli okunacak: kısa, doğal ve sade ol; markdown, liste ve emoji kullanma. " +
        "İnternete veya telefonun işlevlerine erişimin yok; bunu gerektiren bir şey istenirse söyle."

    /** Ağ çağrısı yapar; ana iş parçacığında çağırmayın. */
    fun ask(apiKey: String, history: List<Message>): String {
        val messages = JSONArray()
        history.forEach {
            messages.put(JSONObject().put("role", it.role).put("content", it.text))
        }
        val body = JSONObject()
            .put("model", "claude-haiku-5-5")
            .put("max_tokens", 2048)
            .put("system", SYSTEM)
            .put("messages", messages)

        val conn = URL("https://api.anthropic.com/v1/messages").openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 15_000
            conn.readTimeout = 60_000
            conn.doOutput = true
            conn.setRequestProperty("content-type", "application/json")
            conn.setRequestProperty("x-api-key", apiKey)
            conn.setRequestProperty("anthropic-version", "2023-06-01")
            conn.outputStream.use { it.write(body.toString().toByteArray()) }

            val code = conn.responseCode
            if (code !in 200..299) {
                val detail = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                val message = runCatching {
                    JSONObject(detail).getJSONObject("error").getString("message")
                }.getOrDefault(detail)
                error("API hatası $code: $message")
            }

            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val content = json.getJSONArray("content")
            val answer = (0 until content.length())
                .map { content.getJSONObject(it) }
                .filter { it.getString("type") == "text" }
                .joinToString(" ") { it.getString("text") }
                .trim()
            return answer.ifEmpty { "Buna cevap veremedim." }
        } finally {
            conn.disconnect()
        }
    }
}
