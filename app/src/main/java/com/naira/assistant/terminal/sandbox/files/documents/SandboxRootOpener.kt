package com.naira.assistant.terminal.sandbox.files.documents

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.DocumentsContract
import com.naira.assistant.terminal.sandbox.SandboxRuntime

/** Opens the sandbox in the system file picker. */
object SandboxRootOpener {

    /** Open the current sandbox root, falling back to a picker that starts in that distribution. */
    fun Context.openSandboxRoot(authority: String = "$packageName.${SandboxDocumentsProvider.DEFAULT_AUTHORITY_SUFFIX}") {
        val rootUri = DocumentsContract.buildRootUri(authority, SandboxDocumentsProvider.ROOT_ID)
        val grantFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(rootUri, "vnd.android.document/root")
            addCategory(Intent.CATEGORY_DEFAULT)
            addFlags(grantFlags)
            if (this@openSandboxRoot !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            startActivity(viewIntent)
        } catch (_: Exception) {
            openSandboxRootPicker(authority)
        }
    }

    fun Context.openSandboxRootPicker(authority: String) {
        val distribution = runCatching {
            SandboxRuntime.manager(applicationContext).distribution.value
        }.getOrNull()
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && distribution != null) {
                val treeUri = DocumentsContract.buildTreeDocumentUri(
                    authority, SandboxDocumentsProvider.rootDocumentId(distribution),
                )
                putExtra(DocumentsContract.EXTRA_INITIAL_URI, treeUri)
            }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            if (this@openSandboxRootPicker !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(intent)
    }

}
