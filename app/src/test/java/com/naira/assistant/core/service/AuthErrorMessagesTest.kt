package com.naira.assistant.core.service

import org.junit.Assert.assertEquals
import org.junit.Test

class AuthErrorMessagesTest {
    @Test
    fun existingAccountGetsSpecificMessage() {
        val message = AuthErrorMessages.messageFor(
            IllegalStateException("User already registered"),
        )

        assertEquals("An account with this email already exists.", message)
    }

    @Test
    fun weakPasswordGetsSpecificMessage() {
        val message = AuthErrorMessages.messageFor(
            IllegalStateException("Password should be at least 6 characters"),
        )

        assertEquals("That password is too weak. Try a longer one.", message)
    }

    @Test
    fun invalidEmailGetsSpecificMessage() {
        val message = AuthErrorMessages.messageFor(
            IllegalStateException("Email address is invalid"),
        )

        assertEquals("Enter a valid email address.", message)
    }

    @Test
    fun missingSupabaseConfigurationExplainsHowToFixIt() {
        val message = AuthErrorMessages.messageFor(
            IllegalStateException("Supabase isn't configured"),
        )

        assertEquals(
            "Supabase isn't configured for this build. Add the project URL and publishable key to local.properties, Gradle properties, or environment variables, then sync Gradle.",
            message,
        )
    }

    @Test
    fun unconfirmedEmailExplainsNextStep() {
        val message = AuthErrorMessages.messageFor(
            IllegalStateException("Email not confirmed"),
        )

        assertEquals("Confirm your email from the message in your inbox, then sign in.", message)
    }

    @Test
    fun expiredAuthLinkCanBeRequestedAgain() {
        val message = AuthErrorMessages.messageFor(
            IllegalStateException("otp_expired"),
        )

        assertEquals(
            "This authentication link is invalid or expired. Request a new link and try again.",
            message,
        )
    }

    @Test
    fun unknownServerErrorKeepsSafeFallback() {
        val message = AuthErrorMessages.messageFor(
            IllegalStateException("Unexpected server response"),
        )

        assertEquals("Something went wrong. Please try again.", message)
    }
}
