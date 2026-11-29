package com.multilingo.app.domain

import org.json.JSONObject

/** Who plays whom: scenario id -> scenario character id -> cast member id. Read from assets/character-roles.json. */
class CastRoles(private val roles: Map<String, Map<String, String>> = emptyMap()) {
    /** The cast member's id, or null when nobody is assigned (no portrait is shown then). */
    fun castFor(scenarioId: String, characterId: String): String? = roles[scenarioId]?.get(characterId)

    val entries: List<Triple<String, String, String>> get() = roles.flatMap { (s, m) -> m.map { (c, cast) -> Triple(s, c, cast) } }

    companion object {
        /** A damaged file only costs the portraits. */
        fun parse(json: String): CastRoles = runCatching {
            val o = JSONObject(json).getJSONObject("roles")
            CastRoles(o.keys().asSequence().associateWith { s -> o.getJSONObject(s).let { c -> c.keys().asSequence().associateWith { c.getString(it) } } })
        }.getOrDefault(CastRoles())
    }
}
