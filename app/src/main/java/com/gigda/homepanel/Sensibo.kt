package com.gigda.homepanel

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class AcUnit(
    val id: String,
    val name: String,
    val on: Boolean,
    val mode: String,
    val target: Int,
    val fan: String,
    val unit: String,
    val temp: Double?,
    val humidity: Double?
)

object Sensibo {
    private const val BASE = "https://home.sensibo.com/api/v2"

    private fun call(method: String, path: String, key: String, body: String? = null): String {
        val sep = if (path.contains('?')) "&" else "?"
        val c = URL("$BASE$path${sep}apiKey=$key").openConnection() as HttpURLConnection
        c.requestMethod = method
        c.connectTimeout = 8000
        c.readTimeout = 8000
        if (body != null) {
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { it.write(body.toByteArray()) }
        }
        val code = c.responseCode
        val text = (if (code in 200..299) c.inputStream else c.errorStream)
            ?.bufferedReader()?.use { it.readText() } ?: ""
        c.disconnect()
        if (code !in 200..299) throw RuntimeException("HTTP $code")
        return text
    }

    suspend fun list(key: String): List<AcUnit> = withContext(Dispatchers.IO) {
        val arr = JSONObject(call("GET", "/users/me/pods?fields=*", key)).getJSONArray("result")
        (0 until arr.length()).map { i ->
            val p = arr.getJSONObject(i)
            val st = p.optJSONObject("acState") ?: JSONObject()
            val m = p.optJSONObject("measurements") ?: JSONObject()
            val room = p.optJSONObject("room")
            AcUnit(
                id = p.getString("id"),
                name = room?.optString("name").orEmpty().ifBlank { "מזגן" },
                on = st.optBoolean("on", false),
                mode = st.optString("mode", "cool"),
                target = st.optInt("targetTemperature", 24),
                fan = st.optString("fanLevel", ""),
                unit = st.optString("temperatureUnit", "C"),
                temp = if (m.has("temperature")) m.optDouble("temperature") else null,
                humidity = if (m.has("humidity")) m.optDouble("humidity") else null
            )
        }
    }

    suspend fun set(key: String, u: AcUnit) = withContext(Dispatchers.IO) {
        val st = JSONObject()
            .put("on", u.on)
            .put("mode", u.mode)
            .put("targetTemperature", u.target)
            .put("temperatureUnit", u.unit)
        if (u.fan.isNotBlank()) st.put("fanLevel", u.fan)
        call("POST", "/pods/${u.id}/acStates", key, JSONObject().put("acState", st).toString())
        Unit
    }
}
