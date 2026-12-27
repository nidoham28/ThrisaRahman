package com.naira.assistant.tool.database

import android.content.Context
import com.naira.assistant.core.database.alarm.AlarmRepository
import com.naira.assistant.core.tools.executor.AlarmToolExecutor
import com.naira.assistant.tool.domain.callback.AlarmStore
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.put

class AndroidAlarmStore(
    private val context: Context,
    private val repository: AlarmRepository,
) : AlarmStore {

    override suspend fun execute(action: String, arguments: JsonObject) =
        when (action) {
            "create_alarms" -> AlarmToolExecutor.executeCreateAlarm(
                arguments,
                context,
                repository,
            )
            "read_alarms" -> AlarmToolExecutor.executeGetAlarm(
                arguments,
                repository,
            )
            "update_alarms" -> AlarmToolExecutor.executeUpdateAlarm(
                arguments,
                context,
                repository,
            )
            "delete_alarms" -> AlarmToolExecutor.executeDeleteAlarm(
                arguments,
                repository,
            )
            "list_alarms" -> AlarmToolExecutor.executeListAlarms(
                arguments,
                repository,
            )
            "set_timers" -> AlarmToolExecutor.executeSetTimer(
                arguments,
                context,
            )
            "show_alarms" -> AlarmToolExecutor.executeShowAlarms(context)
            else -> buildJsonObject {
                put("success", false)
                put("error", "Unknown alarm action.")
            }
        }
}
