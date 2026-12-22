package com.example.sitelog.data

/**
 * Short, plain-language project management guidelines shown offline in the app.
 * Written for this app in original words. It is general guidance, not training material of any professional body,
 * and it deliberately never uses the names of professional bodies or their certifications or guides.
 */
data class GuideTopic(val title: String, val idea: String, val inApp: String, val tip: String)

object PmGuide {
    const val INTRO = "Ten ideas that keep a building job under control, in plain words, each tied to the part of Hardhat Diary that helps. " +
        "This is general guidance, not a course or a standard. Use what fits your site and your contract."

    val topics: List<GuideTopic> = listOf(
        GuideTopic(
            "1. Scope: what you are building",
            "Scope is the list of what you will deliver, and just as important, what you will not. Write it down in plain words before work starts. Most arguments on site start at a fuzzy edge of scope.",
            "Milestones list the main things to be delivered. The project's name, location and client fields say what the job is and for whom.",
            "Write each milestone as something you can point at and check, like \"Level 3 slab poured and cured\" rather than \"Structure\"."),
        GuideTopic(
            "2. Time: the schedule",
            "Break the job into milestones with dates. Each week compare real progress with the plan, tell the truth about percent complete, and look two to three weeks ahead for what could be late.",
            "The Milestones tab holds due dates and percent complete, and the Overview shows average progress. Delays and their causes go in the daily diary.",
            "Update milestone progress on the same day every week. Hardhat Diary is not a scheduling program, so use a desktop tool for a full programme."),
        GuideTopic(
            "3. Cost: money in and out",
            "Know the budget, know what each change does to it, and watch the trend early. Surprises at the end are expensive.",
            "The app does not track money. It records what drives cost: the change log, delays and extra work in the diary, and photos of conditions found.",
            "Put a rough cost and time effect in the description of every change, and keep the figures themselves in your cost system."),
        GuideTopic(
            "4. Quality: agree the standard, then check",
            "Quality means agreeing the standard before the work and checking against it while the work is still easy to fix. Find the problem at its source and record it.",
            "The Inspect tab has ready checklists for safety, quality, indoor air quality, waste and environment, and handover. A failed item can be raised as an issue.",
            "Inspect before the next trade covers the work. Photograph both the problem and the fix."),
        GuideTopic(
            "5. Risk: what might go wrong",
            "A risk is something that might happen. An issue is something that already has. Rate each risk by how likely it is and how bad it would be, then spend your effort on the top few.",
            "The Risks register scores probability times impact, and the Overview counts high risks. Problems that have already happened go in the Issues list.",
            "Review the risk list once a week. Close the ones that have passed and add new ones as plans change."),
        GuideTopic(
            "6. People: who is involved",
            "List everyone who affects the job or is affected by it: owner, designer, authorities, neighbours, crews and suppliers. Know what each expects and who has the right to decide.",
            "The client field names the owner. Issues, RFIs, risks and changes each have a responsible party.",
            "Make sure every open item has one named person, not a team, responsible for it."),
        GuideTopic(
            "7. Communication: the right information, in writing",
            "Give the right people the right information at the right time, and put anything that matters in writing. A short regular report beats a long late one.",
            "The daily diary records instructions given and received. RFIs are numbered written questions. The weekly and full PDF reports can be shared or printed.",
            "Send the weekly report on a fixed day, and write down every verbal instruction in that day's diary."),
        GuideTopic(
            "8. Change control: handle changes on purpose",
            "Changes will happen. Controlling them means writing the change down, working out its effect on time, cost and quality, getting a decision, and then updating the records.",
            "The Changes register logs each change with a status. Link it to the RFI or diary entry that started it.",
            "Do not start changed work before it is approved, and log the change the same day it comes up."),
        GuideTopic(
            "9. Phases: the life of a job",
            "A job moves through starting, planning, doing, watching and correcting, and closing. Watching and correcting runs alongside the doing, not after it.",
            "Start: create the project and its milestones. Do: diary, photos and inspections. Watch: Overview, issues and reports. Close: handover checklist, final report and backup.",
            "At each phase change, check that the project's milestones and open items still match reality."),
        GuideTopic(
            "10. Closeout and lessons learned",
            "Finish properly: close every defect, complete the handover checks, keep the records, and write down what you would do differently next time.",
            "Run the handover checklist and bring open issues to zero. Make a full PDF report and a backup ZIP. Put lessons learned in the last diary entry.",
            "Keep the backup ZIP and the final report with the project's other records for as long as your contract requires."),
        GuideTopic("Tool: RACI matrix",
            "A table of who does what. For each activity mark who is Responsible (does it), Accountable (signs off, exactly one person), Consulted (asked first) and Informed (told after).",
            "Open a project and go to the RACI tab. Load the typical construction example, then change the roles and activities. Tap a box to change its letter.",
            "If a row has two A's, nobody really owns it. Agree the matrix with the team before work starts."),
        GuideTopic("Tool: 5 Whys",
            "A quick way to reach a root cause. State the problem, ask why it happened, then ask why again about each answer until you reach something you can fix. It may take fewer or more than five.",
            "Open an issue and tap Root cause analysis. Write each why, then the root cause and the corrective action.",
            "Look for a process to fix, not a person to blame. Check each answer with what you actually saw on site."),
        GuideTopic("Tool: Fishbone diagram",
            "Also called a cause and effect diagram. The problem is the head of the fish, and possible causes hang from bones: people, method, materials, equipment, measurement and environment.",
            "Open an issue, tap Root cause analysis and type causes under each heading. The diagram draws itself and appears in the PDF report.",
            "Brainstorm with the people doing the work, then use 5 Whys on the most likely cause."),
    )
}
