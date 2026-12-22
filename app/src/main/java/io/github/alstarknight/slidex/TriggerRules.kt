package io.github.alstarknight.slidex

/** Whether the trigger hides in the listed apps, or shows only in them. */
enum class AppListMode { BLACKLIST, WHITELIST }

/**
 * Whether the trigger may show while [front] is the app in front. A whitelist still shows it in SlideX itself, so
 * its settings can be tried out, and while the app in front is unknown because the accessibility service is off.
 */
fun triggerAllowedIn(front: String?, mode: AppListMode, apps: Set<String>, ownPackage: String): Boolean = when {
    front == null -> true
    mode == AppListMode.BLACKLIST -> front !in apps
    else -> front in apps || front == ownPackage
}

/** How long the button in the ongoing notification hides the trigger, in minutes; the first is the default. */
val TEMP_HIDE_MINUTES = listOf(5, 1, 15, 30)

/** The saved hiding time, or the default when the saved one is not offered any more. */
fun allowedTempHideMinutes(saved: Int): Int = saved.takeIf { it in TEMP_HIDE_MINUTES } ?: TEMP_HIDE_MINUTES.first()
