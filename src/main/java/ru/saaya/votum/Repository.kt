package ru.saaya.votum

import android.content.SharedPreferences
import org.json.JSONObject
import votum.Poll
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

class Repository(private val prefs: SharedPreferences) {
    var server: String
        get() = prefs.getString("server", "").orEmpty()
        set(value) { prefs.edit().putString("server", value).apply() }

    private val id = prefs.getString("id", null) ?: UUID.randomUUID().toString().also {
        prefs.edit().putString("id", it).apply()
    }
    private val historyKey get() = "history:$server"
    fun history() = JSONObject(prefs.getString(historyKey, "{}")!!)

    fun request(action: String, body: JSONObject): JSONObject {
        val result = if (server.isEmpty()) local(action, body) else remote(action, body)
        val history = history().put(result.getString("code"), result.getString("question"))
        prefs.edit().putString(historyKey, history.toString()).apply()
        return result
    }

    private fun local(action: String, body: JSONObject): JSONObject {
        var code = body.optString("code")
        val poll = if (action == "create") {
            do { code = (100000..999999).random().toString() } while (prefs.contains(code))
            val items = body.getJSONArray("options")
            Poll(body.getString("question"), List(items.length()) { items.getString(it) })
        } else {
            Poll(JSONObject(prefs.getString(code, null) ?: error("Опрос не найден")))
        }
        val voter = UUID.randomUUID().toString()
        if (action == "vote") poll.vote(body.getInt("index"), voter)
        prefs.edit().putString(code, poll.save()).apply()
        return poll.result(code, voter)
    }

    private fun remote(action: String, body: JSONObject): JSONObject {
        val data = body.put("voter", id).toString().toByteArray()
        val connection = URL("$server/$action").openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 6000
            connection.readTimeout = 6000
            connection.requestMethod = "POST"
            connection.setRequestProperty("Content-Type", "application/json")
            connection.doOutput = true
            connection.setFixedLengthStreamingMode(data.size)
            connection.outputStream.use { it.write(data) }
            if (connection.responseCode == 400) {
                error(connection.errorStream.bufferedReader().use { it.readText().take(120) })
            }
            return JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        } finally {
            connection.disconnect()
        }
    }
}
