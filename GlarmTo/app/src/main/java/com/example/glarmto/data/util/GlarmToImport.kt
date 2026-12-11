package com.example.glarmto.data.util

import com.example.glarmto.data.local.entity.NutritionEntity
import com.example.glarmto.data.local.entity.RoutineEntity
import com.example.glarmto.data.local.entity.WaterEntity
import com.example.glarmto.data.local.entity.WorkoutEntity
import com.example.glarmto.data.local.entity.WorkoutSessionEntity

/**
 * Reads a JSON file made by [GlarmToExport.toJson] (version 1 or 2) back into entities.
 * Plain Kotlin (no org.json) so it runs in JVM unit tests. Ids in the file are kept only so sets can be
 * matched to their sessions; the repository gives every row a new id when it saves it.
 */
object GlarmToImport {

    class Profile(
        val age: Int, val isMale: Boolean, val weight: Double, val height: Double, val goal: String,
        val workoutDays: Int, val defaultRestSeconds: Int, val xp: Long, val dailyGoal: Int,
        val macroProteinPct: Int, val macroCarbPct: Int, val macroFatPct: Int, val dailyWaterGoalMl: Int
    )

    class Backup(
        val profile: Profile?,
        val workouts: List<WorkoutEntity>,
        val nutrition: List<NutritionEntity>,
        val water: List<WaterEntity>,
        val sessions: List<WorkoutSessionEntity>,
        val routines: List<RoutineEntity>
    )

    /** Throws [IllegalArgumentException] when the text is not a GlarmTo export. */
    fun parse(text: String): Backup {
        val root = MiniJson.parse(text) as? Map<*, *> ?: throw IllegalArgumentException("not a JSON object")
        require(root["exportVersion"] is Number) { "not a GlarmTo export" }

        fun list(key: String) = (root[key] as? List<*>).orEmpty().filterIsInstance<Map<*, *>>()

        val profile = (root["user"] as? Map<*, *>)?.let { u ->
            // Version 1 files only have goals and macros; missing fields keep sensible defaults (0 = unknown).
            Profile(
                age = u.int("age"), isMale = u["isMale"] as? Boolean ?: true,
                weight = u.double("weight"), height = u.double("height"),
                goal = u["goal"] as? String ?: "Maintain", workoutDays = u.int("workoutDays", 3),
                defaultRestSeconds = u.int("defaultRestSeconds", 60), xp = u.long("xp"),
                dailyGoal = u.int("dailyGoal", 2500), macroProteinPct = u.int("macroProteinPct", 30),
                macroCarbPct = u.int("macroCarbPct", 40), macroFatPct = u.int("macroFatPct", 30),
                dailyWaterGoalMl = u.int("dailyWaterGoalMl", 2000)
            )
        }

        return Backup(
            profile = profile,
            workouts = list("workouts").map { w ->
                WorkoutEntity(
                    id = w.int("id"), exerciseName = w.str("exerciseName"), weight = w.double("weight"),
                    reps = w.int("reps"), dateInMillis = w.long("dateInMillis"),
                    sessionId = (w["sessionId"] as? Number)?.toInt(), rpe = (w["rpe"] as? Number)?.toInt(),
                    loggedAtMillis = w.long("loggedAtMillis")
                )
            },
            nutrition = list("nutrition").map { n ->
                NutritionEntity(
                    foodName = n.str("foodName"), calories = n.int("calories"), dateInMillis = n.long("dateInMillis"),
                    protein = n.int("protein"), carbs = n.int("carbs"), fat = n.int("fat")
                )
            },
            water = list("water").map { w ->
                WaterEntity(username = "", dateInMillis = w.long("dateInMillis"), amountMl = w.int("amountMl"))
            },
            sessions = list("sessions").map { s ->
                WorkoutSessionEntity(
                    sessionId = s.int("sessionId"), startTimeInMillis = s.long("startTimeInMillis"),
                    endTimeInMillis = (s["endTimeInMillis"] as? Number)?.toLong(), durationSeconds = s.long("durationSeconds"),
                    dateInMillis = s.long("dateInMillis"), sessionName = s.str("sessionName"), notes = s.str("notes"),
                    exhaustionLevel = s.int("exhaustionLevel"), satisfactionLevel = s.int("satisfactionLevel")
                )
            },
            routines = list("routines").map { r ->
                RoutineEntity(
                    username = "", routineName = r.str("routineName"),
                    exercises = (r["exercises"] as? List<*>).orEmpty().filterIsInstance<String>().joinToString("|")
                )
            }
        )
    }

    private fun Map<*, *>.int(key: String, default: Int = 0) = (this[key] as? Number)?.toInt() ?: default
    private fun Map<*, *>.long(key: String) = (this[key] as? Number)?.toLong() ?: 0L
    private fun Map<*, *>.double(key: String) = (this[key] as? Number)?.toDouble() ?: 0.0
    private fun Map<*, *>.str(key: String) = this[key] as? String ?: ""
}

/** A small JSON reader: objects → Map, arrays → List, numbers → Long or Double, plus String/Boolean/null. */
object MiniJson {
    fun parse(text: String): Any? {
        val p = Parser(text)
        val value = p.value()
        p.skipSpace()
        require(p.done()) { "extra text after JSON" }
        return value
    }

    private class Parser(val s: String) {
        var i = 0
        fun done() = i >= s.length
        fun skipSpace() { while (i < s.length && s[i].isWhitespace()) i++ }
        private fun expect(c: Char) { skipSpace(); require(i < s.length && s[i] == c) { "expected '$c' at $i" }; i++ }

        fun value(): Any? {
            skipSpace()
            require(i < s.length) { "unexpected end" }
            return when (val c = s[i]) {
                '{' -> obj()
                '[' -> arr()
                '"' -> str()
                't' -> word("true", true)
                'f' -> word("false", false)
                'n' -> word("null", null)
                else -> if (c == '-' || c.isDigit()) num() else throw IllegalArgumentException("bad value at $i")
            }
        }

        private fun word(w: String, v: Any?): Any? {
            require(s.startsWith(w, i)) { "bad value at $i" }
            i += w.length
            return v
        }

        private fun obj(): Map<String, Any?> {
            val m = LinkedHashMap<String, Any?>()
            expect('{'); skipSpace()
            if (s[i] == '}') { i++; return m }
            while (true) {
                skipSpace()
                val k = str()
                expect(':')
                m[k] = value()
                skipSpace()
                if (s[i] == ',') { i++; continue }
                expect('}'); return m
            }
        }

        private fun arr(): List<Any?> {
            val l = ArrayList<Any?>()
            expect('['); skipSpace()
            if (s[i] == ']') { i++; return l }
            while (true) {
                l += value()
                skipSpace()
                if (s[i] == ',') { i++; continue }
                expect(']'); return l
            }
        }

        private fun str(): String {
            require(s[i] == '"') { "expected string at $i" }
            i++
            val sb = StringBuilder()
            while (true) {
                require(i < s.length) { "unterminated string" }
                val c = s[i++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        when (val e = s[i++]) {
                            'n' -> sb.append('\n'); 't' -> sb.append('\t'); 'r' -> sb.append('\r')
                            'b' -> sb.append('\b'); 'f' -> sb.append('\u000C')
                            'u' -> { sb.append(s.substring(i, i + 4).toInt(16).toChar()); i += 4 }
                            else -> sb.append(e)
                        }
                    }
                    else -> sb.append(c)
                }
            }
        }

        private fun num(): Number {
            val start = i
            while (i < s.length && (s[i].isDigit() || s[i] in "+-.eE")) i++
            val t = s.substring(start, i)
            return if (t.any { it in ".eE" }) t.toDouble() else t.toLong()
        }
    }
}
