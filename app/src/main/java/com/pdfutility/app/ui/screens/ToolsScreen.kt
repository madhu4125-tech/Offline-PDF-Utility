package com.pdfutility.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.pdfutility.app.R
import com.pdfutility.app.data.CompressionLevel
import com.pdfutility.app.ui.PdfUiState
import com.pdfutility.app.ui.PdfViewModel
import com.pdfutility.app.ui.ToolMode
import com.pdfutility.app.ui.components.PdfFileCard

private const val MAX_PREVIEW_CHARS = 50_000

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ToolsScreen(
    state: PdfUiState,
    viewModel: PdfViewModel
) {
    val context = LocalContext.current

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

    val createTxtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) viewModel.saveExtractedText(uri)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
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
                    Text(mode.title, maxLines = 1)
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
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
                when (state.toolMode) {
                    ToolMode.WATERMARK -> {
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
                    }

                    ToolMode.COMPRESS -> {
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

                    ToolMode.EXTRACT_TEXT -> {
                        Text(
                            text = "Extract Text Offline",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Pull selectable text from PDFs locally without uploading anywhere. Scanned image-only PDFs require OCR and won't yield text.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        OutlinedTextField(
                            value = state.extractRangeInput,
                            onValueChange = { viewModel.updateExtractRangeInput(it) },
                            label = { Text("Pages (blank = all pages)") },
                            placeholder = { Text("e.g., 1-3, 5") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        FilterChip(
                            selected = state.extractIncludeHeaders,
                            onClick = { viewModel.toggleExtractIncludeHeaders() },
                            label = { Text("Include page headers (--- Page N ---)") }
                        )

                        val result = state.extractedTextResult
                        if (result != null) {
                            if (result.text.isEmpty()) {
                                Card(
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "No selectable text found across ${result.pagesProcessed} ${if (result.pagesProcessed == 1) "page" else "pages"}. This PDF appears to contain scanned images only.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.padding(14.dp)
                                    )
                                }
                            } else {
                                Text(
                                    text = "${result.pagesProcessed}/${result.totalPages} pages • ${result.wordCount} words • ${result.charCount} chars",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            cm.setPrimaryClip(ClipData.newPlainText("Extracted PDF Text", result.text))
                                            viewModel.showInfo("Extracted text copied to clipboard")
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            painter = painterResource(id = R.drawable.ic_content_copy),
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Copy", maxLines = 1)
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_TEXT, result.text.take(100_000))
                                            }
                                            context.startActivity(Intent.createChooser(shareIntent, "Share Text"))
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            Icons.Default.Share,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Share", maxLines = 1)
                                    }
                                }

                                Button(
                                    onClick = { createTxtLauncher.launch(viewModel.suggestedFileName("Extracted", "txt")) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_text_snippet),
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Save Full Text (.TXT)")
                                }

                                val previewText = if (result.text.length > MAX_PREVIEW_CHARS) {
                                    result.text.take(MAX_PREVIEW_CHARS) +
                                        "\n\n[Preview truncated at $MAX_PREVIEW_CHARS chars — use Save .TXT for the full text.]"
                                } else {
                                    result.text
                                }

                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    SelectionContainer {
                                        Text(
                                            text = previewText,
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 120.dp, max = 340.dp)
                                                .verticalScroll(rememberScrollState())
                                                .padding(12.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (state.toolFile != null) {
            when (state.toolMode) {
                ToolMode.WATERMARK -> {
                    Button(
                        onClick = { createPdfLauncher.launch(viewModel.suggestedFileName("Watermarked")) },
                        enabled = state.watermarkText.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text("Apply Watermark & Save")
                    }
                }
                ToolMode.COMPRESS -> {
                    Button(
                        onClick = { createPdfLauncher.launch(viewModel.suggestedFileName("Compressed")) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text("Compress & Save")
                    }
                }
                ToolMode.EXTRACT_TEXT -> {
                    Button(
                        onClick = { viewModel.executeExtractText() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_text_snippet),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (state.extractedTextResult == null) "Extract Text" else "Re-extract Text")
                    }
                }
            }
        }
    }
}
