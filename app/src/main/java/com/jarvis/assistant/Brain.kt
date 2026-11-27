package com.jarvis.assistant

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Step 3: the brain. Talks to the Gemini REST API. Runs on a background thread. */
class Brain(private val mem: MemoryStore) {

    /** Returns (ok, text). When ok is false the text is an error message to read out. */
    fun ask(text: String): Pair<Boolean, String> {
        val key = mem.key()
        if (key.isBlank()) {
            return Pair(false, "Sir, API key missing. Settings kholo aur Gemini key daalo.")
        }

        val facts = mem.facts()
        val sys = buildString {
            append("You are MAX, a calm, witty, loyal voice assistant. ")
            append("Reply in the same language the user speaks (Hindi, English or Hinglish). ")
            append("Your answer is spoken aloud, so keep it to one to three short sentences. ")
            append("No markdown, no lists, no emojis.")
            if (facts.isNotEmpty()) {
                append(" Things the user asked you to remember: ")
                append(facts.joinToString("; "))
                append(".")
            }
        }

        val contents = JSONArray()
        for ((role, t) in mem.history()) contents.put(turn(role, t))
        contents.put(turn("user", text))

        val body = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", sys))))
            .put("contents", contents)
            .put("generationConfig", JSONObject().put("maxOutputTokens", 300).put("temperature", 0.8))

        return try {
            val url = URL("https://generativelanguage.googleapis.com/v1beta/models/${mem.model()}:generateContent")
            val c = url.openConnection() as HttpURLConnection
            c.requestMethod = "POST"
            c.connectTimeout = 15000
            c.readTimeout = 30000
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.setRequestProperty("x-goog-api-key", key)
            c.outputStream.use { it.write(body.toString().toByteArray()) }

            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val resp = stream?.bufferedReader()?.use { it.readText() } ?: ""
            c.disconnect()

            if (code !in 200..299) {
                val msg = try {
                    JSONObject(resp).getJSONObject("error").getString("message")
                } catch (e: Exception) {
                    "HTTP $code"
                }
                Pair(false, "Sir, server ne error diya. $msg")
            } else {
                val out = JSONObject(resp)
                    .getJSONArray("candidates").getJSONObject(0)
                    .getJSONObject("content").getJSONArray("parts")
                    .getJSONObject(0).getString("text").trim()
                Pair(true, out)
            }
        } catch (e: Exception) {
            Pair(false, "Sir, network ya response mein dikkat hai. Internet check karo.")
        }
    }

    private fun turn(role: String, text: String): JSONObject =
        JSONObject().put("role", role).put("parts", JSONArray().put(JSONObject().put("text", text)))
}
