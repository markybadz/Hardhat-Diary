package com.example.sitelog.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * RACI matrix helpers. Each row's [RaciRow.cells] is "R,A,,I": one entry per project role, in order.
 * R = does the work, A = accountable (one owner who answers for it), C = consulted before, I = informed after.
 */
object Raci {
    const val MAX_ROLES = 6
    val VALUES = listOf("", "R", "A", "C", "I")
    val LEGEND = listOf("R  Responsible: does the work", "A  Accountable: one owner who signs off", "C  Consulted: asked before it is decided", "I  Informed: told after it is decided")

    fun next(v: String): String = VALUES[(VALUES.indexOf(v).coerceAtLeast(0) + 1) % VALUES.size]

    fun roles(csv: String): List<String> = csv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(MAX_ROLES)
    fun rolesCsv(roles: List<String>): String = roles.joinToString(",")

    /** Cells padded or cut to exactly [n] entries. Unknown letters become empty. */
    fun cells(encoded: String, n: Int): List<String> {
        val parts = encoded.split(",").map { it.trim().uppercase() }.map { if (it in VALUES) it else "" }
        return List(n) { parts.getOrElse(it) { "" } }
    }
    fun encode(cells: List<String>): String = cells.joinToString(",")

    /** Plain-language problems: every activity needs exactly one A and at least one R. */
    fun problems(roles: List<String>, rows: List<RaciRow>): List<String> {
        if (roles.isEmpty()) return emptyList()
        return rows.flatMap { r ->
            val c = cells(r.cells, roles.size)
            buildList {
                when (c.count { it == "A" }) { 0 -> add("\"${r.activity}\" has nobody Accountable."); 1 -> {}; else -> add("\"${r.activity}\" has more than one Accountable. Keep exactly one.") }
                if (c.none { it == "R" }) add("\"${r.activity}\" has nobody Responsible.")
            }
        }
    }

    val starterRoles = listOf("Owner", "Project manager", "Site engineer", "Foreman", "Subcontractor")
    /** Typical building-site example, to be edited. Cells line up with [starterRoles]. */
    val starterRows: List<Pair<String, String>> = listOf(
        "Approve drawings and changes" to "A,R,C,I,I",
        "Daily site diary" to "I,A,R,C,",
        "Site inspections and checklists" to ",A,R,C,C",
        "Issue and punch list follow-up" to "I,A,C,R,R",
        "Answer RFIs" to "C,A,R,,I",
        "Material approvals" to "I,A,R,C,C",
        "Weekly progress report" to "I,A,R,I,",
        "Safety talk and site safety" to ",A,C,R,R",
        "Handover and closeout" to "A,R,C,C,C",
    )
}

/** 5 Whys and fishbone data, stored as small JSON strings in the issue row. */
object RootCause {
    const val WHY_COUNT = 5
    val CATEGORIES = listOf("People", "Method", "Materials", "Equipment", "Measurement", "Environment")
    const val MAX_CAUSES_SHOWN = 4

    fun decodeWhys(json: String): List<String> {
        val a = runCatching { JSONArray(json) }.getOrNull()
        return List(WHY_COUNT) { a?.optString(it, "") ?: "" }
    }
    fun encodeWhys(whys: List<String>): String {
        val t = whys.take(WHY_COUNT).map { it.trim() }
        return if (t.all { it.isEmpty() }) "" else JSONArray(t).toString()
    }

    fun decodeFishbone(json: String): Map<String, List<String>> {
        val o = runCatching { JSONObject(json) }.getOrNull()
        return CATEGORIES.associateWith { c -> o?.optJSONArray(c)?.let { a -> (0 until a.length()).map { a.optString(it, "").trim() }.filter { it.isNotEmpty() } } ?: emptyList() }
    }
    /** One cause per line in the text fields, in the order of [CATEGORIES]. */
    fun causesFromText(text: String): List<String> = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
    fun encodeFishbone(byCategory: Map<String, List<String>>): String {
        val o = JSONObject()
        CATEGORIES.forEach { c -> byCategory[c]?.filter { it.isNotBlank() }?.takeIf { it.isNotEmpty() }?.let { o.put(c, JSONArray(it)) } }
        return if (o.length() == 0) "" else o.toString()
    }

    fun hasAnalysis(i: Issue): Boolean = i.whys.isNotBlank() || i.rootCause.isNotBlank() || i.correctiveAction.isNotBlank() || i.fishbone.isNotBlank()
}

/** Honest date and place text for photos, so an imported picture is never shown as taken "now" or "here". */
object PhotoStamp {
    private fun fmt(pattern: String, tzId: String) = java.text.SimpleDateFormat(pattern, java.util.Locale.US).apply {
        if (tzId.isNotBlank()) timeZone = java.util.TimeZone.getTimeZone(tzId)
    }

    /** EXIF "yyyy:MM:dd HH:mm:ss" (no zone, so read as [tzId] local time). 0 if missing or unreadable. */
    fun parseExifDate(value: String?, tzId: String): Long =
        value?.let { runCatching { fmt("yyyy:MM:dd HH:mm:ss", tzId).apply { isLenient = false }.parse(it)?.time }.getOrNull() } ?: 0L

    /** A typed date (yyyy-MM-dd) as noon local time, so it never slips to the day before. 0 if invalid. */
    fun parseTypedDate(value: String, tzId: String): Long =
        runCatching { fmt("yyyy-MM-dd HH", tzId).apply { isLenient = false }.parse("$value 12")?.time }.getOrNull() ?: 0L

    fun imported(takenAt: Long, lat: Double?, lng: Double?, typedByHand: Boolean, tzId: String): String {
        val date = when {
            takenAt <= 0L -> "date not recorded"
            typedByHand -> "date entered by hand: " + fmt("yyyy-MM-dd", tzId).format(java.util.Date(takenAt))
            else -> "taken " + fmt("yyyy-MM-dd HH:mm", tzId).format(java.util.Date(takenAt))
        }
        val gps = if (lat != null && lng != null) String.format(java.util.Locale.US, "%.5f, %.5f", lat, lng) else "no location available"
        return "Imported photo  |  $date  |  $gps"
    }
}
