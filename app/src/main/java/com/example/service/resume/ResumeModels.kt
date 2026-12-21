package com.example.service.resume

import androidx.compose.runtime.Immutable
import java.util.UUID

enum class ResumeStyle {
    MODERN_SIDEBAR,
    EXECUTIVE_BANNER,
    CLASSIC_SERIF,
    MINIMAL_CLEAN,
    CREATIVE_ACCENT,
    TECH_DEVELOPER,
    ACADEMIC_CV,
    FRESHER_COMPACT,
    REVERSE_CHRONOLOGICAL,
    TIMELINE_CHRONO,
    BOARDROOM_EXECUTIVE,
    TWO_COLUMN_CLEAN,
    COMPACT_PRO,
    CLASSIC_CHRONO,
    PHOTO_BANNER_SIDEBAR,
    PHOTO_MINIMAL_SIDEBAR,
    PHOTO_DUOTONE_SPLIT
}

enum class ResumeCategory(val label: String) {
    ALL("All"),
    PHOTO("With Photo"),
    CHRONOLOGICAL("Chronological"),
    EXECUTIVE("Executive"),
    MODERN("Modern"),
    CLASSIC("Classic"),
    CREATIVE("Creative"),
    TECH("Tech"),
    FRESHER("Fresher")
}

@Immutable
data class ResumeColorPalette(
    val id: String,
    val name: String,
    val primaryHex: String,
    val secondaryHex: String,
    val lightBgHex: String,
    val borderHex: String,
    val onPrimaryHex: String = "#FFFFFF"
)

@Immutable
data class ResumeExperience(
    val id: String = UUID.randomUUID().toString(),
    val role: String = "",
    val company: String = "",
    val location: String = "",
    val period: String = "",
    val highlights: String = ""
)

@Immutable
data class ResumeEducation(
    val id: String = UUID.randomUUID().toString(),
    val degree: String = "",
    val institution: String = "",
    val location: String = "",
    val year: String = "",
    val details: String = ""
)

@Immutable
data class ResumeProject(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val roleOrTech: String = "",
    val linkOrYear: String = "",
    val description: String = ""
)

@Immutable
data class ResumeData(
    val fullName: String = "",
    val jobTitle: String = "",
    val email: String = "",
    val phone: String = "",
    val location: String = "",
    val website: String = "",
    val linkedin: String = "",
    val summary: String = "",
    val experience: List<ResumeExperience> = emptyList(),
    val education: List<ResumeEducation> = emptyList(),
    val skills: List<String> = emptyList(),
    val projects: List<ResumeProject> = emptyList(),
    val certifications: List<String> = emptyList(),
    val languages: List<String> = emptyList(),
    val reverseChronological: Boolean = true,
    val profilePhotoUri: String? = null
) {
    fun hasContactInfo(): Boolean = listOf(email, phone, location, website, linkedin).any { it.isNotBlank() }
    fun contactSummaryLine(separator: String = "  •  "): String =
        listOf(email, phone, location, linkedin, website)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString(separator)

    /** Returns a copy with experience, education, and projects sorted newest-first when enabled. */
    fun orderedForOutput(forceReverseChronological: Boolean = false): ResumeData {
        if (!reverseChronological && !forceReverseChronological) return this
        return copy(
            experience = ResumeChronologySorter.sortExperience(experience),
            education = ResumeChronologySorter.sortEducation(education),
            projects = ResumeChronologySorter.sortProjects(projects)
        )
    }
}

/**
 * Sorts resume entries in reverse-chronological order (most recent first).
 * Understands "Present", "Current", "Now", "Ongoing", full/abbreviated months, and 4-digit years.
 */
object ResumeChronologySorter {
    private val yearRegex = Regex("""\b(19\d{2}|20\d{2})\b""")
    private val ongoingRegex = Regex("""\b(present|current|now|ongoing|today)\b""", RegexOption.IGNORE_CASE)
    private val monthMap = mapOf(
        "jan" to 1, "january" to 1,
        "feb" to 2, "february" to 2,
        "mar" to 3, "march" to 3,
        "apr" to 4, "april" to 4,
        "may" to 5,
        "jun" to 6, "june" to 6,
        "jul" to 7, "july" to 7,
        "aug" to 8, "august" to 8,
        "sep" to 9, "sept" to 9, "september" to 9,
        "oct" to 10, "october" to 10,
        "nov" to 11, "november" to 11,
        "dec" to 12, "december" to 12
    )
    private val monthRegex = Regex(
        """\b(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|aug(?:ust)?|sep(?:t|tember)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)\b""",
        RegexOption.IGNORE_CASE
    )
    private val slashDateRegex = Regex("""\b(0?[1-9]|1[0-2])/(19\d{2}|20\d{2})\b""")

    private data class ChronologyKey(
        val endYear: Int,
        val endMonth: Int,
        val startYear: Int,
        val startMonth: Int,
        val hasDate: Boolean
    )

    private fun parsePeriodKey(rawPeriod: String): ChronologyKey {
        val text = rawPeriod.trim()
        if (text.isEmpty()) return ChronologyKey(0, 0, 0, 0, hasDate = false)

        val isOngoing = ongoingRegex.containsMatchIn(text)
        val parts = text.split(Regex("""\s*(?:–|—|-|to)\s*""", RegexOption.IGNORE_CASE))
        val startPart = parts.firstOrNull().orEmpty()
        val endPart = if (parts.size > 1) parts.last() else startPart

        val allYears = yearRegex.findAll(text).mapNotNull { it.groupValues[1].toIntOrNull() }.toList()
        if (!isOngoing && allYears.isEmpty()) return ChronologyKey(0, 0, 0, 0, hasDate = false)

        val startYear = yearRegex.find(startPart)?.groupValues?.get(1)?.toIntOrNull()
            ?: allYears.minOrNull()
            ?: 0
        val startMonth = parseMonth(startPart)

        val endYear = if (isOngoing) {
            9999
        } else {
            yearRegex.find(endPart)?.groupValues?.get(1)?.toIntOrNull()
                ?: allYears.maxOrNull()
                ?: startYear
        }
        val endMonth = if (isOngoing) 12 else parseMonth(endPart)

        return ChronologyKey(
            endYear = endYear,
            endMonth = endMonth,
            startYear = startYear,
            startMonth = startMonth,
            hasDate = true
        )
    }

    private fun parseMonth(segment: String): Int {
        monthRegex.find(segment)?.let { m ->
            val key = m.groupValues[1].lowercase()
            monthMap[key]?.let { return it }
        }
        slashDateRegex.find(segment)?.let { m ->
            m.groupValues[1].toIntOrNull()?.let { return it }
        }
        return 0
    }

    fun sortExperience(items: List<ResumeExperience>): List<ResumeExperience> =
        sortByPeriod(items) { it.period }

    fun sortEducation(items: List<ResumeEducation>): List<ResumeEducation> =
        sortByPeriod(items) { it.year }

    fun sortProjects(items: List<ResumeProject>): List<ResumeProject> =
        sortByPeriod(items) { it.linkOrYear }

    private fun <T> sortByPeriod(items: List<T>, periodSelector: (T) -> String): List<T> {
        if (items.size <= 1) return items
        return items.withIndex()
            .sortedWith { a, b ->
                val ka = parsePeriodKey(periodSelector(a.value))
                val kb = parsePeriodKey(periodSelector(b.value))
                when {
                    ka.hasDate != kb.hasDate -> if (ka.hasDate) -1 else 1
                    ka.endYear != kb.endYear -> kb.endYear.compareTo(ka.endYear)
                    ka.endMonth != kb.endMonth -> kb.endMonth.compareTo(ka.endMonth)
                    ka.startYear != kb.startYear -> kb.startYear.compareTo(ka.startYear)
                    ka.startMonth != kb.startMonth -> kb.startMonth.compareTo(ka.startMonth)
                    else -> a.index.compareTo(b.index)
                }
            }
            .map { it.value }
    }
}

@Immutable
data class ResumeTemplate(
    val id: String,
    val name: String,
    val subtitle: String,
    val category: ResumeCategory,
    val style: ResumeStyle,
    val defaultPaletteId: String,
    val fontFamily: String,
    val badgeText: String,
    val sampleData: ResumeData,
    val supportsPhoto: Boolean = false
)

object ResumeTemplateCatalog {

    val palettes: List<ResumeColorPalette> = listOf(
        ResumeColorPalette(
            id = "navy",
            name = "Slate Navy",
            primaryHex = "#1E3A5F",
            secondaryHex = "#3E6B99",
            lightBgHex = "#EEF3F8",
            borderHex = "#CBD8E6"
        ),
        ResumeColorPalette(
            id = "terracotta",
            name = "Terracotta",
            primaryHex = "#B44C23",
            secondaryHex = "#D97A50",
            lightBgHex = "#FAF1EC",
            borderHex = "#E9D1C5"
        ),
        ResumeColorPalette(
            id = "emerald",
            name = "Forest",
            primaryHex = "#1F5E4B",
            secondaryHex = "#3A876E",
            lightBgHex = "#EDF5F2",
            borderHex = "#C6DDD5"
        ),
        ResumeColorPalette(
            id = "charcoal",
            name = "Graphite",
            primaryHex = "#2B2D30",
            secondaryHex = "#5A5F66",
            lightBgHex = "#F3F4F6",
            borderHex = "#D7DBE0"
        ),
        ResumeColorPalette(
            id = "indigo",
            name = "Royal Indigo",
            primaryHex = "#3730A3",
            secondaryHex = "#6366F1",
            lightBgHex = "#EEF0FB",
            borderHex = "#D0D4F2"
        ),
        ResumeColorPalette(
            id = "burgundy",
            name = "Burgundy",
            primaryHex = "#6E2438",
            secondaryHex = "#9E465C",
            lightBgHex = "#F8EFF2",
            borderHex = "#E3C9D0"
        ),
        ResumeColorPalette(
            id = "teal",
            name = "Royal Teal",
            primaryHex = "#0F5C6E",
            secondaryHex = "#2A8499",
            lightBgHex = "#ECF5F7",
            borderHex = "#C2DCE2"
        ),
        ResumeColorPalette(
            id = "bronze",
            name = "Warm Bronze",
            primaryHex = "#6B4423",
            secondaryHex = "#9A6B42",
            lightBgHex = "#F7F1EB",
            borderHex = "#DFCBB8"
        ),
        ResumeColorPalette(
            id = "blush",
            name = "Rose Taupe",
            primaryHex = "#6D5450",
            secondaryHex = "#BFA09A",
            lightBgHex = "#EDE0DC",
            borderHex = "#DBC7C2"
        ),
        ResumeColorPalette(
            id = "duotone_teal",
            name = "Teal Amber",
            primaryHex = "#4B7E84",
            secondaryHex = "#E5A267",
            lightBgHex = "#EDF4F5",
            borderHex = "#C2D7DA"
        )
    )

    fun paletteById(id: String): ResumeColorPalette =
        palettes.firstOrNull { it.id == id } ?: palettes.first()

    val defaultSampleData = ResumeData(
        fullName = "Aarav Sharma",
        jobTitle = "Senior Product Designer",
        email = "aarav.sharma@email.com",
        phone = "+91 98765 43210",
        location = "Bengaluru, India",
        website = "aaravsharma.design",
        linkedin = "linkedin.com/in/aaravsharma",
        summary = "Detail-oriented designer with 6+ years of experience crafting clear mobile and web products. Skilled at translating user research into measurable business growth and leading cross-functional design systems.",
        experience = listOf(
            ResumeExperience(
                id = "exp_1",
                role = "Senior Product Designer",
                company = "Northstar Digital",
                location = "Bengaluru",
                period = "2022 – Present",
                highlights = "Led redesign of core onboarding flow, lifting activation by 28%.\nBuilt and maintained a cross-platform design system adopted by 4 product squads.\nPartnered with engineering to cut handoff rework by 35%."
            ),
            ResumeExperience(
                id = "exp_2",
                role = "Product Designer",
                company = "Kiteworks Studio",
                location = "Mumbai",
                period = "2019 – 2022",
                highlights = "Designed end-to-end invoicing and analytics workflows for 120K+ SMB users.\nConducted 40+ moderated usability sessions to validate navigation updates."
            )
        ),
        education = listOf(
            ResumeEducation(
                id = "edu_1",
                degree = "B.Des in Interaction Design",
                institution = "National Institute of Design",
                location = "Ahmedabad",
                year = "2015 – 2019",
                details = "Graduated with First Class Honours"
            )
        ),
        skills = listOf("Product Strategy", "UI/UX Design", "Design Systems", "Figma", "Prototyping", "User Research", "Accessibility", "HTML & CSS"),
        projects = listOf(
            ResumeProject(
                id = "proj_1",
                name = "Pulse Design Kit",
                roleOrTech = "Lead Creator • Tokens & Components",
                linkOrYear = "2024",
                description = "Open-source mobile component library featuring light/dark themes and accessible typography scales."
            )
        ),
        certifications = listOf(
            "Google UX Design Professional Certificate (2023)",
            "WCAG 2.2 Accessibility Specialist (2022)"
        ),
        languages = listOf("English (Fluent)", "Hindi (Native)", "Kannada (Conversational)")
    )

    private val techSampleData = ResumeData(
        fullName = "Rohan Kulkarni",
        jobTitle = "Android & Kotlin Engineer",
        email = "rohan.k@email.com",
        phone = "+91 99001 22334",
        location = "Pune, India",
        website = "github.com/rohankulkarni",
        linkedin = "linkedin.com/in/rohankulkarni",
        summary = "Software engineer specializing in Kotlin, Jetpack Compose, and offline-first mobile architecture. Focused on snappy performance, clean APIs, and reliable automated testing.",
        experience = listOf(
            ResumeExperience(
                id = "tech_exp_1",
                role = "Senior Android Engineer",
                company = "Verge Mobility",
                location = "Pune",
                period = "2022 – Present",
                highlights = "Migrated 18 core screens to Jetpack Compose, reducing UI boilerplate by 42%.\nImproved cold app startup time by 38% via baseline profiles and lazy initialization.\nMentored 3 junior engineers on coroutines, state management, and unit testing."
            ),
            ResumeExperience(
                id = "tech_exp_2",
                role = "Software Engineer",
                company = "CloudLeaf Systems",
                location = "Hyderabad",
                period = "2020 – 2022",
                highlights = "Built real-time offline sync engine serving 50K+ daily field devices.\nAutomated CI checks with Gradle and Robolectric, cutting release regressions."
            )
        ),
        education = listOf(
            ResumeEducation(
                id = "tech_edu_1",
                degree = "B.E. in Computer Science",
                institution = "Pune Institute of Computer Technology",
                location = "Pune",
                year = "2016 – 2020",
                details = "CGPA: 8.9 / 10"
            )
        ),
        skills = listOf("Kotlin", "Jetpack Compose", "Coroutines & Flow", "Room & SQLite", "REST / Ktor", "Git & CI/CD", "Unit Testing", "Java", "Performance Tuning"),
        projects = listOf(
            ResumeProject(
                id = "tech_proj_1",
                name = "DocFlow Offline Engine",
                roleOrTech = "Kotlin • OOXML • PDF",
                linkOrYear = "2024",
                description = "Lightweight document parser and renderer running fully on-device with zero network dependencies."
            ),
            ResumeProject(
                id = "tech_proj_2",
                name = "Compose Charts Lite",
                roleOrTech = "Jetpack Compose • Canvas",
                linkOrYear = "2023",
                description = "Accessible charting library with smooth spring animations and responsive sizing."
            )
        ),
        certifications = listOf(
            "Associate Android Developer (Google)",
            "AWS Certified Cloud Practitioner"
        ),
        languages = listOf("English (Fluent)", "Marathi (Native)", "Hindi (Fluent)")
    )

    private val academicSampleData = ResumeData(
        fullName = "Dr. Meera Iyer",
        jobTitle = "Research Associate — Data Science",
        email = "meera.iyer@university.edu",
        phone = "+91 98450 11223",
        location = "Chennai, India",
        website = "scholar.google.com/meeraiyer",
        linkedin = "linkedin.com/in/meeraiyer",
        summary = "Interdisciplinary researcher focused on applied machine learning, environmental forecasting, and reproducible scientific computing with 8+ peer-reviewed publications.",
        experience = listOf(
            ResumeExperience(
                id = "acad_exp_1",
                role = "Postdoctoral Research Associate",
                company = "Indian Institute of Science",
                location = "Bengaluru",
                period = "2023 – Present",
                highlights = "Lead investigator on regional rainfall anomaly modeling using satellite datasets.\nCo-authored 4 journal papers and supervised 6 graduate thesis students."
            ),
            ResumeExperience(
                id = "acad_exp_2",
                role = "Teaching Assistant",
                company = "IIT Madras",
                location = "Chennai",
                period = "2019 – 2022",
                highlights = "Led weekly labs for Statistical Inference and Python for Data Science (120+ students)."
            )
        ),
        education = listOf(
            ResumeEducation(
                id = "acad_edu_1",
                degree = "Ph.D. in Computational Sciences",
                institution = "IIT Madras",
                location = "Chennai",
                year = "2018 – 2023",
                details = "Thesis: Spatio-Temporal Forecasting Models for Monsoon Variability"
            ),
            ResumeEducation(
                id = "acad_edu_2",
                degree = "M.Sc. in Mathematics",
                institution = "University of Madras",
                location = "Chennai",
                year = "2016 – 2018",
                details = "Gold Medalist · 9.4 CGPA"
            )
        ),
        skills = listOf("Python", "R", "Statistical Modeling", "PyTorch", "LaTeX", "Technical Writing", "Data Visualization", "Experimental Design"),
        projects = listOf(
            ResumeProject(
                id = "acad_proj_1",
                name = "South Asia Rainfall Benchmark",
                roleOrTech = "Lead Author • Open Dataset",
                linkOrYear = "2024",
                description = "Curated 30-year gridded precipitation dataset cited by 45+ research teams."
            )
        ),
        certifications = listOf(
            "Best Paper Award — Regional Climate Symposium (2023)",
            "INSPIRE Research Fellowship Recipient"
        ),
        languages = listOf("English (Fluent)", "Tamil (Native)")
    )

    private val fresherSampleData = ResumeData(
        fullName = "Ananya Verma",
        jobTitle = "Computer Science Graduate",
        email = "ananya.verma@email.com",
        phone = "+91 91234 56789",
        location = "Jaipur, India",
        website = "github.com/ananyaverma",
        linkedin = "linkedin.com/in/ananyaverma",
        summary = "Enthusiastic Computer Science graduate passionate about building reliable mobile and web applications. Strong foundation in data structures, Kotlin, and teamwork through hackathons and internships.",
        experience = listOf(
            ResumeExperience(
                id = "fresh_exp_1",
                role = "Software Engineering Intern",
                company = "BrightPath Labs",
                location = "Remote",
                period = "May 2025 – Jul 2025",
                highlights = "Implemented reusable form validation components and reduced bug tickets by 20%.\nWrote unit tests achieving 85% coverage for the profile settings module."
            )
        ),
        education = listOf(
            ResumeEducation(
                id = "fresh_edu_1",
                degree = "B.Tech in Computer Science & Engineering",
                institution = "MNIT Jaipur",
                location = "Jaipur",
                year = "2022 – 2026",
                details = "CGPA: 8.6 / 10 · Coding Club Coordinator"
            ),
            ResumeEducation(
                id = "fresh_edu_2",
                degree = "Higher Secondary (Class XII)",
                institution = "St. Xavier's Senior Secondary",
                location = "Jaipur",
                year = "2022",
                details = "94.2% Aggregate"
            )
        ),
        skills = listOf("Kotlin", "Java", "Python", "SQL", "HTML & CSS", "Git & GitHub", "Problem Solving", "Communication"),
        projects = listOf(
            ResumeProject(
                id = "fresh_proj_1",
                name = "Campus Study Planner",
                roleOrTech = "Android • Kotlin • Room",
                linkOrYear = "2025",
                description = "Offline task and exam timetable tracker built with Jetpack Compose and local notifications."
            ),
            ResumeProject(
                id = "fresh_proj_2",
                name = "Smart Expense Splitter",
                roleOrTech = "Web App • JavaScript",
                linkOrYear = "2024",
                description = "Group bill calculator simplifying hostel and trip settlements in real time."
            )
        ),
        certifications = listOf(
            "Smart India Hackathon Finalist (2024)",
            "Meta Android Developer Basics Certificate"
        ),
        languages = listOf("English (Fluent)", "Hindi (Native)")
    )

    private val executiveChronoSampleData = ResumeData(
        fullName = "Vikram Nair",
        jobTitle = "Director of Operations",
        email = "vikram.nair@email.com",
        phone = "+91 98200 44556",
        location = "Mumbai, India",
        website = "vikramnair.pro",
        linkedin = "linkedin.com/in/vikramnair",
        summary = "Strategic operations leader with 11+ years driving revenue growth, supply-chain efficiency, and high-performing teams across fintech and logistics. Proven record scaling multi-region operations in reverse-chronological career progression.",
        experience = listOf(
            ResumeExperience(
                id = "exec_exp_1",
                role = "Director of Operations",
                company = "AxisLogistics Corp",
                location = "Mumbai",
                period = "Mar 2022 – Present",
                highlights = "Directed 180+ staff across 6 regional hubs, cutting delivery cycle times by 29%.\nReduced annual operating costs by ₹14 Cr through automated fleet scheduling.\nEstablished quarterly OKRs and executive dashboards for C-suite reviews."
            ),
            ResumeExperience(
                id = "exec_exp_2",
                role = "Senior Operations Manager",
                company = "PayBridge Technologies",
                location = "Bengaluru",
                period = "Jan 2019 – Feb 2022",
                highlights = "Scaled merchant onboarding operations from 12K to 95K accounts in 24 months.\nImproved SLA compliance from 88% to 99.2% while lowering escalation backlog by 61%."
            ),
            ResumeExperience(
                id = "exec_exp_3",
                role = "Operations Analyst",
                company = "Crescent Consulting",
                location = "Pune",
                period = "Jun 2015 – Dec 2018",
                highlights = "Modeled workforce capacity plans for 12 enterprise retail and banking clients.\nAutomated weekly KPI packs, saving 14 analyst hours per week."
            )
        ),
        education = listOf(
            ResumeEducation(
                id = "exec_edu_1",
                degree = "MBA in Operations & Strategy",
                institution = "IIM Indore",
                location = "Indore",
                year = "2013 – 2015",
                details = "Dean's Merit List"
            ),
            ResumeEducation(
                id = "exec_edu_2",
                degree = "B.Tech in Mechanical Engineering",
                institution = "NIT Surathkal",
                location = "Mangaluru",
                year = "2009 – 2013",
                details = "First Class with Distinction"
            )
        ),
        skills = listOf("Operations Strategy", "P&L Management", "Process Automation", "Six Sigma Black Belt", "Vendor Negotiation", "Stakeholder Leadership", "Data Analytics", "SLA Governance", "Change Management"),
        projects = listOf(
            ResumeProject(
                id = "exec_proj_1",
                name = "Pan-India Hub Expansion",
                roleOrTech = "Executive Sponsor • 6 Cities",
                linkOrYear = "2024",
                description = "Launched 4 automated sorting centers on schedule and 11% under capital budget."
            )
        ),
        certifications = listOf(
            "Lean Six Sigma Black Belt (ASQ, 2021)",
            "Project Management Professional — PMP (2019)"
        ),
        languages = listOf("English (Fluent)", "Hindi (Fluent)", "Malayalam (Native)"),
        reverseChronological = true
    )

    private val sovereignPhotoSampleData = ResumeData(
        fullName = "Richard Sanchez",
        jobTitle = "Marketing Manager",
        email = "richard.sanchez@email.com",
        phone = "+91 98111 22334",
        location = "Mumbai, India",
        website = "richardsanchez.pro",
        linkedin = "linkedin.com/in/richardsanchez",
        summary = "Results-driven marketing manager with 8+ years leading brand growth, digital campaigns, and high-performing teams. Experienced in turning market research into measurable revenue and lasting customer loyalty.",
        experience = listOf(
            ResumeExperience(
                id = "sov_exp_1",
                role = "Marketing Manager & Specialist",
                company = "Borcelle Studio",
                location = "Mumbai",
                period = "2022 – Present",
                highlights = "Develop and execute comprehensive marketing strategies aligned with company growth goals.\nLead and mentor a 12-member creative and performance marketing team.\nMonitor brand consistency across digital channels, print, and partner campaigns."
            ),
            ResumeExperience(
                id = "sov_exp_2",
                role = "Digital Marketing Lead",
                company = "Fauget Studio",
                location = "Bengaluru",
                period = "2019 – 2022",
                highlights = "Managed annual marketing budget and improved ROI by 34% through channel optimization.\nOversaw market research to spot emerging trends and launch 6 product campaigns."
            ),
            ResumeExperience(
                id = "sov_exp_3",
                role = "Brand Marketing Executive",
                company = "Studio Shodwe",
                location = "Pune",
                period = "2017 – 2019",
                highlights = "Built strong relationships with media partners, agencies, and enterprise vendors.\nMaintained campaign calendars and tracked weekly engagement analytics."
            )
        ),
        education = listOf(
            ResumeEducation(
                id = "sov_edu_1",
                degree = "Master of Business Management",
                institution = "Wardiere University",
                location = "Mumbai",
                year = "2015 – 2017",
                details = "GPA: 3.8 / 4.0"
            ),
            ResumeEducation(
                id = "sov_edu_2",
                degree = "Bachelor of Business Management",
                institution = "Wardiere University",
                location = "Mumbai",
                year = "2012 – 2015",
                details = "First Class Honours"
            )
        ),
        skills = listOf("Project Management", "Public Relations", "Teamwork", "Time Management", "Leadership", "Effective Communication", "Critical Thinking", "Digital Marketing"),
        certifications = listOf("Reference: Estelle Darcy, CTO — Wardiere Inc."),
        languages = listOf("English (Fluent)", "Hindi (Fluent)", "French (Basic)"),
        reverseChronological = true
    )

    private val velvetPhotoSampleData = ResumeData(
        fullName = "Greta Mae Evans",
        jobTitle = "Student",
        email = "greta.evans@email.com",
        phone = "+91 97654 32109",
        location = "Pune, India",
        summary = "Business Administration student. I consider myself a responsible, organized, and adaptable person eager to contribute and learn in my first professional role.",
        experience = listOf(
            ResumeExperience(
                id = "vel_exp_1",
                role = "Volunteer Coordinator",
                company = "Ingoude Company",
                location = "Pune",
                period = "2024 – Present",
                highlights = "Participated in community collections and organized logistics for local schools.\nCoordinated a team of 10 student volunteers for weekend outreach drives."
            )
        ),
        education = listOf(
            ResumeEducation(
                id = "vel_edu_1",
                degree = "Bachelor of Business Administration",
                institution = "Borcelle University",
                location = "Pune",
                year = "2022 – 2026",
                details = "Business Administration career, in progress."
            ),
            ResumeEducation(
                id = "vel_edu_2",
                degree = "High School Diploma",
                institution = "Borcelle School",
                location = "Pune",
                year = "2019 – 2022",
                details = "Graduated with Distinction"
            )
        ),
        skills = listOf("Text Processor", "Spreadsheet Analysis", "Slide Presentation", "Team Coordination", "Written Communication"),
        languages = listOf("Native English", "Conversational Hindi", "Basic Spanish"),
        reverseChronological = true
    )

    private val mosaicPhotoSampleData = ResumeData(
        fullName = "Ananya Verma",
        jobTitle = "Software Developer",
        email = "ananya.verma@email.com",
        phone = "+91 97569 36281",
        location = "Bengaluru, India",
        linkedin = "linkedin.com/in/ananyaverma",
        website = "github.com/ananyaverma",
        summary = "Enthusiastic fresher seeking a software development role to apply project experience in AI, web development, and data analysis, and contribute to reliable, innovative products.",
        experience = listOf(
            ResumeExperience(
                id = "mos_exp_1",
                role = "Software Development Intern",
                company = "GHI Tech",
                location = "Remote",
                period = "3 months · 2025",
                highlights = "Developed backend REST APIs for client applications using Python and SQL.\nAssisted in automated testing, debugging modules, and code reviews."
            )
        ),
        education = listOf(
            ResumeEducation(
                id = "mos_edu_1",
                degree = "B.Tech in Computer Science",
                institution = "DEF University",
                location = "Bengaluru",
                year = "2025",
                details = "GPA: 8.7 / 10 · Coursework: Machine Learning, DBMS, Web Technologies"
            )
        ),
        projects = listOf(
            ResumeProject(
                id = "mos_proj_1",
                name = "AI Chatbot for Customer Support",
                roleOrTech = "Python • NLP",
                linkOrYear = "2025",
                description = "Reduced query response time by 40% and improved customer satisfaction scores."
            ),
            ResumeProject(
                id = "mos_proj_2",
                name = "E-Commerce Recommendation Engine",
                roleOrTech = "Python • Collaborative Filtering",
                linkOrYear = "2024",
                description = "Increased product recommendation accuracy by 25% across test catalogs."
            ),
            ResumeProject(
                id = "mos_proj_3",
                name = "Mobile Puzzle Game App",
                roleOrTech = "Unity • C#",
                linkOrYear = "2024",
                description = "Designed and deployed an offline game achieving 500+ downloads on Play Store."
            )
        ),
        skills = listOf("Python", "Java", "C#", "TensorFlow", "Unity", "Git", "SQL", "Analytical Thinking", "Problem Solving", "Collaboration"),
        certifications = listOf(
            "Machine Learning Certificate (2024)",
            "Advanced Python Programming (2024)",
            "Full Stack Web Development (2023)",
            "Winner, National Hackathon (2023)"
        ),
        languages = listOf("English (Fluent)", "Hindi (Native)"),
        reverseChronological = true
    )

    val templates: List<ResumeTemplate> = listOf(
        ResumeTemplate(
            id = "meridian",
            name = "Meridian",
            subtitle = "Two-column sidebar layout",
            category = ResumeCategory.MODERN,
            style = ResumeStyle.MODERN_SIDEBAR,
            defaultPaletteId = "navy",
            fontFamily = "Calibri",
            badgeText = "Popular",
            sampleData = defaultSampleData
        ),
        ResumeTemplate(
            id = "vanguard",
            name = "Vanguard",
            subtitle = "Bold top header banner",
            category = ResumeCategory.MODERN,
            style = ResumeStyle.EXECUTIVE_BANNER,
            defaultPaletteId = "charcoal",
            fontFamily = "Calibri",
            badgeText = "Executive",
            sampleData = defaultSampleData
        ),
        ResumeTemplate(
            id = "oxford",
            name = "Oxford",
            subtitle = "Classic centered serif CV",
            category = ResumeCategory.CLASSIC,
            style = ResumeStyle.CLASSIC_SERIF,
            defaultPaletteId = "burgundy",
            fontFamily = "Georgia",
            badgeText = "ATS Ready",
            sampleData = defaultSampleData
        ),
        ResumeTemplate(
            id = "aura",
            name = "Aura",
            subtitle = "Clean minimal whitespace",
            category = ResumeCategory.CLASSIC,
            style = ResumeStyle.MINIMAL_CLEAN,
            defaultPaletteId = "emerald",
            fontFamily = "Calibri",
            badgeText = "Minimal",
            sampleData = defaultSampleData
        ),
        ResumeTemplate(
            id = "atelier",
            name = "Atelier",
            subtitle = "Accent stripe & tinted grid",
            category = ResumeCategory.CREATIVE,
            style = ResumeStyle.CREATIVE_ACCENT,
            defaultPaletteId = "terracotta",
            fontFamily = "Calibri",
            badgeText = "Creative",
            sampleData = defaultSampleData
        ),
        ResumeTemplate(
            id = "terminal",
            name = "Terminal",
            subtitle = "Projects & tech stack first",
            category = ResumeCategory.TECH,
            style = ResumeStyle.TECH_DEVELOPER,
            defaultPaletteId = "indigo",
            fontFamily = "Calibri",
            badgeText = "Developer",
            sampleData = techSampleData
        ),
        ResumeTemplate(
            id = "scholar",
            name = "Scholar",
            subtitle = "Structured academic CV",
            category = ResumeCategory.CLASSIC,
            style = ResumeStyle.ACADEMIC_CV,
            defaultPaletteId = "navy",
            fontFamily = "Georgia",
            badgeText = "Academic",
            sampleData = academicSampleData
        ),
        ResumeTemplate(
            id = "horizon",
            name = "Horizon",
            subtitle = "Crisp 1-page starter CV",
            category = ResumeCategory.FRESHER,
            style = ResumeStyle.FRESHER_COMPACT,
            defaultPaletteId = "emerald",
            fontFamily = "Calibri",
            badgeText = "Fresher",
            sampleData = fresherSampleData
        ),
        ResumeTemplate(
            id = "chronicle",
            name = "Chronicle",
            subtitle = "ATS reverse-chronological",
            category = ResumeCategory.CHRONOLOGICAL,
            style = ResumeStyle.REVERSE_CHRONOLOGICAL,
            defaultPaletteId = "navy",
            fontFamily = "Calibri",
            badgeText = "ATS Chrono",
            sampleData = executiveChronoSampleData
        ),
        ResumeTemplate(
            id = "cascade",
            name = "Cascade",
            subtitle = "Accent vertical timeline",
            category = ResumeCategory.CHRONOLOGICAL,
            style = ResumeStyle.TIMELINE_CHRONO,
            defaultPaletteId = "teal",
            fontFamily = "Calibri",
            badgeText = "Timeline",
            sampleData = executiveChronoSampleData
        ),
        ResumeTemplate(
            id = "monarch",
            name = "Monarch",
            subtitle = "Executive leadership CV",
            category = ResumeCategory.EXECUTIVE,
            style = ResumeStyle.BOARDROOM_EXECUTIVE,
            defaultPaletteId = "bronze",
            fontFamily = "Georgia",
            badgeText = "C-Suite",
            sampleData = executiveChronoSampleData
        ),
        ResumeTemplate(
            id = "editorial",
            name = "Editorial",
            subtitle = "Clean split two-column",
            category = ResumeCategory.MODERN,
            style = ResumeStyle.TWO_COLUMN_CLEAN,
            defaultPaletteId = "charcoal",
            fontFamily = "Calibri",
            badgeText = "Two-Column",
            sampleData = defaultSampleData
        ),
        ResumeTemplate(
            id = "blueprint",
            name = "Blueprint",
            subtitle = "Compact 1-page pro CV",
            category = ResumeCategory.TECH,
            style = ResumeStyle.COMPACT_PRO,
            defaultPaletteId = "teal",
            fontFamily = "Calibri",
            badgeText = "Dense Pro",
            sampleData = techSampleData
        ),
        ResumeTemplate(
            id = "veritas",
            name = "Veritas",
            subtitle = "Classic corporate chrono",
            category = ResumeCategory.CHRONOLOGICAL,
            style = ResumeStyle.CLASSIC_CHRONO,
            defaultPaletteId = "charcoal",
            fontFamily = "Georgia",
            badgeText = "Corporate",
            sampleData = executiveChronoSampleData
        ),
        ResumeTemplate(
            id = "sovereign",
            name = "Sovereign",
            subtitle = "Dark banner + round photo",
            category = ResumeCategory.PHOTO,
            style = ResumeStyle.PHOTO_BANNER_SIDEBAR,
            defaultPaletteId = "navy",
            fontFamily = "Calibri",
            badgeText = "Photo CV",
            sampleData = sovereignPhotoSampleData,
            supportsPhoto = true
        ),
        ResumeTemplate(
            id = "velvet",
            name = "Velvet",
            subtitle = "Soft sidebar + portrait",
            category = ResumeCategory.PHOTO,
            style = ResumeStyle.PHOTO_MINIMAL_SIDEBAR,
            defaultPaletteId = "blush",
            fontFamily = "Calibri",
            badgeText = "Photo CV",
            sampleData = velvetPhotoSampleData,
            supportsPhoto = true
        ),
        ResumeTemplate(
            id = "mosaic",
            name = "Mosaic",
            subtitle = "Duotone teal + photo card",
            category = ResumeCategory.PHOTO,
            style = ResumeStyle.PHOTO_DUOTONE_SPLIT,
            defaultPaletteId = "duotone_teal",
            fontFamily = "Calibri",
            badgeText = "Photo CV",
            sampleData = mosaicPhotoSampleData,
            supportsPhoto = true
        )
    )

    fun templateById(id: String): ResumeTemplate =
        templates.firstOrNull { it.id == id } ?: templates.first()

    fun emptyData(): ResumeData = ResumeData(
        experience = listOf(ResumeExperience()),
        education = listOf(ResumeEducation()),
        projects = listOf(ResumeProject())
    )
}
