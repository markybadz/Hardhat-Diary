package com.example.sitelog.data

/** Checklist packs. These are generic, original check items, not text from any standard. */
object Packs {
    val all: Map<String, List<String>> = linkedMapOf(
        "General site safety" to listOf(
            "Site perimeter fenced and access controlled", "Workers wear helmets, boots and high-visibility vests",
            "Excavations shored or barricaded", "Scaffolds tagged and inspected", "Edges and openings protected against falls",
            "Fire extinguishers available and in date", "First aid kit and emergency contacts posted", "Electrical cables and panels in safe condition",
            "Housekeeping: walkways clear of debris", "Hazardous materials stored and labeled",
        ),
        "Quality / workmanship" to listOf(
            "Work matches the approved drawings", "Approved materials are used and on file", "Dimensions and levels checked",
            "Concrete cover and reinforcement checked before pour", "Finishes free of visible defects", "Waterproofing tested where required",
            "Test records and certificates available", "Previous non-conformances closed out",
        ),
        "Indoor air quality (construction)" to listOf(
            "Ducts and air handling openings covered", "Absorbent materials stored away from moisture", "No smoking policy enforced indoors",
            "Temporary ventilation in place during finishing", "Dust control measures active", "Low-emitting products used where specified",
        ),
        "Waste and environment" to listOf(
            "Waste segregation bins placed and labeled", "Recyclables separated from general waste", "Hauling and disposal tickets filed",
            "Erosion and sediment controls intact", "Wheel wash or track-out control working", "Fuel and chemical storage has spill containment",
        ),
        "Handover / punch walk" to listOf(
            "Doors and windows operate and lock", "Fixtures and fittings installed", "Paint and finishes accepted",
            "Services tested and commissioned", "Cleaning completed", "As-built documents received",
        ),
    )
    val names: List<String> get() = all.keys.toList()
    val results = listOf("Compliant", "Non-compliant", "N/A", "Not inspected")
}
