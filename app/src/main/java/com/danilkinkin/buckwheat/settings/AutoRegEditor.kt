package com.danilkinkin.buckwheat.settings

import android.Manifest
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.livedata.observeAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.danilkinkin.buckwheat.LocalWindowInsets
import com.danilkinkin.buckwheat.R
import com.danilkinkin.buckwheat.base.ButtonRow
import com.danilkinkin.buckwheat.base.LocalBottomSheetScrollState
import com.danilkinkin.buckwheat.data.AppViewModel
import com.danilkinkin.buckwheat.data.PathState
import com.danilkinkin.buckwheat.sms.SMS_CHANNEL
import com.danilkinkin.buckwheat.sms.SmsNotificationListener
import com.danilkinkin.buckwheat.sms.SmsRule
import com.danilkinkin.buckwheat.sms.SmsSettings
import com.danilkinkin.buckwheat.sms.canNotifySmsExpense

const val AUTO_REG_EDITOR_SHEET = "settings.autoRegEditor"

@Composable
fun SmsSettingsRow(appViewModel: AppViewModel = hiltViewModel()) {
    ButtonRow(
        icon = painterResource(R.drawable.ic_email),
        text = stringResource(R.string.sms_title),
        onClick = { appViewModel.openSheet(PathState(AUTO_REG_EDITOR_SHEET)) },
    )
}

@Composable
fun AutoRegEditor(appViewModel: AppViewModel = hiltViewModel()) {
    val config by appViewModel.smsSettings.observeAsState(SmsSettings())
    var editing by rememberSaveable { mutableStateOf<String?>(null) }

    Column(
        Modifier
            .padding(top = LocalBottomSheetScrollState.current.topPadding)
            .verticalScroll(rememberScrollState())
            .padding(bottom = LocalWindowInsets.current.calculateBottomPadding() + 16.dp)
    ) {
        Text(
            stringResource(R.string.sms_title),
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(24.dp),
            style = MaterialTheme.typography.titleLarge,
        )
        Text(
            stringResource(R.string.sms_description),
            modifier = Modifier.padding(horizontal = 24.dp),
            style = MaterialTheme.typography.bodyMedium,
        )
        SmsPermissions(enabled = config.enabledSince != null)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.sms_enable), Modifier.weight(1f))
            Switch(
                checked = config.enabledSince != null,
                onCheckedChange = appViewModel::enableSms,
                enabled = config.expressions.isNotEmpty(),
            )
        }
        Text(
            stringResource(R.string.sms_rules),
            modifier = Modifier.padding(start = 24.dp, top = 16.dp, bottom = 8.dp),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            stringResource(R.string.sms_help),
            modifier = Modifier.padding(horizontal = 24.dp),
            style = MaterialTheme.typography.bodyMedium,
        )
        config.expressions.forEach { expression ->
            ButtonRow(
                text = expression,
                wrapMainText = true,
                iconInset = false,
                endIcon = painterResource(R.drawable.ic_edit),
                onClick = { editing = expression },
            )
        }
        Button(
            onClick = { editing = "" },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
        ) { Text(stringResource(R.string.sms_add)) }
    }

    editing?.let { original ->
        RuleDialog(
            original = original,
            rules = config.expressions,
            onDismiss = { editing = null },
            onApply = {
                appViewModel.updateSmsRule(original.ifEmpty { null }, it)
                editing = null
            },
        )
    }
}

@Composable
private fun SmsPermissions(enabled: Boolean) {
    val context = LocalContext.current
    val manager = context.getSystemService(NotificationManager::class.java)
    val listener = ComponentName(context, SmsNotificationListener::class.java)
    var access by remember { mutableStateOf(manager.isNotificationListenerAccessGranted(listener)) }
    var alerts by remember { mutableStateOf(context.canNotifySmsExpense()) }
    var requested by rememberSaveable { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        requested = true
        alerts = context.canNotifySmsExpense()
    }
    val settings = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        access = manager.isNotificationListenerAccessGranted(listener)
        alerts = context.canNotifySmsExpense()
    }

    fun openSettings(intent: Intent) {
        try {
            settings.launch(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, R.string.sms_unavailable, Toast.LENGTH_LONG).show()
        }
    }

    ButtonRow(
        text = stringResource(R.string.sms_access),
        iconInset = false,
        wrapMainText = true,
        endCaption = stringResource(if (access) R.string.sms_allowed else R.string.sms_grant),
        onClick = {
            val detail = if (Build.VERSION.SDK_INT >= 30) {
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                    .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, listener.flattenToString())
            } else null
            if (detail != null) {
                try {
                    settings.launch(detail)
                } catch (_: ActivityNotFoundException) {
                    openSettings(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                }
            } else {
                openSettings(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
        },
    )
    ButtonRow(
        text = stringResource(R.string.sms_alerts),
        iconInset = false,
        wrapMainText = true,
        endCaption = stringResource(if (alerts) R.string.sms_allowed else R.string.sms_grant),
        onClick = {
            when {
                Build.VERSION.SDK_INT >= 33 && !manager.areNotificationsEnabled() && !requested ->
                    permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                manager.areNotificationsEnabled() && manager.getNotificationChannel(SMS_CHANNEL) != null ->
                    openSettings(Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        .putExtra(Settings.EXTRA_CHANNEL_ID, SMS_CHANNEL))
                else -> openSettings(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
            }
        },
    )
    if (enabled && (!access || !alerts)) {
        Text(
            stringResource(if (!access) R.string.sms_access_needed else R.string.sms_alerts_off),
            modifier = Modifier.padding(horizontal = 24.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
    }
}

@Composable
private fun RuleDialog(
    original: String,
    rules: List<String>,
    onDismiss: () -> Unit,
    onApply: (String?) -> Unit,
) {
    val example = stringResource(R.string.sms_example)
    var expression by rememberSaveable { mutableStateOf(original.ifEmpty { example }) }
    var sample by remember { mutableStateOf("") }
    val rule = remember(expression) { SmsRule.compile(expression) }
    val duplicate = expression != original && expression in rules
    val preview = remember(rule, sample) { rule?.match(sample) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (original.isEmpty()) R.string.sms_add else R.string.sms_edit)) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = expression,
                    onValueChange = { expression = it },
                    label = { Text(stringResource(R.string.sms_regex)) },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    isError = rule == null || duplicate,
                    maxLines = 6,
                )
                if (rule == null || duplicate) {
                    Text(
                        stringResource(if (duplicate) R.string.sms_duplicate else R.string.sms_invalid),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                OutlinedTextField(
                    value = sample,
                    onValueChange = { sample = it },
                    label = { Text(stringResource(R.string.sms_test)) },
                    maxLines = 4,
                )
                if (sample.isNotBlank()) {
                    Text(preview?.let { "${it.amount.toPlainString()}  ${it.comment}".trim() }
                        ?: stringResource(R.string.sms_miss))
                }
                if (original.isNotEmpty()) {
                    TextButton(onClick = { onApply(null) }) {
                        Text(stringResource(R.string.sms_delete), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = rule != null && !duplicate, onClick = { onApply(expression) }) {
                Text(stringResource(R.string.apply))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}
