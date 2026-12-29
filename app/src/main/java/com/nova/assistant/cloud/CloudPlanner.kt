package com.nova.assistant.cloud

import android.util.Base64
import com.nova.assistant.agent.Decision
import com.nova.assistant.agent.PlanRequest
import com.nova.assistant.agent.Planner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** token is the server's NOVA_TOKEN, typed by the user. It is never in the source code. */
class CloudPlanner(private val token: String) : Planner {

    override suspend fun next(request: PlanRequest): Decision = withContext(Dispatchers.IO) {
        val connection = URL("$BASE_URL/v1/agent/plan").openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 30_000
            connection.readTimeout = 90_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Authorization", "Bearer $token")
            connection.outputStream.use { it.write(toJson(request).toString().toByteArray()) }

            val code = connection.responseCode
            if (code !in 200..299) {
                val detail = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                throw IllegalStateException(explain(code, detail))
            }
            DecisionParser.parse(connection.inputStream.bufferedReader().use { it.readText() })
        } finally {
            connection.disconnect()
        }
    }

    private fun explain(code: Int, detail: String): String {
        val upstream = runCatching { JSONObject(detail).optInt("upstream_status") }.getOrDefault(0)
        return when {
            code == 401 -> "Token தப்பா இருக்கு. NOVA setup-ல சரியா போடுங்க."
            code == 429 -> "ரொம்ப வேகமா கேட்குறோம், கொஞ்சம் நேரம் கழிச்சு சொல்லுங்க."
            upstream != 0 -> "AI service error $upstream."
            else -> "Cloud error $code."
        }
    }

    private fun toJson(request: PlanRequest): JSONObject {
        val nodes = JSONArray()
        request.screen.nodes.forEach { node ->
            nodes.put(JSONObject().apply {
                put("id", node.id)
                put("label", node.label)
                put("role", node.role)
                node.viewId?.let { put("view_id", it) }
                node.checked?.let { put("checked", it) }
                if (node.clickable) put("clickable", true)
                if (node.editable) put("editable", true)
                if (node.scrollable) put("scrollable", true)
                if (!node.enabled) put("enabled", false)
            })
        }
        return JSONObject().apply {
            put("session_id", "nova-mobile")
            put("command", request.goal)
            put("current_app", request.screen.packageName)
            put("accessibility_nodes", nodes)
            put("history", JSONArray(request.history))
            put("installed_apps", JSONArray(request.installedApps))
            request.screenshot?.let { put("screenshot_base64", Base64.encodeToString(it, Base64.NO_WRAP)) }
        }
    }

    private companion object {
        const val BASE_URL = "https://nova-cloud-zt7b.onrender.com"
    }
}
