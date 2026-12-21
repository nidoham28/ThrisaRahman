package com.nidoham.terminal

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TermuxCommandPolicyTest {

    @Test
    fun `allows ordinary package management without approval`() {
        listOf(
            "pkg install python",
            "pkg uninstall an-unlisted-package",
            "pkg update",
            "pkg upgrade",
            "pkg show jq",
            "apt install another-package -y",
            "dpkg-query -W python",
        ).forEach { command ->
            assertNull(command, TermuxCommandPolicy.validationError(command))
            assertFalse(command, TermuxCommandPolicy.requiresApproval(command))
        }
    }

    @Test
    fun `adds noninteractive confirmation to package mutations`() {
        assertEquals(
            "pkg install python -y",
            TermuxCommandPolicy.nonInteractiveCommand("pkg install python"),
        )
        assertEquals(
            "apt remove python -y",
            TermuxCommandPolicy.nonInteractiveCommand("apt remove python"),
        )
        assertEquals(
            "pkg upgrade -y",
            TermuxCommandPolicy.nonInteractiveCommand("pkg upgrade"),
        )
        assertEquals(
            "pkg install python -y",
            TermuxCommandPolicy.nonInteractiveCommand("pkg install python -y"),
        )
        assertEquals(
            "pkg update",
            TermuxCommandPolicy.nonInteractiveCommand("pkg update"),
        )
    }

    @Test
    fun `allows safe workspace commands without approval`() {
        listOf(
            "pwd",
            "ls -la",
            "mkdir reports",
            "touch notes.txt",
        ).forEach { command ->
            assertNull(command, TermuxCommandPolicy.validationError(command))
            assertFalse(command, TermuxCommandPolicy.requiresApproval(command))
        }
    }

    @Test
    fun `requires approval for phone data info network and non-workspace scripts`() {
        listOf(
            "cat /sdcard/Documents/notes.txt",
            "getprop ro.build.version.release",
            "termux-sms-list",
            "df -h",
            "python3 /sdcard/analysis.py",
            "bash /data/setup.sh",
            "curl https://example.com",
            "unknown-safe-tool --version",
        ).forEach { command ->
            assertNull(command, TermuxCommandPolicy.validationError(command))
            assertTrue(command, TermuxCommandPolicy.requiresApproval(command))
        }
    }

    @Test
    fun `runs workspace scripts of supported formats without approval`() {
        listOf(
            "python3 analysis.py",
            "python -u scripts/hello.py",
            "bash ./setup.sh",
            "node app.js",
            "ruby tool.rb",
            "perl script.pl",
            "lua main.lua",
            "php index.php",
            "./scripts/hello.py",
        ).forEach { command ->
            assertNull(command, TermuxCommandPolicy.validationError(command))
            assertFalse(command, TermuxCommandPolicy.requiresApproval(command))
        }
    }

    @Test
    fun `blocks interpreter mismatches and traversal script paths`() {
        assertNotNull(TermuxCommandPolicy.validationError("python3 ../escape.py"))
        assertNotNull(TermuxCommandPolicy.validationError("python3 /system/evil.py"))
        assertNotNull(TermuxCommandPolicy.validationError("python3 -c print(1)"))
        assertTrue(TermuxCommandPolicy.requiresApproval("node setup.py"))
        assertNotNull(TermuxCommandPolicy.validationError("python3 notes.txt"))
    }

    @Test
    fun `blocks root system and shell escape commands`() {
        listOf(
            "su",
            "sudo id",
            "busybox su",
            "reboot",
            "mount /system",
            "rm -rf /",
            "cat /system/build.prop",
            "pkg install nano; su",
            "echo \$(whoami)",
            "bash -c id",
        ).forEach { command ->
            assertNotNull(command, TermuxCommandPolicy.validationError(command))
            assertFalse(command, TermuxCommandPolicy.requiresApproval(command))
        }
    }

    @Test
    fun `blocks security exploitation tools and packages`() {
        assertNotNull(TermuxCommandPolicy.validationError("nmap localhost"))
        assertNotNull(TermuxCommandPolicy.packageValidationError("nmap"))
        assertNotNull(TermuxCommandPolicy.packageValidationError("netcat-openbsd"))
        assertNull(TermuxCommandPolicy.packageValidationError("python"))
        assertNull(TermuxCommandPolicy.packageValidationError("some-new-package"))
    }

    @Test
    fun `validates package names and maps the java alias`() {
        assertEquals("openjdk-17", TermuxCommandPolicy.termuxPackageName("java"))
        assertEquals("some-new-package", TermuxCommandPolicy.termuxPackageName("some-new-package"))
        assertNull(TermuxCommandPolicy.termuxPackageName("python; nmap"))
        assertNotNull(TermuxCommandPolicy.packageValidationError("../python"))
        assertEquals(
            "pkg install -y python",
            TermuxCommandPolicy.packageCommand("python", install = true),
        )
        assertEquals(
            "pkg uninstall -y python",
            TermuxCommandPolicy.packageCommand("python", install = false),
        )
        assertNull(TermuxCommandPolicy.packageCommand("nmap", install = true))
    }
}
