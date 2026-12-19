package com.yugahashimoto.andcode.runtime.local

/** JSON keys on a tool part's state used by subagent cards across runtimes. */
object SubagentPartState {
    const val SUBAGENT_PARTS_STATE_KEY = "subagent_parts"
    const val SUBAGENT_AGENT_ID_STATE_KEY = "subagent_agent_id"
    const val SUBAGENT_MODEL_STATE_KEY = "subagent_model"
    const val SUBAGENT_TYPE_STATE_KEY = "subagent_type"

    fun isSubagentToolName(name: String?): Boolean = name == "Task" || name == "Agent"
}
