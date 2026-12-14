package com.henriquesebastiao.downtify.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.henriquesebastiao.downtify.R
import com.henriquesebastiao.downtify.core.data.session.AddressChangeResult
import java.io.IOException
import kotlinx.coroutines.launch

@Composable
internal fun ServerAddressDialog(
    current: String,
    changeAddress: suspend (String) -> AddressChangeResult,
    onDismiss: () -> Unit,
) {
    var input by rememberSaveable { mutableStateOf(current) }
    var checking by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<AddressChangeResult?>(null) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { if (!checking) onDismiss() },
        title = { Text(stringResource(R.string.settings_change_address)) },
        text = {
            Column {
                Text(stringResource(R.string.settings_change_address_body))
                OutlinedTextField(
                    value = input,
                    onValueChange = {
                        input = it
                        error = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.connect_address_label)) },
                    singleLine = true,
                    enabled = !checking,
                    isError = error != null,
                    supportingText = {
                        error?.let {
                            Text(
                                stringResource(
                                    if (it == AddressChangeResult.DifferentServer) {
                                        R.string.settings_change_address_different
                                    } else {
                                        R.string.connect_error_unreachable
                                    },
                                ),
                            )
                        }
                    },
                )
            }
        },
        confirmButton = {
            TextButton(enabled = !checking && input.isNotBlank(), onClick = {
                checking = true
                scope.launch {
                    try {
                        val result = changeAddress(input)
                        if (result == AddressChangeResult.Changed) onDismiss() else error = result
                    } catch (_: IOException) {
                        error = AddressChangeResult.Unreachable
                    } finally {
                        checking = false
                    }
                }
            }) {
                val label = if (checking) R.string.settings_address_checking else R.string.settings_address_save
                Text(stringResource(label))
            }
        },
        dismissButton = {
            TextButton(enabled = !checking, onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}
