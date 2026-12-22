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
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pdfutility.app.ui.PdfUiState
import com.pdfutility.app.ui.PdfViewModel
import com.pdfutility.app.ui.components.PdfFileCard

@Composable
fun SplitScreen(
    state: PdfUiState,
    viewModel: PdfViewModel
) {
    val pickPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.setSplitFile(uri)
    }

    val createPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) viewModel.executeSplit(uri)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Extract specific pages into a new PDF",
            style = MaterialTheme.typography.titleMedium
        )

        if (state.splitFile != null) {
            PdfFileCard(item = state.splitFile)
        }

        OutlinedButton(
            onClick = { pickPdfLauncher.launch(arrayOf("application/pdf")) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (state.splitFile == null) "Select PDF File" else "Change PDF File")
        }

        if (state.splitFile != null) {
            OutlinedTextField(
                value = state.pageRangeInput,
                onValueChange = { viewModel.updatePageRange(it) },
                label = { Text("Pages to extract") },
                placeholder = { Text("e.g. 1-3, 5, 8-10") },
                supportingText = {
                    val text = state.rangeError
                        ?: "Total pages: ${state.splitFile.pageCount}. Separate ranges with commas."
                    Text(text)
                },
                isError = state.rangeError != null,
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.weight(1f))

            Button(
                onClick = { createPdfLauncher.launch(viewModel.suggestedFileName("Extracted")) },
                enabled = state.pageRangeInput.isNotBlank() && state.rangeError == null,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text("Extract & Save")
            }
        }
    }
}
