package com.nova.assistant

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

object CloudClient {

    private const val BASE_URL =
        "https://nova-cloud-zt7b.onrender.com"

    /** token is the server's NOVA_TOKEN. It is never stored in the source code. */
    suspend fun plan(
        token: String,
        command: String,
        currentApp: String = "",
        screenText: String = ""
    ): String = withContext(Dispatchers.IO) {

        val url = URL("$BASE_URL/v1/agent/plan")

        val connection = url.openConnection() as HttpURLConnection

        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 15000
            connection.readTimeout = 60000
            connection.doOutput = true

            connection.setRequestProperty(
                "Content-Type",
                "application/json"
            )
            connection.setRequestProperty("Authorization", "Bearer $token")

            val json = """
                {
                  "session_id": "nova-mobile",
                  "command": ${jsonString(command)},
                  "current_app": ${jsonString(currentApp)},
                  "screen_text": ${jsonString(screenText)},
                  "accessibility_nodes": []
                }
            """.trimIndent()

            connection.outputStream.use { output ->
                output.write(json.toByteArray(Charsets.UTF_8))
            }

            val responseCode = connection.responseCode

            val stream =
                if (responseCode in 200..299) {
                    connection.inputStream
                } else {
                    connection.errorStream
                }

            val response = stream?.bufferedReader()?.use {
                it.readText()
            } ?: ""

            if (responseCode !in 200..299) {
                throw Exception(
                    "Cloud error $responseCode: $response"
                )
            }

            response

        } finally {
            connection.disconnect()
        }
    }

    private fun jsonString(value: String): String {
        return buildString {
            append('"')

            value.forEach { char ->
                when (char) {
                    '\\' -> append("\\\\")
                    '"' -> append("\\\"")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    else -> append(char)
                }
            }

            append('"')
        }
    }
}
