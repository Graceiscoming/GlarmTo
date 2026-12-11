package com.example.glarmto.data.util

import com.example.glarmto.data.local.entity.NutritionEntity
import com.example.glarmto.data.local.entity.RoutineEntity
import com.example.glarmto.data.local.entity.WorkoutSessionEntity
import com.example.glarmto.data.local.entity.UserEntity
import com.example.glarmto.data.local.entity.WaterEntity
import com.example.glarmto.data.local.entity.WorkoutEntity

/**
 * JSON/CSV export without Android [org.json] types so the same code runs on JVM unit tests and on device.
 */
object GlarmToExport {

    /**
     * Version 2 adds the profile, XP/level, sessions, routines, set times and meal macros, so the file
     * holds everything needed to rebuild a user's data. The password (hash) is never included.
     */
    fun toJson(
        username: String,
        user: UserEntity?,
        workouts: List<WorkoutEntity>,
        nutrition: List<NutritionEntity>,
        water: List<WaterEntity>,
        sessions: List<WorkoutSessionEntity> = emptyList(),
        routines: List<RoutineEntity> = emptyList()
    ): String = buildString {
        append("{\n")
        append("  \"exportVersion\": 2,\n")
        append("  \"username\": ").append(jsonString(username)).append(",\n")
        if (user != null) {
            append("  \"user\": ").append(userToJsonString(user)).append(",\n")
        }
        append("  \"workouts\": ").append(jsonArray(workouts.map { workoutToJsonString(it) })).append(",\n")
        append("  \"nutrition\": ").append(jsonArray(nutrition.map { nutritionToJsonString(it) })).append(",\n")
        append("  \"water\": ").append(jsonArray(water.map { waterToJsonString(it) })).append(",\n")
        append("  \"sessions\": ").append(jsonArray(sessions.map { sessionToJsonString(it) })).append(",\n")
        append("  \"routines\": ").append(jsonArray(routines.map { routineToJsonString(it) }))
        append("\n}")
    }

    fun toCsv(workouts: List<WorkoutEntity>, nutrition: List<NutritionEntity>, water: List<WaterEntity>): String {
        val sb = StringBuilder()
        sb.appendLine("# GlarmTo export")
        sb.appendLine("type,id,username,dateInMillis,extras")
        workouts.forEach { w ->
            sb.appendLine(
                csvRow(
                    "workout",
                    w.id,
                    w.username,
                    w.dateInMillis,
                    "${extra(w.exerciseName)};${w.weight};${w.reps};${w.sessionId ?: ""};${w.rpe ?: ""}"
                )
            )
        }
        nutrition.forEach { n ->
            sb.appendLine(csvRow("nutrition", n.id, n.username, n.dateInMillis, "${extra(n.foodName)};${n.calories};${n.protein};${n.carbs};${n.fat}"))
        }
        water.forEach { w ->
            sb.appendLine(csvRow("water", w.id, w.username, w.dateInMillis, w.amountMl))
        }
        return sb.toString()
    }

    /**
     * A name inside the ';'-separated extras column: a backslash or ';' gets a backslash in front,
     * so a name like "Rice; extra egg" doesn't split into two fields.
     */
    private fun extra(name: String): String = name.replace("\\", "\\\\").replace(";", "\\;")

    /** One CSV line; every cell is quoted if it contains a comma, quote, or line break. */
    private fun csvRow(vararg cells: Any): String = cells.joinToString(",") { cell ->
        val s = cell.toString()
        if (s.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"${s.replace("\"", "\"\"")}\"" else s
    }

    private fun userToJsonString(u: UserEntity): String = jsonObject(
        "username" to jsonString(u.username),
        "createdAt" to u.createdAt.toString(),
        "age" to u.age.toString(),
        "isMale" to u.isMale.toString(),
        "weight" to u.weight.toString(),
        "height" to u.height.toString(),
        "goal" to jsonString(u.goal),
        "workoutDays" to u.workoutDays.toString(),
        "defaultRestSeconds" to u.defaultRestSeconds.toString(),
        "xp" to u.xp.toString(),
        "level" to u.level.toString(),
        "dailyGoal" to u.dailyGoal.toString(),
        "macroProteinPct" to u.macroProteinPct.toString(),
        "macroCarbPct" to u.macroCarbPct.toString(),
        "macroFatPct" to u.macroFatPct.toString(),
        "dailyWaterGoalMl" to u.dailyWaterGoalMl.toString()
    )

    private fun workoutToJsonString(w: WorkoutEntity): String = jsonObject(
        "id" to w.id.toString(),
        "exerciseName" to jsonString(w.exerciseName),
        "weight" to w.weight.toString(),
        "reps" to w.reps.toString(),
        "dateInMillis" to w.dateInMillis.toString(),
        "username" to jsonString(w.username),
        "sessionId" to (w.sessionId?.toString() ?: "null"),
        "rpe" to (w.rpe?.toString() ?: "null"),
        "loggedAtMillis" to w.loggedAtMillis.toString()
    )

    private fun nutritionToJsonString(n: NutritionEntity): String = jsonObject(
        "id" to n.id.toString(),
        "foodName" to jsonString(n.foodName),
        "calories" to n.calories.toString(),
        "protein" to n.protein.toString(),
        "carbs" to n.carbs.toString(),
        "fat" to n.fat.toString(),
        "dateInMillis" to n.dateInMillis.toString(),
        "username" to jsonString(n.username)
    )

    private fun sessionToJsonString(s: WorkoutSessionEntity): String = jsonObject(
        "sessionId" to s.sessionId.toString(),
        "sessionName" to jsonString(s.sessionName),
        "dateInMillis" to s.dateInMillis.toString(),
        "startTimeInMillis" to s.startTimeInMillis.toString(),
        "endTimeInMillis" to (s.endTimeInMillis?.toString() ?: "null"),
        "durationSeconds" to s.durationSeconds.toString(),
        "notes" to jsonString(s.notes),
        "exhaustionLevel" to s.exhaustionLevel.toString(),
        "satisfactionLevel" to s.satisfactionLevel.toString()
    )

    private fun routineToJsonString(r: RoutineEntity): String = jsonObject(
        "id" to r.id.toString(),
        "routineName" to jsonString(r.routineName),
        "exercises" to jsonArray(r.exercises.split('|').filter { it.isNotBlank() }.map { jsonString(it) })
    )

    private fun waterToJsonString(w: WaterEntity): String = jsonObject(
        "id" to w.id.toString(),
        "amountMl" to w.amountMl.toString(),
        "dateInMillis" to w.dateInMillis.toString(),
        "username" to jsonString(w.username)
    )

    private fun jsonObject(entries: List<Pair<String, String>>): String =
        entries.joinToString(prefix = "{", postfix = "}", separator = ", ") { (k, v) -> "${jsonString(k)}: $v" }

    private fun jsonObject(vararg pairs: Pair<String, String>): String = jsonObject(pairs.toList())

    private fun jsonArray(elements: List<String>): String =
        elements.joinToString(prefix = "[", postfix = "]", separator = ", ") { it }

    /** JSON string literal (quoted). */
    private fun jsonString(s: String): String = buildString(s.length + 2) {
        append('"')
        for (c in s) {
            when (c) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\b' -> append("\\b")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (c.code < 0x20) append("\\u%04x".format(c.code)) else append(c)
            }
        }
        append('"')
    }
}
