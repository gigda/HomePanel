package com.gigda.homepanel

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.InetSocketAddress
import java.net.Socket

data class Extra(val name: String, val url: String)
data class AppTile(val label: String, val pkg: String)

data class Config(
    val localHost: String = "",
    val remoteHost: String = "",
    val localPort: Int = 554,
    val remotePort: Int = 554,
    val user: String = "admin",
    val pass: String = "",
    val preset: String = "HIK",
    val channels: Int = 4,
    val customTemplate: String = "rtsp://{user}:{pass}@{host}:{port}/ch{ch}/{sub}",
    val extras: List<Extra> = emptyList(),
    val sensiboKey: String = "",
    val tiles: List<AppTile> = emptyList()
)

const val TPL_HIK = "rtsp://{user}:{pass}@{host}:{port}/Streaming/Channels/{ch}0{s}"
const val TPL_DAHUA = "rtsp://{user}:{pass}@{host}:{port}/cam/realmonitor?channel={ch}&subtype={sub}"

object Store {
    private const val FILE = "homepanel"
    private const val KEY = "config"

    fun load(ctx: Context): Config {
        val raw = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, null)
            ?: return Config()
        return try {
            val o = JSONObject(raw)
            val arr = o.optJSONArray("extras") ?: JSONArray()
            val tl = o.optJSONArray("tiles") ?: JSONArray()
            Config(
                localHost = o.optString("localHost"),
                remoteHost = o.optString("remoteHost"),
                localPort = o.optInt("localPort", 554),
                remotePort = o.optInt("remotePort", 554),
                user = o.optString("user", "admin"),
                pass = o.optString("pass"),
                preset = o.optString("preset", "HIK"),
                channels = o.optInt("channels", 4),
                customTemplate = o.optString("customTemplate", Config().customTemplate),
                extras = (0 until arr.length()).map {
                    val e = arr.getJSONObject(it)
                    Extra(e.optString("name"), e.optString("url"))
                },
                sensiboKey = o.optString("sensiboKey"),
                tiles = (0 until tl.length()).map {
                    val e = tl.getJSONObject(it)
                    AppTile(e.optString("label"), e.optString("pkg"))
                }
            )
        } catch (e: Exception) {
            Config()
        }
    }

    fun save(ctx: Context, c: Config) {
        val o = JSONObject()
            .put("localHost", c.localHost).put("remoteHost", c.remoteHost)
            .put("localPort", c.localPort).put("remotePort", c.remotePort)
            .put("user", c.user).put("pass", c.pass)
            .put("preset", c.preset).put("channels", c.channels)
            .put("customTemplate", c.customTemplate)
            .put("sensiboKey", c.sensiboKey)
            .put("extras", JSONArray().also { a ->
                c.extras.forEach { a.put(JSONObject().put("name", it.name).put("url", it.url)) }
            })
            .put("tiles", JSONArray().also { a ->
                c.tiles.forEach { a.put(JSONObject().put("label", it.label).put("pkg", it.pkg)) }
            })
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY, o.toString()).apply()
    }
}

data class Cam(val name: String, val subUrl: String, val mainUrl: String)

data class Resolved(val cams: List<Cam>, val mode: String)

private fun reachable(host: String, port: Int): Boolean = try {
    Socket().use { it.connect(InetSocketAddress(host, port), 1500) }
    true
} catch (e: Exception) {
    false
}

private fun buildUrl(c: Config, host: String, port: Int, ch: Int, main: Boolean): String {
    val tpl = when (c.preset) {
        "HIK" -> TPL_HIK
        "DAHUA" -> TPL_DAHUA
        else -> c.customTemplate
    }
    return tpl
        .replace("{user}", Uri.encode(c.user))
        .replace("{pass}", Uri.encode(c.pass))
        .replace("{host}", host)
        .replace("{port}", port.toString())
        .replace("{ch}", ch.toString())
        .replace("{sub}", if (main) "0" else "1")
        .replace("{s}", if (main) "1" else "2")
}

/** Picks the home address when reachable, otherwise the remote address. */
suspend fun resolve(c: Config): Resolved = withContext(Dispatchers.IO) {
    val atHome = c.localHost.isNotBlank() && reachable(c.localHost, c.localPort)
    val host = if (atHome) c.localHost else c.remoteHost.ifBlank { c.localHost }
    val port = if (atHome) c.localPort else c.remotePort
    val cams = mutableListOf<Cam>()
    if (host.isNotBlank()) {
        for (ch in 1..c.channels) {
            cams += Cam(
                "מצלמה $ch",
                buildUrl(c, host, port, ch, false),
                buildUrl(c, host, port, ch, true)
            )
        }
    }
    c.extras.filter { it.url.isNotBlank() }.forEach {
        cams += Cam(it.name.ifBlank { "מצלמה" }, it.url, it.url)
    }
    Resolved(cams, if (atHome) "ברשת הבית" else "מרחוק")
}
