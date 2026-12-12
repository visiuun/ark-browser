@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package dev.vis.ark.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import dev.vis.ark.MainActivity
import dev.vis.ark.browser.Browser
import dev.vis.ark.data.Backup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Full-screen Encrypted Backup & Restore page.
 * Preserves password inputs and mode across configuration changes and prevents dismissing while busy.
 */
@Composable
fun BackupScreen(activity: MainActivity, onBack: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    var mode by rememberSaveable { mutableIntStateOf(0) } // 0: create, 1: restore
    var password by rememberSaveable { mutableStateOf("") }
    var again by rememberSaveable { mutableStateOf("") }
    var showPassword by rememberSaveable { mutableStateOf(false) }
    var restoreBytes by remember { mutableStateOf<ByteArray?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    val saving = mode == 0
    val canSubmit = if (saving) {
        password.length >= 8 && password == again
    } else {
        restoreBytes != null && password.isNotEmpty()
    }

    // Prevent leaving mid-encryption/restore.
    BackHandler(enabled = busy) {}

    FullScreen("Encrypted backup", onBack = { if (!busy) onBack() }) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .imePadding()
                .navigationBarsPadding()
                .padding(bottom = 36.dp),
        ) {
            ChoiceGroup(
                title = "Action",
                options = listOf("Create backup", "Restore backup"),
                selected = mode,
                enabled = !busy,
                index = 0,
                count = 1,
            ) { next ->
                if (next != mode) {
                    mode = next
                    password = ""
                    again = ""
                    error = null
                }
            }

            Spacer(Modifier.height(14.dp))

            Surface(
                shape = RoundedCornerShape(rd(28.dp)),
                color = cs.surfaceContainerHighest,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(Modifier.padding(18.dp), verticalAlignment = Alignment.Top) {
                    MIcon(if (saving) Sym.Backup else Sym.Upload, null, Modifier.size(24.dp), tint = cs.primary)
                    Spacer(Modifier.width(14.dp))
                    Text(
                        if (saving) {
                            "Saves your settings, custom search engines, profiles, spaces, pins, open tabs, history, and saved passwords, cards, and addresses into one encrypted file. Website sign-ins (cookies) aren't included. If you forget the password, the backup cannot be recovered."
                        } else {
                            "Settings are replaced with the backup's settings; passwords, history, and tabs are merged into what's on this device. Ark restarts automatically after restoring."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant,
                    )
                }
            }

            if (!saving) {
                SectionLabel("Backup file")
                Surface(
                    shape = RoundedCornerShape(rd(28.dp)),
                    color = cs.surfaceContainerHighest,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        Modifier.padding(start = 18.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (restoreBytes != null) "Backup file loaded" else "No file chosen yet",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                restoreBytes?.let {
                                    android.text.format.Formatter.formatShortFileSize(activity, it.size.toLong())
                                } ?: "Select an .arkbackup file to decrypt",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                            )
                        }
                        FilledTonalButton(
                            enabled = !busy,
                            onClick = {
                                error = null
                                activity.openBackup { bytes ->
                                    if (bytes == null) error = "Couldn't read that file"
                                    else {
                                        restoreBytes = bytes
                                        password = ""
                                    }
                                }
                            },
                            modifier = Modifier.testTag("choose_backup_file_button"),
                        ) {
                            Text(if (restoreBytes == null) "Choose file" else "Change")
                        }
                    }
                }
            }

            SectionLabel("Encryption password")
            OutlinedTextField(
                value = password,
                onValueChange = { password = it; error = null },
                enabled = !busy,
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                label = { Text("Backup password") },
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    autoCorrectEnabled = false,
                    imeAction = if (saving) ImeAction.Next else ImeAction.Done,
                ),
                trailingIcon = {
                    if (password.isNotEmpty()) {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            MIcon(if (showPassword) Sym.VisibilityHidden else Sym.Visibility, if (showPassword) "Hide password" else "Show password")
                        }
                    }
                },
                supportingText = if (saving) ({ Text("At least 8 characters") }) else null,
                modifier = Modifier.fillMaxWidth().testTag("backup_password_input"),
            )

            if (saving) {
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = again,
                    onValueChange = { again = it; error = null },
                    enabled = !busy,
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    label = { Text("Confirm password") },
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Done,
                    ),
                    isError = again.isNotEmpty() && again != password,
                    supportingText = if (again.isNotEmpty() && again != password) ({ Text("Passwords don't match") }) else null,
                    modifier = Modifier.fillMaxWidth().testTag("backup_password_confirm_input"),
                )
            }

            error?.let { err ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = cs.errorContainer,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                ) {
                    Text(
                        err,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }
            }

            if (busy) {
                Spacer(Modifier.height(14.dp))
                LinearWavyProgressIndicator(Modifier.fillMaxWidth())
                Text(
                    if (saving) "Encrypting backup…" else "Decrypting and restoring…",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }

            Spacer(Modifier.height(24.dp))
            Button(
                enabled = canSubmit && !busy,
                onClick = {
                    busy = true
                    error = null
                    val pw = password
                    if (saving) {
                        Browser.saveNow(sync = true)
                        scope.launch(Dispatchers.Default) {
                            val r = runCatching { Backup.export(activity, pw) }
                            withContext(Dispatchers.Main) {
                                busy = false
                                r.onSuccess { bytes ->
                                    activity.saveBackup(bytes)
                                    onBack()
                                }.onFailure {
                                    error = "Couldn't create the backup: ${it.message}"
                                }
                            }
                        }
                    } else {
                        val data = restoreBytes ?: run { busy = false; return@Button }
                        Browser.saveNow(sync = true)
                        Browser.frozen = true
                        scope.launch(Dispatchers.Default) {
                            val r = runCatching { Backup.restore(activity, data, pw) }
                            withContext(Dispatchers.Main) {
                                busy = false
                                r.onSuccess { what ->
                                    Browser.host?.snack("Restored $what. Restarting…")
                                    delay(1_200)
                                    activity.restartArk()
                                }.onFailure {
                                    Browser.frozen = false
                                    error = it.message ?: "Couldn't restore backup"
                                }
                            }
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("backup_submit_button"),
            ) {
                Text(if (saving) "Save encrypted backup" else "Restore backup")
            }
        }
    }
}
