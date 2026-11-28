package com.example.data.agent

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject

/**
 * Persistent cross-session Long-Term Memory for the Wayline Trip Companion.
 * Remembers the traveler's name, home base, preferred transport, hotel/room style,
 * budget habits, durable facts, and past trips across app restarts.
 */
data class AgentLongTermMemory(
    val travelerName: String = "",
    val homeBase: String = "",
    val budgetStyle: String = "",
    val stayPreferences: String = "",
    val preferredModes: List<String> = emptyList(),
    val companionFacts: List<String> = emptyList(),
    val pastTrips: List<String> = emptyList(),
    val updatedAtMs: Long = 0L
) {
    fun isEmpty(): Boolean {
        return travelerName.isBlank() &&
            homeBase.isBlank() &&
            budgetStyle.isBlank() &&
            stayPreferences.isBlank() &&
            preferredModes.isEmpty() &&
            companionFacts.isEmpty() &&
            pastTrips.isEmpty()
    }
}

/**
 * Active-session Short-Term Working Memory for the current trip conversation.
 * Tracks immediate trip mood, current dates, group size, destination focus, and scratchpad notes.
 */
data class AgentShortTermMemory(
    val tripMood: String = "",
    val activeDestination: String = "",
    val travelDatesHint: String = "",
    val travelersHint: String = "",
    val budgetHint: String = "",
    val workingNotes: List<String> = emptyList()
) {
    fun isEmpty(): Boolean {
        return tripMood.isBlank() &&
            activeDestination.isBlank() &&
            travelDatesHint.isBlank() &&
            travelersHint.isBlank() &&
            budgetHint.isBlank() &&
            workingNotes.isEmpty()
    }
}

class AgentMemoryStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _longTerm = MutableStateFlow(loadLongTermFromDisk())
    val longTerm: StateFlow<AgentLongTermMemory> = _longTerm.asStateFlow()

    private val _shortTerm = MutableStateFlow(AgentShortTermMemory())
    val shortTerm: StateFlow<AgentShortTermMemory> = _shortTerm.asStateFlow()

    fun updateLongTerm(
        travelerName: String? = null,
        homeBase: String? = null,
        budgetStyle: String? = null,
        stayPreferences: String? = null,
        preferredMode: String? = null,
        durableFact: String? = null,
        pastTrip: String? = null
    ): List<String> {
        val changes = mutableListOf<String>()
        _longTerm.update { current ->
            val nextName = travelerName?.trim()?.take(48)?.takeIf { it.isNotBlank() }?.also {
                if (it != current.travelerName) changes.add("Name: $it")
            } ?: current.travelerName

            val nextHome = homeBase?.trim()?.take(60)?.takeIf { it.isNotBlank() }?.also {
                if (it != current.homeBase) changes.add("Home: $it")
            } ?: current.homeBase

            val nextBudget = budgetStyle?.trim()?.take(48)?.takeIf { it.isNotBlank() }?.also {
                if (it != current.budgetStyle) changes.add("Budget: $it")
            } ?: current.budgetStyle

            val nextStay = stayPreferences?.trim()?.take(90)?.takeIf { it.isNotBlank() }?.also {
                if (it != current.stayPreferences) changes.add("Stay: $it")
            } ?: current.stayPreferences

            val nextModes = preferredMode?.trim()?.take(30)?.takeIf { it.isNotBlank() }?.let { mode ->
                if (current.preferredModes.none { it.equals(mode, ignoreCase = true) }) {
                    changes.add("Mode: $mode")
                    (current.preferredModes + mode).takeLast(6)
                } else current.preferredModes
            } ?: current.preferredModes

            val nextFacts = durableFact?.trim()?.take(120)?.takeIf { it.isNotBlank() }?.let { fact ->
                if (current.companionFacts.none { it.equals(fact, ignoreCase = true) }) {
                    changes.add(fact)
                    (current.companionFacts + fact).takeLast(16)
                } else current.companionFacts
            } ?: current.companionFacts

            val nextTrips = pastTrip?.trim()?.take(80)?.takeIf { it.isNotBlank() }?.let { trip ->
                if (current.pastTrips.none { it.equals(trip, ignoreCase = true) }) {
                    changes.add("Trip: $trip")
                    (current.pastTrips + trip).takeLast(12)
                } else current.pastTrips
            } ?: current.pastTrips

            current.copy(
                travelerName = nextName,
                homeBase = nextHome,
                budgetStyle = nextBudget,
                stayPreferences = nextStay,
                preferredModes = nextModes,
                companionFacts = nextFacts,
                pastTrips = nextTrips,
                updatedAtMs = System.currentTimeMillis()
            )
        }
        persistLongTerm(_longTerm.value)
        return changes
    }

    fun updateShortTerm(
        tripMood: String? = null,
        activeDestination: String? = null,
        travelDatesHint: String? = null,
        travelersHint: String? = null,
        budgetHint: String? = null,
        workingNote: String? = null
    ): List<String> {
        val changes = mutableListOf<String>()
        _shortTerm.update { current ->
            val nextMood = tripMood?.trim()?.take(60)?.takeIf { it.isNotBlank() }?.also {
                if (it != current.tripMood) changes.add("Vibe: $it")
            } ?: current.tripMood

            val nextDest = activeDestination?.trim()?.take(60)?.takeIf { it.isNotBlank() }?.also {
                if (it != current.activeDestination) changes.add("Dest: $it")
            } ?: current.activeDestination

            val nextDates = travelDatesHint?.trim()?.take(50)?.takeIf { it.isNotBlank() }?.also {
                if (it != current.travelDatesHint) changes.add("Dates: $it")
            } ?: current.travelDatesHint

            val nextTravelers = travelersHint?.trim()?.take(50)?.takeIf { it.isNotBlank() }?.also {
                if (it != current.travelersHint) changes.add("Group: $it")
            } ?: current.travelersHint

            val nextBudget = budgetHint?.trim()?.take(50)?.takeIf { it.isNotBlank() }?.also {
                if (it != current.budgetHint) changes.add("Session budget: $it")
            } ?: current.budgetHint

            val nextNotes = workingNote?.trim()?.take(110)?.takeIf { it.isNotBlank() }?.let { note ->
                if (current.workingNotes.none { it.equals(note, ignoreCase = true) }) {
                    changes.add(note)
                    (current.workingNotes + note).takeLast(6)
                } else current.workingNotes
            } ?: current.workingNotes

            current.copy(
                tripMood = nextMood,
                activeDestination = nextDest,
                travelDatesHint = nextDates,
                travelersHint = nextTravelers,
                budgetHint = nextBudget,
                workingNotes = nextNotes
            )
        }
        return changes
    }

    fun removeLongTermFact(fact: String) {
        _longTerm.update { it.copy(companionFacts = it.companionFacts.filterNot { f -> f == fact }) }
        persistLongTerm(_longTerm.value)
    }

    fun clearShortTerm() {
        _shortTerm.value = AgentShortTermMemory()
    }

    fun clearAllLongTerm() {
        _longTerm.value = AgentLongTermMemory()
        prefs.edit().remove(KEY_LONG_TERM_JSON).apply()
    }

    fun formatMemoryBlockForPrompt(): String {
        val lt = _longTerm.value
        val st = _shortTerm.value
        val ltLines = buildList {
            add("- Traveler name: ${lt.travelerName.ifBlank { "UNKNOWN (not yet introduced — warmly get to know their name naturally when appropriate!)" }}")
            if (lt.homeBase.isNotBlank()) add("- Home base: ${lt.homeBase}")
            if (lt.budgetStyle.isNotBlank()) add("- Usual budget style: ${lt.budgetStyle}")
            if (lt.stayPreferences.isNotBlank()) add("- Hotel & room preferences: ${lt.stayPreferences}")
            if (lt.preferredModes.isNotEmpty()) add("- Preferred transport: ${lt.preferredModes.joinToString(", ")}")
            if (lt.companionFacts.isNotEmpty()) add("- Remembered facts: ${lt.companionFacts.joinToString("; ")}")
            if (lt.pastTrips.isNotEmpty()) add("- Past trips discussed: ${lt.pastTrips.joinToString("; ")}")
        }.joinToString("\n")

        val stLines = buildList {
            if (st.tripMood.isNotBlank()) add("- Current trip mood/vibe: ${st.tripMood}")
            if (st.activeDestination.isNotBlank()) add("- Working destination: ${st.activeDestination}")
            if (st.travelDatesHint.isNotBlank()) add("- Dates/timing: ${st.travelDatesHint}")
            if (st.travelersHint.isNotBlank()) add("- Travelers: ${st.travelersHint}")
            if (st.budgetHint.isNotBlank()) add("- Session budget: ${st.budgetHint}")
            if (st.workingNotes.isNotEmpty()) add("- Session scratchpad: ${st.workingNotes.joinToString("; ")}")
        }.ifEmpty { listOf("- Fresh session (no active trip details yet).") }.joinToString("\n")

        return """
            LONG-TERM MEMORY (persisted across sessions):
            $ltLines

            SHORT-TERM MEMORY (this conversation):
            $stLines
        """.trimIndent()
    }

    fun traceSummary(): String {
        val lt = _longTerm.value
        val st = _shortTerm.value
        val ltTag = if (lt.travelerName.isNotBlank()) lt.travelerName else "unnamed"
        val stTag = st.activeDestination.ifBlank { st.tripMood.ifBlank { "fresh session" } }
        return "LT: $ltTag (${lt.companionFacts.size} facts, ${lt.pastTrips.size} trips) · ST: $stTag"
    }

    private fun loadLongTermFromDisk(): AgentLongTermMemory {
        val raw = prefs.getString(KEY_LONG_TERM_JSON, null) ?: return AgentLongTermMemory()
        return try {
            val json = JSONObject(raw)
            AgentLongTermMemory(
                travelerName = json.optString("travelerName", ""),
                homeBase = json.optString("homeBase", ""),
                budgetStyle = json.optString("budgetStyle", ""),
                stayPreferences = json.optString("stayPreferences", ""),
                preferredModes = json.optJSONArray("preferredModes").toStringList(),
                companionFacts = json.optJSONArray("companionFacts").toStringList(),
                pastTrips = json.optJSONArray("pastTrips").toStringList(),
                updatedAtMs = json.optLong("updatedAtMs", 0L)
            )
        } catch (_: Exception) {
            AgentLongTermMemory()
        }
    }

    private fun persistLongTerm(mem: AgentLongTermMemory) {
        val json = JSONObject().apply {
            put("travelerName", mem.travelerName)
            put("homeBase", mem.homeBase)
            put("budgetStyle", mem.budgetStyle)
            put("stayPreferences", mem.stayPreferences)
            put("preferredModes", JSONArray(mem.preferredModes))
            put("companionFacts", JSONArray(mem.companionFacts))
            put("pastTrips", JSONArray(mem.pastTrips))
            put("updatedAtMs", mem.updatedAtMs)
        }
        prefs.edit().putString(KEY_LONG_TERM_JSON, json.toString()).apply()
    }

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        val list = mutableListOf<String>()
        for (i in 0 until length()) {
            val item = optString(i).trim()
            if (item.isNotBlank()) list.add(item)
        }
        return list
    }

    private companion object {
        const val PREFS_NAME = "wayline_companion_memory"
        const val KEY_LONG_TERM_JSON = "long_term_memory_v1"
    }
}
