package com.example.sitelog.data

/** Rules for minutes of meeting: templates, carry-over and attendee text. */
object Minutes {
    data class Group(val company: String, val names: List<String>)

    /** "Company: Ana*, Ben" per line. A line without a colon is a list of names with no company. */
    fun attendees(text: String): List<Group> = text.lines().filter { it.isNotBlank() }.map { line ->
        val company = if (':' in line) line.substringBefore(':').trim() else ""
        val rest = if (':' in line) line.substringAfter(':') else line
        Group(company, rest.split(',', ';').map { it.trim() }.filter { it.isNotEmpty() })
    }.filter { it.company.isNotEmpty() || it.names.isNotEmpty() }

    fun nextNumber(last: String): String {
        val m = Regex("(\\d+)(?!.*\\d)").find(last) ?: return last
        return last.replaceRange(m.range, (m.value.toLong() + 1).toString().padStart(m.value.length, '0'))
    }

    fun next(projectId: Long, date: String, last: Meeting?): Meeting =
        if (last == null) Meeting(projectId = projectId, committee = "Project Management Committee", title = "Progress Meeting", number = "1", date = date,
            subject = "Review of previous minutes and contractors' accomplishment report", startTime = "09:00", endTime = "10:30")
        else last.copy(id = 0, number = nextNumber(last.number), date = date, materials = "")

    fun agenda(meetingId: Long): List<MeetingItem> = listOf(
        false to "Review of the minutes of the previous meeting",
        false to "Project accomplishment status",
        true to "Schedule and manpower",
        true to "Completed works and works in progress",
        false to "Safety, health and environment",
        false to "Quality, inspections and punch list",
        false to "RFIs, submittals and changes",
        false to "Other matters",
    ).mapIndexed { i, (sub, title) -> MeetingItem(meetingId = meetingId, sort = i, sub = sub, title = title) }

    fun isAction(i: MeetingItem) = i.responsible.isNotBlank() || i.dueDate.isNotBlank()

    /** Keeps every numbered heading, and sub-items only while they are still open actions. Discussion text starts empty. */
    fun carryOver(meetingId: Long, previous: List<MeetingItem>): List<MeetingItem> {
        val kept = previous.filter { !it.sub || (isAction(it) && !it.done) }
        return kept.mapIndexed { n, i ->
            val open = isAction(i) && !i.done
            i.copy(id = 0, meetingId = meetingId, sort = n, particulars = if (open) i.particulars else "",
                responsible = if (i.done) "" else i.responsible, dueDate = if (i.done) "" else i.dueDate, done = false)
        }
    }

    /** "1", "2" ... for headings; sub-items have no number. */
    fun numbers(items: List<MeetingItem>): List<String> {
        var n = 0
        return items.map { if (it.sub) "" else "${++n}." }
    }

    /** Carried-over actions exist in two meetings; only the newest copy of each counts. [items] must be oldest first. */
    fun openActions(items: List<MeetingItem>): List<MeetingItem> =
        items.associateBy { it.title.trim().lowercase().ifEmpty { "#${it.id}" } }
            .values.filter { isAction(it) && !it.done }
}
