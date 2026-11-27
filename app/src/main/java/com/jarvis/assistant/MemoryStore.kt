package com.jarvis.assistant

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Step 7: small local memory. Settings, remembered facts and the last few chat turns. */
class MemoryStore(ctx: Context) {
    private val sp = ctx.getSharedPreferences("jarvis_mem", Context.MODE_PRIVATE)

    fun key(): String = sp.getString("api_key", "") ?: ""
    fun model(): String = sp.getString("model", "gemini-2.0-flash") ?: "gemini-2.0-flash"

    fun setKey(k: String) {
        if (k.isNotBlank()) sp.edit().putString("api_key", k.trim()).apply()
    }

    fun setModel(m: String) {
        if (m.isNotBlank()) sp.edit().putString("model", m.trim()).apply()
    }

    fun facts(): List<String> {
        val arr = JSONArray(sp.getString("facts", "[]"))
        return List(arr.length()) { arr.getString(it) }
    }

    fun addFact(f: String) {
        val arr = JSONArray(sp.getString("facts", "[]"))
        arr.put(f.trim())
        val trimmed = JSONArray()
        val start = maxOf(0, arr.length() - 40)
        for (i in start until arr.length()) trimmed.put(arr.get(i))
        sp.edit().putString("facts", trimmed.toString()).apply()
    }

    /** Returns (role, text) pairs, role is "user" or "model". */
    fun history(): List<Pair<String, String>> {
        val arr = JSONArray(sp.getString("hist", "[]"))
        return List(arr.length()) {
            val o = arr.getJSONObject(it)
            Pair(o.getString("r"), o.getString("t"))
        }
    }

    fun addTurn(role: String, text: String) {
        val arr = JSONArray(sp.getString("hist", "[]"))
        arr.put(JSONObject().put("r", role).put("t", text))
        val trimmed = JSONArray()
        val start = maxOf(0, arr.length() - 12)
        for (i in start until arr.length()) trimmed.put(arr.get(i))
        sp.edit().putString("hist", trimmed.toString()).apply()
    }

    fun clearAll() {
        sp.edit().putString("facts", "[]").putString("hist", "[]").apply()
    }
}
