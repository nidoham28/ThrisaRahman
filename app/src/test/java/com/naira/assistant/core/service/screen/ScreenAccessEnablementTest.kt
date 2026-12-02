package com.naira.assistant.core.service.screen

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Covers the rules that decide whether screen access counts as granted.
 *
 * A false positive here makes the UI and the AI claim screen access works when
 * it does not; a false negative makes a granted permission look missing. Both
 * sides are asserted.
 */
class ScreenAccessEnablementTest {

    private val packageName = "com.naira.assistant"
    private val serviceClass =
        "com.naira.assistant.core.service.screen.NairaAccessibilityService"

    private val shortForm = "$packageName/.core.service.screen.NairaAccessibilityService"
    private val longForm = "$packageName/$serviceClass"

    @Test
    fun `short-form entry matches the service`() {
        assertTrue(isServiceEnabledInList(shortForm, packageName, serviceClass))
    }

    @Test
    fun `fully-qualified entry matches the service`() {
        assertTrue(isServiceEnabledInList(longForm, packageName, serviceClass))
    }

    @Test
    fun `service is found among other enabled services`() {
        val enabled = "com.other.app/.OtherService:$shortForm:com.third.app/.Third"
        assertTrue(isServiceEnabledInList(enabled, packageName, serviceClass))
    }

    @Test
    fun `service is found when trailing separator is present`() {
        val enabled = "$shortForm:"
        assertTrue(isServiceEnabledInList(enabled, packageName, serviceClass))
    }

    @Test
    fun `service is found when entries carry surrounding whitespace`() {
        val enabled = " com.other.app/.OtherService : $shortForm "
        assertTrue(isServiceEnabledInList(enabled, packageName, serviceClass))
    }

    @Test
    fun `null and blank settings do not report the service as enabled`() {
        assertFalse(isServiceEnabledInList(null, packageName, serviceClass))
        assertFalse(isServiceEnabledInList("", packageName, serviceClass))
    }

    @Test
    fun `same class name in another package does not match`() {
        val enabled = "com.evil.app/.core.service.screen.NairaAccessibilityService"
        assertFalse(isServiceEnabledInList(enabled, packageName, serviceClass))
    }

    @Test
    fun `different class in the same package does not match`() {
        assertFalse(
            isServiceEnabledInList(
                "$packageName/.core.service.screen.OtherService",
                packageName,
                serviceClass,
            )
        )
    }

    @Test
    fun `malformed entries never match`() {
        assertFalse(isServiceEnabledInList("/.NoPackage", packageName, serviceClass))
        assertFalse(isServiceEnabledInList("$packageName/", packageName, serviceClass))
        assertFalse(isServiceEnabledInList(packageName, packageName, serviceClass))
        assertFalse(isServiceEnabledInList(":::", packageName, serviceClass))
    }

    @Test
    fun `relative class name is resolved against the entry package`() {
        assertTrue(flattenedServiceMatches(shortForm, packageName, serviceClass))
        // A relative name inside a package that is not ours must not resolve to us.
        assertFalse(flattenedServiceMatches("com.other.app/.Svc", packageName, ".Svc"))
    }
}
