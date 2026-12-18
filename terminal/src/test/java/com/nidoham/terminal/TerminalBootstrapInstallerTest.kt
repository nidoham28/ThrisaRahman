package com.nidoham.terminal

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TerminalBootstrapInstallerTest {
    @Test
    fun updateAlternativesWrapperUsesCurrentPrefixForDpkgPaths() {
        val prefix = "/data/user/0/com.example.app/files/usr"

        val wrapper = updateAlternativesWrapper(prefix)

        assertTrue(wrapper.startsWith("#!$prefix/bin/bash\n"))
        assertTrue(wrapper.contains("--admindir \"\$prefix/var/lib/dpkg/alternatives\""))
        assertTrue(wrapper.contains("--altdir \"\$prefix/etc/alternatives\""))
        assertTrue(wrapper.contains("--instdir \"\$prefix\""))
        assertTrue(wrapper.contains("--log \"\$prefix/var/log/alternatives.log\""))
        assertFalse(wrapper.contains("--admindir="))
        assertTrue(wrapper.contains("\"\$@\""))
        assertFalse(wrapper.contains("/data/data/com.termux"))
    }
}
