package com.example.glarmto.ui.calculator

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.glarmto.GlarmToApplication
import com.example.glarmto.R
import com.example.glarmto.data.repository.GlarmToRepository
import com.example.glarmto.data.repository.GlarmToRepository.AccountResult
import kotlinx.coroutines.launch

/** Profile → Account: change the password, or delete the account and all its data. */
@Composable
fun AccountSettings(onAccountDeleted: () -> Unit) {
    val context = LocalContext.current
    val repository = (context.applicationContext as GlarmToApplication).repository
    val scope = rememberCoroutineScope()

    var current by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var passwordMessage by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    var showDeleteDialog by remember { mutableStateOf(false) }
    var deletePassword by remember { mutableStateOf("") }
    var deleteMessage by remember { mutableStateOf<String?>(null) }

    fun messageFor(result: AccountResult): String = when (result) {
        AccountResult.OK -> context.getString(R.string.password_changed)
        AccountResult.WRONG_PASSWORD -> context.getString(R.string.err_wrong_current_password)
        AccountResult.TOO_SHORT -> context.getString(R.string.f_err_password_too_short, GlarmToRepository.MIN_PASSWORD_LENGTH)
        AccountResult.NOT_LOGGED_IN -> context.getString(R.string.err_not_logged_in)
    }

    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.change_password), fontWeight = FontWeight.Bold)
                PasswordField(current, { current = it }, stringResource(R.string.current_password))
                PasswordField(newPassword, { newPassword = it }, stringResource(R.string.new_password))
                PasswordField(confirm, { confirm = it }, stringResource(R.string.confirm_password))
                passwordMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
                Button(
                    enabled = !busy,
                    onClick = {
                        if (newPassword != confirm) {
                            passwordMessage = context.getString(R.string.err_passwords_mismatch)
                            return@Button
                        }
                        busy = true
                        scope.launch {
                            val result = repository.changePassword(current, newPassword)
                            busy = false
                            passwordMessage = messageFor(result)
                            if (result == AccountResult.OK) {
                                current = ""; newPassword = ""; confirm = ""
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.save)) }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.delete_account), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
                Text(stringResource(R.string.delete_account_explain), style = MaterialTheme.typography.bodySmall)
                Button(
                    onClick = { deletePassword = ""; deleteMessage = null; showDeleteDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError),
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.delete_account)) }
            }
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { if (!busy) showDeleteDialog = false },
            title = { Text(stringResource(R.string.delete_account_confirm_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.delete_account_explain))
                    PasswordField(deletePassword, { deletePassword = it }, stringResource(R.string.password))
                    deleteMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    busy = true
                    scope.launch {
                        val result = repository.deleteAccount(deletePassword)
                        busy = false
                        if (result == AccountResult.OK) {
                            showDeleteDialog = false
                            onAccountDeleted()
                        } else {
                            deleteMessage = messageFor(result)
                        }
                    }
                }) { Text(stringResource(R.string.delete_account), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(enabled = !busy, onClick = { showDeleteDialog = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

@Composable
private fun PasswordField(value: String, onChange: (String) -> Unit, label: String) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        visualTransformation = PasswordVisualTransformation(),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
}
