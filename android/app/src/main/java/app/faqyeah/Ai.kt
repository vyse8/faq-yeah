package app.faqyeah

import org.json.JSONArray
import org.json.JSONObject

/** One question to the service the person chose, with their own key. Nothing is sent anywhere until they set this up. */
object Ai {
    class Problem(message: String) : Exception(message)
    fun ask(kind: String, key: String, model: String, base: String, system: String, user: String): String = try {
        if (kind == "openai") {
            val body = JSONObject().put("model", model).put("messages", JSONArray().put(JSONObject().put("role", "system").put("content", system)).put(JSONObject().put("role", "user").put("content", user)))
            openai(Net.post(base.trimEnd('/') + "/chat/completions", body.toString(), if (key.isEmpty()) emptyMap() else mapOf("Authorization" to "Bearer $key")))
        } else {
            val part = { t: String -> JSONObject().put("parts", JSONArray().put(JSONObject().put("text", t))) }
            val body = JSONObject().put("systemInstruction", part(system)).put("contents", JSONArray().put(part(user).put("role", "user")))
            gemini(Net.post("https://generativelanguage.googleapis.com/v1beta/models/${Net.enc(model)}:generateContent", body.toString(), mapOf("x-goog-api-key" to key)))
        }
    } catch (e: Net.Status) {
        throw Problem(when (e.code) { 400, 401, 403 -> "The service did not accept that key or model. Check them in Setup."; 404 -> "The service has no model by that name. Check it in Setup."; 429 -> "You have reached the service's limit for now. Try again later."; else -> "The service had a problem (${e.code}). Try again in a moment." })
    } catch (e: java.io.IOException) { throw Problem("No connection to the service right now.") }

    fun gemini(json: String): String {
        val parts = JSONObject(json).optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts") ?: throw Problem("The service gave no answer to that.")
        return (0 until parts.length()).map { parts.getJSONObject(it) }.filterNot { it.optBoolean("thought") }.joinToString("") { it.optString("text") }.trim().ifEmpty { throw Problem("The service gave no answer to that.") }
    }
    fun openai(json: String): String = JSONObject(json).optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")?.optString("content")?.trim()?.ifEmpty { null } ?: throw Problem("The service gave no answer to that.")
}
