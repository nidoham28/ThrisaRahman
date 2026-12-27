package com.naira.assistant.terminal.sandbox.manager

import android.content.Context
import com.naira.assistant.R

/** User-facing snackbar texts of the terminal manager, in one place. */
internal class SandboxMessages(private val context: Context) {
    fun error(message: String): String = context.getString(R.string.sandbox_snackbar_error, message)
    fun distributionBusy(): String = context.getString(R.string.sandbox_distribution_busy)
    fun installed(name: String): String = context.getString(R.string.sandbox_snackbar_installed, name)
    fun installFailed(name: String): String = context.getString(R.string.sandbox_snackbar_install_failed, name)
    fun removed(name: String): String = context.getString(R.string.sandbox_snackbar_removed, name)
    fun removeFailed(name: String): String = context.getString(R.string.sandbox_snackbar_remove_failed, name)
    fun upgradeFailed(): String = context.getString(R.string.sandbox_snackbar_upgrade_failed)
    fun upgraded(count: Int): String = context.getString(R.string.sandbox_snackbar_upgrade_done, count)
    fun nothingUpgraded(): String = context.getString(R.string.sandbox_snackbar_upgrade_none)
    fun resetDone(): String = context.getString(R.string.sandbox_snackbar_reset)
    fun resetFailed(): String = context.getString(R.string.sandbox_snackbar_reset_failed)
}
