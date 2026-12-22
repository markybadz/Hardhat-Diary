package com.example.sitelog.data

/** Everything still open in a project, in one list. */
object Tracker {
    data class Row(val kind: String, val title: String, val who: String, val due: String, val overdue: Boolean, val id: Long, val parentId: Long = 0)

    val KINDS = listOf("Action", "Issue", "RFI", "Change", "Risk", "Milestone")

    fun rows(today: String, issues: List<Issue>, pm: List<PmItem>, milestones: List<Milestone>, meetingItems: List<MeetingItem>): List<Row> {
        val out = mutableListOf<Row>()
        fun add(kind: String, title: String, who: String, due: String, id: Long, parent: Long = 0) {
            out += Row(kind, title.ifBlank { "(untitled)" }, who, due, KpiCalc.overdue(due, today), id, parent)
        }
        Minutes.openActions(meetingItems).forEach { add("Action", it.title.ifBlank { it.particulars.lineSequence().first().take(80) }, it.responsible, it.dueDate, it.id, it.meetingId) }
        issues.filter { it.open }.forEach { add("Issue", it.title, it.responsible, it.dueDate, it.id) }
        pm.filter { open(it) }.forEach { add(when (it.kind) { "RFI" -> "RFI"; "RISK" -> "Risk"; else -> "Change" }, PmKinds.ref(it.kind, it.number) + " " + it.title, it.owner, it.dueDate, it.id) }
        milestones.filter { it.percent < 100 }.forEach { add("Milestone", "${it.name} (${it.percent}%)", "", it.plannedDate, it.id) }
        // Overdue first, then by due date, undated last.
        return out.sortedWith(compareBy<Row>({ !it.overdue }, { it.due.isBlank() }, { it.due }, { KINDS.indexOf(it.kind) }))
    }

    private fun open(p: PmItem) = when (p.kind) {
        "CHANGE" -> p.status == "Proposed" || p.status == "Approved" // approved changes still need doing
        else -> p.status != "Closed"
    }
}
