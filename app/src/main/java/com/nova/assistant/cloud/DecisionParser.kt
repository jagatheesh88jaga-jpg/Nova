package com.nova.assistant.cloud

import com.nova.assistant.agent.ActionType
import com.nova.assistant.agent.AgentStep
import com.nova.assistant.agent.Decision
import org.json.JSONObject

/** Only a known, structured action is ever executed. Anything else is an error. */
object DecisionParser {

    fun parse(body: String): Decision {
        val plan = JSONObject(body).getJSONObject("plan")
        val message = plan.getString("message")
        val first = plan.getJSONArray("steps").optJSONObject(0) ?: return Decision(message, null)
        fun string(key: String) = if (first.isNull(key)) null else first.getString(key)
        val name = first.getString("action")
        val action = ActionType.values().firstOrNull { it.name == name }
            ?: throw IllegalArgumentException("Unknown action: $name")
        return Decision(
            message,
            AgentStep(
                action = action,
                target = string("target"),
                value = string("value"),
                expectedResult = first.optString("expected_result"),
                timeoutMs = first.optLong("timeout_ms", 5000),
                maxRetries = first.optInt("max_retries", 2),
                needsConfirmation = first.optBoolean("needs_confirmation", false)
            )
        )
    }
}
