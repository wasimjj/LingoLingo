package com.multilingo.app.ui.home

import com.multilingo.app.ui.components.HoldButton
import com.multilingo.app.ui.components.InFront
import androidx.compose.runtime.remember
import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.multilingo.app.R
import com.multilingo.app.i18n.resolve
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.multilingo.app.net.GoogleSignIn
import com.multilingo.app.ui.AppViewModel
import com.multilingo.app.ui.soft.Muted
import com.multilingo.app.ui.soft.QuietButton
import com.multilingo.app.ui.soft.SoftButton

private enum class AuthMode { SIGN_IN, CREATE }

/** Optional account: sign-in, sync and server/AI status. Learning never requires it. */
@Composable
fun AccountSection(vm: AppViewModel) {
    val a = vm.account
    var dialog by rememberSaveable { mutableStateOf<AuthMode?>(null) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var syncing by remember { mutableStateOf(false) } // the sync button shows its own progress
    LaunchedEffect(a.busy) { if (!a.busy) syncing = false }
    LaunchedEffect(Unit) { vm.refreshServerStatus() }

    if (!a.configured) {
        Text(stringResource(R.string.account_no_server), color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }

    val server = a.server
    val working = stringResource(R.string.a11y_working)
    val serverText = when {
        server == null -> stringResource(R.string.account_checking)
        !server.reachable -> stringResource(R.string.account_unreachable)
        server.aiAvailable -> stringResource(R.string.account_ai_ready, server.aiProvider)
        else -> server.aiReason?.let { stringResource(R.string.account_ai_offline_reason, it) } ?: stringResource(R.string.account_ai_offline)
    }
    if (a.ownServer) Muted(serverText)

    if (a.email == null) {
        Text(stringResource(R.string.account_pitch))
        if (GoogleSignIn.available) {
            val activity = LocalContext.current
            SoftButton(stringResource(R.string.account_google), { vm.signInWithGoogle(activity) }, Modifier.fillMaxWidth(), busy = a.busy && dialog == null)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftButton(stringResource(R.string.account_create), { dialog = AuthMode.CREATE }, Modifier.weight(1f), enabled = !a.busy)
            QuietButton(stringResource(R.string.account_sign_in), { if (!a.busy) dialog = AuthMode.SIGN_IN })
        }
    } else {
        Text(stringResource(R.string.account_signed_in_as, a.email))
        val synced = if (a.lastSyncedAt == 0L) stringResource(R.string.account_not_synced) else
            stringResource(R.string.account_last_synced, DateUtils.getRelativeTimeSpanString(a.lastSyncedAt, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString())
        Muted(synced)
        a.syncError?.let { Text(stringResource(R.string.account_sync_failed, it.resolve()), color = MaterialTheme.colorScheme.error) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            SoftButton(stringResource(R.string.account_sync_now), { syncing = true; vm.syncNow() }, Modifier.weight(1f), enabled = !a.busy, busy = a.busy && syncing)
            QuietButton(stringResource(R.string.account_sign_out), { if (!a.busy) vm.signOut() })
            if (a.busy && !syncing) CircularProgressIndicator(Modifier.size(24.dp).semantics { contentDescription = working })
        }
        TextButton({ confirmDelete = true }, enabled = !a.busy) {
            Text(stringResource(R.string.account_delete), color = MaterialTheme.colorScheme.error)
        }
    }
    if (confirmDelete) {
        InFront()
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.account_delete_title)) },
            text = { Text(stringResource(R.string.account_delete_body)) },
            confirmButton = { HoldButton(stringResource(R.string.account_delete_confirm), { confirmDelete = false; vm.deleteAccount() }) },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
    a.message?.let {
        Text(it.resolve(), color = MaterialTheme.colorScheme.primary, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    }

    dialog?.let { mode ->
        // Close once signed in.
        LaunchedEffect(a.email) { if (a.email != null) dialog = null }
        AuthDialog(mode, vm, onDismiss = { dialog = null })
    }
}

@Composable
private fun AuthDialog(mode: AuthMode, vm: AppViewModel, onDismiss: () -> Unit) {
    val a = vm.account
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf(vm.profile.name) }
    var nativeLang by rememberSaveable { mutableStateOf("en") }
    val create = mode == AuthMode.CREATE
    val working = stringResource(R.string.a11y_working)
    val emailOk = email.trim().let { it.contains('@') && it.length >= 5 }
    val passwordOk = if (create) password.length >= 10 else password.isNotEmpty()
    val nameOk = !create || name.isNotBlank()

    AlertDialog(
        onDismissRequest = { if (!a.busy) onDismiss() },
        title = { Text(stringResource(if (create) R.string.account_create else R.string.account_sign_in)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (create) OutlinedTextField(name, { name = it.take(60) }, label = { Text(stringResource(R.string.profile_name)) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth())
                OutlinedTextField(email, { email = it.take(320) }, label = { Text(stringResource(R.string.account_email)) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth())
                OutlinedTextField(password, { password = it.take(200) }, label = { Text(stringResource(R.string.account_password)) }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    supportingText = if (create) ({ Text(stringResource(R.string.account_password_hint)) }) else null,
                    modifier = Modifier.fillMaxWidth())
                if (!create && !a.ownServer) TextButton({ vm.forgotPassword(email) }, enabled = emailOk && !a.busy) { Text(stringResource(R.string.account_forgot)) }
                if (create && a.ownServer) {
                    Text(stringResource(R.string.account_explanations_in), style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(nativeLang == "en", { nativeLang = "en" }, label = { Text(vm.registry["en"]?.nativeName ?: "English") })
                        FilterChip(nativeLang == "ur", { nativeLang = "ur" }, label = { Text(vm.registry["ur"]?.nativeName ?: "اردو") })
                    }
                }
                a.message?.let {
                    Text(it.resolve(), color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                }
                if (a.busy) CircularProgressIndicator(Modifier.size(24.dp).semantics { contentDescription = working })
            }
        },
        confirmButton = {
            TextButton(
                onClick = { vm.signIn(email, password, if (create) name else null, nativeLang) },
                enabled = emailOk && passwordOk && nameOk && !a.busy,
            ) { Text(stringResource(if (create) R.string.account_create_confirm else R.string.account_sign_in)) }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !a.busy) { Text(stringResource(R.string.action_cancel)) } },
    )
}
