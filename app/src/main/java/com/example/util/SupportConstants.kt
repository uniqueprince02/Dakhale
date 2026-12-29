package com.example.util

object SupportConstants {
    const val SUPPORT_EMAIL = "uniqueprince0002@gmail.com"
    const val INSTAGRAM_URL = "https://www.instagram.com/the_prathap?cnvx=dmZseTVuN2V5ZnFl"
    const val COFFEE_URL = "https://buymeacoffee.com/princeprojects"
    const val SUPPORT_UPI_ID = "prathap.r24@ptyes"
    const val SUPPORT_UPI_NAME = "Prathap R"
    const val SUPPORT_EMAIL_SUBJECT = "Dakhale Support"
    // Single constant for the GitHub Releases repository ("owner/repo").
    // If the repository is renamed (e.g. uniqueprince02/Dakhale), update only UPDATE_REPO.
    const val UPDATE_REPO = "uniqueprince02/Paperly"
    const val GITHUB_REPO = UPDATE_REPO
    const val GITHUB_REPO_URL = "https://github.com/$UPDATE_REPO"
    const val WEBSITE_URL = "https://uniqueprince02.github.io/Dakhale/"
    const val PRIVACY_POLICY_URL = "https://uniqueprince02.github.io/Dakhale/#privacy"
    const val HELP_URL = "https://uniqueprince02.github.io/Dakhale/#help"

    // Admin developer profile & companion apps catalog
    const val ADMIN_GITHUB_USERNAME = "uniqueprince02"
    const val ADMIN_GITHUB_PROFILE_URL = "https://github.com/uniqueprince02"
    const val ADMIN_GITHUB_REPOS_URL = "https://github.com/uniqueprince02?tab=repositories"

    data class AdminOtherAppInfo(
        val id: String,
        val name: String,
        val subtitle: String,
        val badge: String,
        val githubUrl: String
    )

    val ADMIN_OTHER_APPS: List<AdminOtherAppInfo> = listOf(
        AdminOtherAppInfo(
            id = "snapwisp",
            name = "Snapwisp",
            subtitle = "By @$ADMIN_GITHUB_USERNAME \u2022 View app info & releases on GitHub",
            badge = "App",
            githubUrl = "https://github.com/$ADMIN_GITHUB_USERNAME/Snapwisp"
        ),
        AdminOtherAppInfo(
            id = "dhaari",
            name = "Dhaari",
            subtitle = "By @$ADMIN_GITHUB_USERNAME \u2022 View app info & releases on GitHub",
            badge = "App",
            githubUrl = "https://github.com/$ADMIN_GITHUB_USERNAME/Dhaari"
        )
    )
}
