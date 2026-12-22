package com.example.sitelog.data

/** Pure calculations used by the dashboard and reports. Dates are yyyy-MM-dd strings. */
data class Kpis(
    val openIssues: Int,
    val overdueIssues: Int,
    val openRfis: Int,
    val overdueRfis: Int,
    val highRisks: Int,
    val pendingChanges: Int,
    val progressPercent: Int?,
    val inspectionCompliance: Int?,
    val diaryEntriesLast7: Int,
)

object KpiCalc {
    fun riskScore(p: Int, i: Int) = p.coerceIn(0, 5) * i.coerceIn(0, 5)
    fun riskLevel(score: Int) = when { score >= 15 -> "High"; score >= 6 -> "Medium"; score > 0 -> "Low"; else -> "Unrated" }

    fun overdue(due: String, today: String) = due.isNotBlank() && due < today

    fun compliance(items: List<InspectionItem>): Int? {
        val compliant = items.count { it.result == "Compliant" }
        val non = items.count { it.result == "Non-compliant" }
        return if (compliant + non == 0) null else Math.round(100f * compliant / (compliant + non))
    }

    fun progress(ms: List<Milestone>): Int? = if (ms.isEmpty()) null else Math.round(ms.sumOf { it.percent.coerceIn(0, 100) } / ms.size.toFloat())

    fun compute(
        issues: List<Issue>, pm: List<PmItem>, milestones: List<Milestone>,
        items: List<InspectionItem>, entries: List<DiaryEntry>, today: String, weekAgo: String,
    ): Kpis {
        val rfis = pm.filter { it.kind == "RFI" && it.status != "Closed" }
        return Kpis(
            openIssues = issues.count { it.open },
            overdueIssues = issues.count { it.open && overdue(it.dueDate, today) },
            openRfis = rfis.size,
            overdueRfis = rfis.count { it.status == "Open" && overdue(it.dueDate, today) },
            highRisks = pm.count { it.kind == "RISK" && it.status != "Closed" && riskScore(it.probability, it.impact) >= 15 },
            pendingChanges = pm.count { it.kind == "CHANGE" && it.status == "Proposed" },
            progressPercent = progress(milestones),
            inspectionCompliance = compliance(items),
            diaryEntriesLast7 = entries.count { it.date >= weekAgo && it.date <= today },
        )
    }
}

object PmKinds {
    val titles = mapOf("RFI" to "RFIs", "RISK" to "Risks", "CHANGE" to "Change log")
    val singular = mapOf("RFI" to "RFI", "RISK" to "Risk", "CHANGE" to "Change")
    fun statuses(kind: String) = when (kind) {
        "RFI" -> listOf("Open", "Answered", "Closed")
        "RISK" -> listOf("Open", "Mitigating", "Closed")
        else -> listOf("Proposed", "Approved", "Rejected", "Implemented")
    }
    fun ref(kind: String, n: Int) = "${when (kind) { "RFI" -> "RFI"; "RISK" -> "R"; else -> "CHG" }}-${n.toString().padStart(3, '0')}"
}
