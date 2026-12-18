package com.nidoham.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TermuxCommandPolicyTest {

    @Test
    fun `allows only supported exact commands`() {
        TermuxCommandPolicy.supportedCommands.forEach { command ->
            assertNull(TermuxCommandPolicy.validationError(command))
        }
        assertNull(TermuxCommandPolicy.validationError("  pwd  "))
    }

    @Test
    fun `rejects shell syntax and commands outside the allowlist`() {
        listOf(
            "",
            "rm -rf .",
            "ls; id",
            "pwd && uname",
            "echo \$(whoami)",
            "curl https://example.com",
        ).forEach { command ->
            assertNotNull(TermuxCommandPolicy.validationError(command))
        }
    }

    @Test
    fun `only allowlisted utilities and programming languages can be installed`() {
        assertTrue(
            TermuxCommandPolicy.installablePackages.containsAll(
                setOf("python", "nodejs", "ruby", "golang", "rust"),
            ),
        )
        TermuxCommandPolicy.installablePackages.forEach { packageName ->
            assertNull(TermuxCommandPolicy.packageValidationError(packageName))
        }
        assertNull(TermuxCommandPolicy.packageValidationError("java"))
        assertEquals("openjdk-17", TermuxCommandPolicy.termuxPackageName("java"))
        assertNotNull(TermuxCommandPolicy.packageValidationError("nmap"))
        assertNotNull(TermuxCommandPolicy.packageValidationError("python; nmap"))
    }

    @Test
    fun `package commands use the requested allowlisted package`() {
        TermuxCommandPolicy.installablePackages.forEach { packageName ->
            assertEquals(
                "pkg install -y $packageName",
                TermuxCommandPolicy.packageCommand(packageName, install = true),
            )
        }
        assertEquals(
            "pkg uninstall -y python",
            TermuxCommandPolicy.packageCommand("python", install = false),
        )
        assertEquals(
            "pkg install -y openjdk-17",
            TermuxCommandPolicy.packageCommand("java", install = true),
        )
        assertNull(TermuxCommandPolicy.packageCommand("python; id", install = true))
    }
}
