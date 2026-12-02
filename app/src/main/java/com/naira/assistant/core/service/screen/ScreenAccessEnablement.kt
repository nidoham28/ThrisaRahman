package com.naira.assistant.core.service.screen

/**
 * Pure parsing helpers for the system accessibility enablement list.
 *
 * Android stores enabled services in `Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES`
 * as a colon-delimited list of flattened [android.content.ComponentName] values,
 * for example:
 *
 * ```
 * com.naira.assistant/.core.service.screen.NairaAccessibilityService:com.other.app/.Svc
 * ```
 *
 * The platform `ComponentName.unflattenFromString` cannot be exercised from JVM
 * unit tests (the android.jar stubs return null), so the parsing lives here as
 * plain string logic. That keeps the matching rules — the part that decides
 * whether screen access is granted — verifiable without a device.
 */

/** Separator between flattened component names in the settings value. */
internal const val ENABLED_SERVICES_SEPARATOR = ':'

/**
 * True when [enabledServices] (the raw secure-settings value) lists the
 * component identified by [packageName] and [serviceClassName].
 *
 * [serviceClassName] must be the fully qualified class name; the list may store
 * it in either the short form (`pkg/.Svc`) or the fully qualified form
 * (`pkg/pkg.Svc`).
 */
internal fun isServiceEnabledInList(
    enabledServices: String?,
    packageName: String,
    serviceClassName: String,
): Boolean {
    if (enabledServices.isNullOrEmpty()) return false
    return enabledServices
        .split(ENABLED_SERVICES_SEPARATOR)
        .any { entry -> flattenedServiceMatches(entry, packageName, serviceClassName) }
}

/**
 * True when a single flattened `package/class` [entry] refers to the component.
 *
 * Malformed entries (no separator, empty package, relative class in a different
 * package) simply do not match; a corrupt entry must never make an unrelated
 * service look enabled.
 */
internal fun flattenedServiceMatches(
    entry: String,
    packageName: String,
    serviceClassName: String,
): Boolean {
    val trimmed = entry.trim()
    if (trimmed.isEmpty()) return false

    val separator = trimmed.indexOf('/')
    if (separator <= 0 || separator == trimmed.lastIndex) return false

    val entryPackage = trimmed.substring(0, separator)
    if (entryPackage != packageName) return false

    val entryClass = trimmed.substring(separator + 1)
    val resolvedClass = if (entryClass.startsWith('.')) {
        entryPackage + entryClass
    } else {
        entryClass
    }
    return resolvedClass == serviceClassName
}
