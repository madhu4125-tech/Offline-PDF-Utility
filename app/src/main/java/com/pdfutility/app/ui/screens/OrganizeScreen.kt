package com.pdfutility.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.pdfutility.app.R
import com.pdfutility.app.data.PdfHelper
import com.pdfutility.app.data.SplitOutputMode
import com.pdfutility.app.data.SplitZipStrategy
import com.pdfutility.app.ui.OrganizeMode
import com.pdfutility.app.ui.PdfUiState
import com.pdfutility.app.ui.PdfViewModel
import com.pdfutility.app.ui.components.PdfFileCard

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun OrganizeScreen(
    state: PdfUiState,
    viewModel: PdfViewModel
) {
    val pickPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.loadOrganizeFile(uri)
    }

    val createPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) viewModel.executeOrganizeSave(uri)
    }

    val createSplitPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) viewModel.executeSplitSingle(uri)
    }

    val createSplitZipLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) viewModel.executeSplitZip(uri)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            OrganizeMode.entries.forEachIndexed { index, mode ->
                SegmentedButton(
                    selected = state.organizeMode == mode,
                    onClick = { viewModel.setOrganizeMode(mode) },
                    shape = SegmentedButtonDefaults.itemShape(
                        index = index,
                        count = OrganizeMode.entries.size
                    )
                ) {
                    Text(mode.title, maxLines = 1)
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        val loadedFile = state.organizeFile
        if (loadedFile == null) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (state.organizeMode == OrganizeMode.GRID) {
                        "Visual Page Organizer"
                    } else {
                        "Split & Extract Pages"
                    },
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (state.organizeMode == OrganizeMode.GRID) {
                        "Preview every page to reorder, rotate sideways scans, or delete unwanted pages."
                    } else {
                        "Extract specific page ranges into a new PDF or split a document into separate PDFs (ZIP)."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(20.dp))
                Button(onClick = { pickPdfLauncher.launch(arrayOf("application/pdf")) }) {
                    Text("Select PDF")
                }
            }
        } else if (state.organizeMode == OrganizeMode.GRID) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${state.organizePages.size} pages selected",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(onClick = { pickPdfLauncher.launch(arrayOf("application/pdf")) }) {
                    Text("Change PDF")
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(state.organizePages) { index, pageItem ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Image(
                                bitmap = pageItem.bitmap.asImageBitmap(),
                                contentDescription = "Page ${index + 1}",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(0.75f)
                                    .rotate(pageItem.rotationDelta.toFloat())
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Page ${index + 1}" + if (pageItem.rotationDelta != 0) " (${pageItem.rotationDelta}°)" else "",
                                style = MaterialTheme.typography.labelMedium
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                IconButton(
                                    onClick = { viewModel.moveOrganizePage(index, -1) },
                                    enabled = index > 0,
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = "Move left",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.rotateOrganizePage(index) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_rotate_right),
                                        contentDescription = "Rotate",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.moveOrganizePage(index, 1) },
                                    enabled = index < state.organizePages.lastIndex,
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = "Move right",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.removeOrganizePage(index) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = "Delete page",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = { createPdfLauncher.launch(viewModel.suggestedFileName("Organized")) },
                enabled = state.organizePages.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text("Save Organized PDF")
            }
        } else {
            // --- Split Pages Mode ---
            val totalPages = loadedFile.pageCount

            val previewResult = remember(
                state.splitOutputMode,
                state.splitZipStrategy,
                state.splitRangeInput,
                state.splitChunkSizeInput,
                totalPages
            ) {
                runCatching {
                    when (state.splitOutputMode) {
                        SplitOutputMode.SINGLE_PDF -> {
                            val list = PdfHelper.parsePageSelection(state.splitRangeInput, totalPages)
                            val sample = list.take(8).joinToString(", ") { "${it + 1}" } +
                                if (list.size > 8) ", …" else ""
                            "Will create 1 PDF (${list.size} ${if (list.size == 1) "page" else "pages"}: $sample)"
                        }
                        SplitOutputMode.ZIP_SEPARATE -> {
                            val groups = when (state.splitZipStrategy) {
                                SplitZipStrategy.EVERY_N_PAGES -> {
                                    val n = state.splitChunkSizeInput.toIntOrNull()
                                        ?: throw IllegalArgumentException("Enter a valid number of pages per file.")
                                    PdfHelper.buildChunkGroups(n, totalPages)
                                }
                                SplitZipStrategy.BY_RANGES -> {
                                    PdfHelper.parseRangeGroups(state.splitRangeInput, totalPages)
                                }
                            }
                            "Will create ${groups.size} separate ${if (groups.size == 1) "PDF" else "PDFs"} inside 1 ZIP"
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                PdfFileCard(item = loadedFile)

                OutlinedButton(
                    onClick = { pickPdfLauncher.launch(arrayOf("application/pdf")) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Change PDF")
                }

                Text(
                    text = "Output Format",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    SplitOutputMode.entries.forEach { mode ->
                        FilterChip(
                            selected = state.splitOutputMode == mode,
                            onClick = { viewModel.setSplitOutputMode(mode) },
                            label = { Text(mode.title) }
                        )
                    }
                }

                if (state.splitOutputMode == SplitOutputMode.ZIP_SEPARATE) {
                    Text(
                        text = "Split Method",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SplitZipStrategy.entries.forEach { strategy ->
                            FilterChip(
                                selected = state.splitZipStrategy == strategy,
                                onClick = { viewModel.setSplitZipStrategy(strategy) },
                                label = { Text(strategy.title) }
                            )
                        }
                    }
                }

                val showRangeField = state.splitOutputMode == SplitOutputMode.SINGLE_PDF ||
                    state.splitZipStrategy == SplitZipStrategy.BY_RANGES

                if (showRangeField) {
                    val rangeLabel = if (state.splitOutputMode == SplitOutputMode.SINGLE_PDF) {
                        "Pages to extract (e.g., 1-3, 5, 8)"
                    } else {
                        "Range groups — 1 PDF per comma group"
                    }
                    OutlinedTextField(
                        value = state.splitRangeInput,
                        onValueChange = { viewModel.updateSplitRangeInput(it) },
                        label = { Text(rangeLabel) },
                        placeholder = { Text("1-2, 3-5, 6") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (totalPages > 0) {
                        Text(
                            text = "Quick presets",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val mid = (totalPages + 1) / 2
                        val odds = (1..totalPages step 2).joinToString(", ")
                        val evens = (2..totalPages step 2).joinToString(", ")
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            FilterChip(
                                selected = false,
                                onClick = { viewModel.updateSplitRangeInput("1-$totalPages") },
                                label = { Text("All (1-$totalPages)") }
                            )
                            if (totalPages >= 2) {
                                FilterChip(
                                    selected = false,
                                    onClick = { viewModel.updateSplitRangeInput("1-$mid") },
                                    label = { Text("First half (1-$mid)") }
                                )
                                FilterChip(
                                    selected = false,
                                    onClick = { viewModel.updateSplitRangeInput("${mid + 1}-$totalPages") },
                                    label = { Text("Second half (${mid + 1}-$totalPages)") }
                                )
                                FilterChip(
                                    selected = false,
                                    onClick = { viewModel.updateSplitRangeInput(odds) },
                                    label = { Text("Odd") }
                                )
                                FilterChip(
                                    selected = false,
                                    onClick = { viewModel.updateSplitRangeInput(evens) },
                                    label = { Text("Even") }
                                )
                            }
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = state.splitChunkSizeInput,
                        onValueChange = { viewModel.updateSplitChunkSizeInput(it) },
                        label = { Text("Pages per output PDF") },
                        placeholder = { Text("1") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf("1", "2", "5", "10").forEach { n ->
                            FilterChip(
                                selected = state.splitChunkSizeInput == n,
                                onClick = { viewModel.updateSplitChunkSizeInput(n) },
                                label = { Text(if (n == "1") "1 page each" else "$n pages each") }
                            )
                        }
                    }
                }

                // Live validation / preview summary
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (previewResult.isSuccess) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f)
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = previewResult.getOrElse { it.message ?: "Check your page selection." },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (previewResult.isSuccess) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onErrorContainer
                        },
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = {
                    if (state.splitOutputMode == SplitOutputMode.SINGLE_PDF) {
                        createSplitPdfLauncher.launch(viewModel.suggestedFileName("Split"))
                    } else {
                        createSplitZipLauncher.launch(viewModel.suggestedFileName("SplitPages", "zip"))
                    }
                },
                enabled = previewResult.isSuccess,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.ic_call_split),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    if (state.splitOutputMode == SplitOutputMode.SINGLE_PDF) {
                        "Extract Pages & Save PDF"
                    } else {
                        "Split & Save ZIP"
                    }
                )
            }
        }
    }
}
