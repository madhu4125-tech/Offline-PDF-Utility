package com.pdfutility.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pdfutility.app.data.CompressionLevel
import com.pdfutility.app.ui.PdfUiState
import com.pdfutility.app.ui.PdfViewModel
import com.pdfutility.app.ui.ToolMode
import com.pdfutility.app.ui.components.PdfFileCard

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ToolsScreen(
    state: PdfUiState,
    viewModel: PdfViewModel
) {
    val pickPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.setToolFile(uri)
    }

    val createPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) viewModel.executeTool(uri)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            ToolMode.entries.forEachIndexed { index, mode ->
                SegmentedButton(
                    selected = state.toolMode == mode,
                    onClick = { viewModel.setToolMode(mode) },
                    shape = SegmentedButtonDefaults.itemShape(
                        index = index,
                        count = ToolMode.entries.size
                    )
                ) {
                    Text(mode.title)
                }
            }
        }

        if (state.toolFile != null) {
            PdfFileCard(item = state.toolFile)
        }

        OutlinedButton(
            onClick = { pickPdfLauncher.launch(arrayOf("application/pdf")) },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (state.toolFile == null) "Select PDF File" else "Change PDF File")
        }

        if (state.toolFile != null) {
            if (state.toolMode == ToolMode.WATERMARK) {
                val dateSuffix = viewModel.todayDisplayDate()
                val presets = listOf(
                    "FOR KYC ONLY - $dateSuffix",
                    "CONFIDENTIAL",
                    "FOR BANK USE ONLY",
                    "COPY"
                )

                Text(
                    text = "Quick presets",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    presets.forEach { preset ->
                        FilterChip(
                            selected = state.watermarkText == preset,
                            onClick = { viewModel.updateWatermarkText(preset) },
                            label = { Text(preset) }
                        )
                    }
                }

                OutlinedTextField(
                    value = state.watermarkText,
                    onValueChange = { viewModel.updateWatermarkText(it) },
                    label = { Text("Diagonal Watermark Text") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Text(
                    text = "Compression Preset",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                CompressionLevel.entries.forEach { level ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.setCompressionLevel(level) },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(
                            1.dp,
                            if (state.compressionLevel == level) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outline
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = state.compressionLevel == level,
                                onClick = { viewModel.setCompressionLevel(level) }
                            )
                            Column(modifier = Modifier.padding(start = 8.dp)) {
                                Text(level.title, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    level.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            val prefix = if (state.toolMode == ToolMode.WATERMARK) "Watermarked" else "Compressed"
            val canRun = state.toolMode == ToolMode.COMPRESS || state.watermarkText.isNotBlank()
            Button(
                onClick = { createPdfLauncher.launch(viewModel.suggestedFileName(prefix)) },
                enabled = canRun,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text(
                    if (state.toolMode == ToolMode.WATERMARK) "Apply Watermark & Save"
                    else "Compress & Save"
                )
            }
        }
    }
}
