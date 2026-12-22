package com.pdfutility.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pdfutility.app.ui.PdfUiState
import com.pdfutility.app.ui.PdfViewModel
import com.pdfutility.app.ui.components.PdfFileCard

@Composable
fun MergeScreen(
    state: PdfUiState,
    viewModel: PdfViewModel
) {
    val mimeTypes = arrayOf("application/pdf", "image/jpeg", "image/png", "image/webp")

    val pickFilesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        viewModel.addMergeFiles(uris)
    }

    val createPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            viewModel.executeMerge(uri)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        if (state.mergeFiles.isEmpty()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Merge PDFs & Photos into One",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Pick PDFs or gallery images (auto-scaled to A4), or Share directly from WhatsApp/Files.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(20.dp))
                Button(onClick = { pickFilesLauncher.launch(mimeTypes) }) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Select PDFs or Images")
                }
            }
        } else {
            Text(
                text = "Files to merge (${state.mergeFiles.size})",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(state.mergeFiles) { index, item ->
                    PdfFileCard(
                        item = item,
                        canMoveUp = index > 0,
                        canMoveDown = index < state.mergeFiles.lastIndex,
                        onMoveUp = { viewModel.moveMergeFile(index, -1) },
                        onMoveDown = { viewModel.moveMergeFile(index, 1) },
                        onRemove = { viewModel.removeMergeFile(index) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = { pickFilesLauncher.launch(mimeTypes) },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Add More")
                }
                Button(
                    onClick = { createPdfLauncher.launch(viewModel.suggestedFileName("Merged")) },
                    enabled = state.mergeFiles.isNotEmpty(),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Merge & Save")
                }
            }
        }
    }
}
