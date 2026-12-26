package com.pdfutility.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.pdfutility.app.R
import com.pdfutility.app.ui.PdfUiState
import com.pdfutility.app.ui.PdfViewModel
import com.pdfutility.app.ui.SecurityMode
import com.pdfutility.app.ui.components.PdfFileCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecurityScreen(
    state: PdfUiState,
    viewModel: PdfViewModel
) {
    var passwordVisible by remember { mutableStateOf(false) }

    val pickPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.setSecurityFile(uri)
    }

    val createPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) viewModel.executeSecurity(uri)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SecurityMode.entries.forEachIndexed { index, mode ->
                SegmentedButton(
                    selected = state.securityMode == mode,
                    onClick = { viewModel.setSecurityMode(mode) },
                    shape = SegmentedButtonDefaults.itemShape(
                        index = index,
                        count = SecurityMode.entries.size
                    )
                ) {
                    Text(mode.title)
                }
            }
        }

        Text(
            text = if (state.securityMode == SecurityMode.UNLOCK) {
                "Remove password from a protected PDF (e.g., bank statements)."
            } else {
                "Encrypt a PDF with AES-256 password protection before sharing."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (state.securityFile != null) {
            PdfFileCard(item = state.securityFile)
        }

        OutlinedButton(
            onClick = { pickPdfLauncher.launch(arrayOf("application/pdf")) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (state.securityFile == null) "Select PDF File" else "Change PDF File")
        }

        if (state.securityFile != null) {
            OutlinedTextField(
                value = state.passwordInput,
                onValueChange = { viewModel.updatePassword(it) },
                label = {
                    Text(
                        if (state.securityMode == SecurityMode.UNLOCK) "Current Password"
                        else "New Password"
                    )
                },
                visualTransformation = if (passwordVisible) VisualTransformation.None
                else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    autoCorrectEnabled = false
                ),
                trailingIcon = {
                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                        Icon(
                            painter = painterResource(
                                id = if (passwordVisible) R.drawable.ic_visibility_off
                                else R.drawable.ic_visibility
                            ),
                            contentDescription = "Toggle password visibility"
                        )
                    }
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.weight(1f))

            val prefix = if (state.securityMode == SecurityMode.UNLOCK) "Unlocked" else "Locked"
            Button(
                onClick = { createPdfLauncher.launch(viewModel.suggestedFileName(prefix)) },
                enabled = state.passwordInput.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text(if (state.securityMode == SecurityMode.UNLOCK) "Unlock & Save" else "Lock & Save")
            }
        }
    }
}
