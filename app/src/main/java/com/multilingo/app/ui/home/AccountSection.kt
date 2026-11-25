package com.multilingo.app.ui.home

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
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.multilingo.app.ui.AppViewModel

private enum class AuthMode { SIGN_IN, CREATE }

/** Optional account: sign-in, sync and server/AI status. Learning never requires it. */
@Composable
fun AccountSection(vm: AppViewModel) {
    val a = vm.account
    var dialog by rememberSaveable { mutableStateOf<AuthMode?>(null) }
    LaunchedEffect(Unit) { vm.refreshServerStatus() }

    if (!a.configured) {
        Text("This build has no server set up. Everything works offline.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }

    val server = a.server
    val serverText = when {
        server == null -> "Checking the server…"
        !server.reachable -> "Server not reachable. Lessons still work offline."
        server.aiAvailable -> "Server connected · AI tutor ready (${server.aiProvider})"
        else -> "Server connected · AI tutor offline" + (server.aiReason?.let { ": $it" } ?: "")
    }
    Text(serverText, color = MaterialTheme.colorScheme.onSurfaceVariant)

    if (a.email == null) {
        Text("Create a free account to back up your progress and use it on other devices. It's optional.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { dialog = AuthMode.SIGN_IN }, enabled = !a.busy) { Text("Sign in") }
            OutlinedButton(onClick = { dialog = AuthMode.CREATE }, enabled = !a.busy) { Text("Create account") }
        }
    } else {
        Text("Signed in as ${a.email}")
        val synced = if (a.lastSyncedAt == 0L) "Not synced yet" else
            "Last synced " + DateUtils.getRelativeTimeSpanString(a.lastSyncedAt, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS)
        Text(synced, color = MaterialTheme.colorScheme.onSurfaceVariant)
        a.syncError?.let { Text("Last sync failed: $it", color = MaterialTheme.colorScheme.error) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { vm.syncNow() }, enabled = !a.busy) { Text("Sync now") }
            OutlinedButton(onClick = { vm.signOut() }, enabled = !a.busy) { Text("Sign out") }
            if (a.busy) CircularProgressIndicator(Modifier.size(24.dp).semantics { contentDescription = "Working" })
        }
    }
    a.message?.let {
        Text(it, color = MaterialTheme.colorScheme.primary, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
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
    val emailOk = email.trim().let { it.contains('@') && it.length >= 5 }
    val passwordOk = if (create) password.length >= 10 else password.isNotEmpty()
    val nameOk = !create || name.isNotBlank()

    AlertDialog(
        onDismissRequest = { if (!a.busy) onDismiss() },
        title = { Text(if (create) "Create account" else "Sign in") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (create) OutlinedTextField(name, { name = it.take(60) }, label = { Text("Name") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth())
                OutlinedTextField(email, { email = it.take(320) }, label = { Text("Email") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth())
                OutlinedTextField(password, { password = it.take(200) }, label = { Text("Password") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    supportingText = if (create) ({ Text("At least 10 characters") }) else null,
                    modifier = Modifier.fillMaxWidth())
                if (create) {
                    Text("Explanations in", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(nativeLang == "en", { nativeLang = "en" }, label = { Text("English") })
                        FilterChip(nativeLang == "ur", { nativeLang = "ur" }, label = { Text("اردو Urdu") })
                    }
                }
                a.message?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                }
                if (a.busy) CircularProgressIndicator(Modifier.size(24.dp).semantics { contentDescription = "Working" })
            }
        },
        confirmButton = {
            TextButton(
                onClick = { vm.signIn(email, password, if (create) name else null, nativeLang) },
                enabled = emailOk && passwordOk && nameOk && !a.busy,
            ) { Text(if (create) "Create" else "Sign in") }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !a.busy) { Text("Cancel") } },
    )
}
