package com.naira.assistant.sandbox

/** Supported arm64 userlands; the selected environment shares Naira's separate home mount. */
enum class SandboxDistribution(
    val id: String,
    val displayName: String,
    val versionLabel: String,
    val description: String,
    val usesApt: Boolean,
    val quickPackages: List<String>,
    val archiveBytes: Long,
) {
    ALPINE(
        id = "alpine",
        displayName = "Alpine",
        versionLabel = "3.21",
        description = "Tiny musl Linux with apk. Fastest to download and install.",
        usesApt = false,
        quickPackages = listOf("python3", "py3-pip", "nodejs", "npm", "git", "curl", "wget", "openssh", "build-base", "htop"),
        archiveBytes = 3_851_686L,
    ),
    DEBIAN(
        id = "debian",
        displayName = "Debian",
        versionLabel = "13 (trixie)",
        description = "Full glibc Linux with apt. Best package compatibility.",
        usesApt = true,
        quickPackages = listOf("python3", "python3-pip", "nodejs", "npm", "git", "curl", "wget", "openssh-client", "build-essential", "htop"),
        archiveBytes = 49_778_695L,
    ),
    UBUNTU(
        id = "ubuntu",
        displayName = "Ubuntu",
        versionLabel = "24.04 LTS (Noble)",
        description = "Ubuntu 24.04 LTS with apt. Familiar and widely documented.",
        usesApt = true,
        quickPackages = listOf("python3", "python3-pip", "nodejs", "npm", "git", "curl", "wget", "openssh-client", "build-essential", "htop"),
        archiveBytes = 29_936_675L,
    );

    companion object {
        /** Existing installations without a stored selection remain Alpine. */
        fun fromId(id: String?): SandboxDistribution = entries.firstOrNull { it.id == id } ?: ALPINE
    }
}