package com.naira.assistant.presentation.main.pages

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.naira.assistant.core.theme.Aqua
import com.naira.assistant.R
import com.naira.assistant.domain.settings.InterfaceSettingsStorage

@Composable
fun CustomizePage(
    avatarType: String,
    avatarImageUri: String?,
    onSelectType: (String) -> Unit,
    onImageSelected: (String) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            onImageSelected(uri.toString())
        }
    }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.customize_back))
            }
            Text(stringResource(R.string.customize_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.customize_avatar_heading), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text(
            stringResource(R.string.customize_avatar_description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(20.dp))
        AvatarTypeCard(
            title = stringResource(R.string.customize_avatar_orb),
            description = stringResource(R.string.customize_avatar_orb_description),
            selected = avatarType == InterfaceSettingsStorage.AVATAR_TYPE_ORB,
            onClick = { onSelectType(InterfaceSettingsStorage.AVATAR_TYPE_ORB) },
        )
        Spacer(Modifier.height(12.dp))
        AvatarTypeCard(
            title = stringResource(R.string.customize_avatar_female_1),
            description = stringResource(R.string.customize_avatar_female_1_description),
            selected = avatarType == InterfaceSettingsStorage.AVATAR_TYPE_FEMALE_1,
            onClick = { onSelectType(InterfaceSettingsStorage.AVATAR_TYPE_FEMALE_1) },
        )

        if (avatarType == InterfaceSettingsStorage.AVATAR_TYPE_FEMALE_1) {
            Spacer(Modifier.height(16.dp))
            Text(
                stringResource(if (avatarImageUri == null) R.string.customize_avatar_choose_face else R.string.customize_avatar_image_selected),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            if (avatarImageUri == null) {
                Button(onClick = { imagePicker.launch(arrayOf("image/*")) }) {
                    Icon(Icons.Outlined.Image, contentDescription = null)
                    Text("  ${stringResource(R.string.customize_avatar_choose_image)}")
                }
            } else {
                OutlinedButton(onClick = { imagePicker.launch(arrayOf("image/*")) }) {
                    Icon(Icons.Outlined.Image, contentDescription = null)
                    Text("  ${stringResource(R.string.customize_avatar_change_image)}")
                }
            }
        }
    }
}

@Composable
private fun AvatarTypeCard(
    title: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth().selectable(
            selected = selected,
            role = Role.RadioButton,
            onClick = onClick,
        ),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = if (selected) BorderStroke(1.5.dp, Aqua) else null,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (selected) Icon(Icons.Outlined.CheckCircle, contentDescription = stringResource(R.string.customize_avatar_selected), tint = Aqua)
        }
    }
}
