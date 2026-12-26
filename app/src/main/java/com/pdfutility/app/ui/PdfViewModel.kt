package com.pdfutility.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pdfutility.app.data.CompressionLevel
import com.pdfutility.app.data.PageThumbnailItem
import com.pdfutility.app.data.PdfFileItem
import com.pdfutility.app.data.PdfHelper
import com.pdfutility.app.data.SplitOutputMode
import com.pdfutility.app.data.SplitZipStrategy
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class PdfViewModel(application: Application) : AndroidViewModel(application) {

    private val contentResolver = application.contentResolver
    private val cacheDir = application.cacheDir

    private val _uiState = MutableStateFlow(PdfUiState())
    val uiState: StateFlow<PdfUiState> = _uiState.asStateFlow()

    override fun onCleared() {
        super.onCleared()
        recycleThumbnails(_uiState.value.organizePages)
        PdfHelper.cleanupTempRoot(cacheDir)
    }

    private fun recycleThumbnails(pages: List<PageThumbnailItem>) {
        pages.forEach { item ->
            if (!item.bitmap.isRecycled) {
                item.bitmap.recycle()
            }
        }
    }

    fun selectTab(tab: PdfTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun showInfo(message: String) {
        _uiState.update { it.copy(infoMessage = message) }
    }

    fun clearInfo() {
        _uiState.update { it.copy(infoMessage = null) }
    }

    fun dismissSuccessDialog() {
        _uiState.update {
            it.copy(
                lastSavedUri = null,
                lastSavedFileName = null,
                lastSavedMimeType = "application/pdf",
                lastSavedTitle = "PDF Saved"
            )
        }
    }

    fun suggestedFileName(prefix: String, extension: String = "pdf"): String {
        val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        return "${prefix}_${dateStr}.$extension"
    }

    fun todayDisplayDate(): String {
        return SimpleDateFormat("dd MMM yyyy", Locale.US).format(Date()).uppercase(Locale.US)
    }

    // --- Share-To Integration ---
    fun handleSharedUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        _uiState.update { it.copy(activeTab = PdfTab.MERGE) }
        addMergeFiles(uris)
    }

    // --- Merge (PDFs + Images) ---
    fun addMergeFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val newItems = uris.map { uri ->
                val name = PdfHelper.getFileName(contentResolver, uri)
                val isImg = PdfHelper.isImageUri(contentResolver, uri)
                val pages = if (isImg) 1 else PdfHelper.getPageCount(contentResolver, cacheDir, uri)
                PdfFileItem(uri = uri, name = name, pageCount = pages, isImage = isImg)
            }
            _uiState.update { state ->
                state.copy(mergeFiles = state.mergeFiles + newItems)
            }
        }
    }

    fun moveMergeFile(index: Int, delta: Int) {
        _uiState.update { state ->
            val target = index + delta
            if (index !in state.mergeFiles.indices || target !in state.mergeFiles.indices) {
                return@update state
            }
            val mutable = state.mergeFiles.toMutableList()
            val item = mutable.removeAt(index)
            mutable.add(target, item)
            state.copy(mergeFiles = mutable)
        }
    }

    fun removeMergeFile(index: Int) {
        _uiState.update { state ->
            if (index !in state.mergeFiles.indices) return@update state
            val mutable = state.mergeFiles.toMutableList()
            mutable.removeAt(index)
            state.copy(mergeFiles = mutable)
        }
    }

    fun executeMerge(outputUri: Uri) {
        val files = _uiState.value.mergeFiles
        if (files.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update {
                it.copy(isProcessing = true, processingLabel = "Merging files...", errorMessage = null)
            }
            try {
                PdfHelper.mergeMixedFiles(contentResolver, cacheDir, files, outputUri)
                val savedName = PdfHelper.getFileName(contentResolver, outputUri)
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        lastSavedUri = outputUri,
                        lastSavedFileName = savedName,
                        lastSavedMimeType = "application/pdf",
                        lastSavedTitle = "PDF Saved"
                    )
                }
            } catch (e: InvalidPasswordException) {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        errorMessage = "One of the PDFs is password-protected. Unlock it first in the Protect tab."
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        errorMessage = e.localizedMessage ?: "Failed to merge files."
                    )
                }
            }
        }
    }

    // --- Organize (Visual Page Grid & Split Pages) ---
    fun setOrganizeMode(mode: OrganizeMode) {
        _uiState.update { it.copy(organizeMode = mode, errorMessage = null) }
    }

    fun setSplitOutputMode(mode: SplitOutputMode) {
        _uiState.update { it.copy(splitOutputMode = mode, errorMessage = null) }
    }

    fun setSplitZipStrategy(strategy: SplitZipStrategy) {
        _uiState.update { it.copy(splitZipStrategy = strategy, errorMessage = null) }
    }

    fun updateSplitRangeInput(input: String) {
        _uiState.update { it.copy(splitRangeInput = input) }
    }

    fun updateSplitChunkSizeInput(input: String) {
        if (input.all { it.isDigit() } && input.length <= 4) {
            _uiState.update { it.copy(splitChunkSizeInput = input) }
        }
    }

    fun loadOrganizeFile(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update {
                it.copy(isProcessing = true, processingLabel = "Loading PDF pages...", errorMessage = null)
            }
            try {
                val name = PdfHelper.getFileName(contentResolver, uri)
                val pages = PdfHelper.getPageCount(contentResolver, cacheDir, uri)
                if (pages == -1) {
                    _uiState.update {
                        it.copy(
                            isProcessing = false,
                            errorMessage = "This PDF is password-protected. Unlock it first in the Protect tab."
                        )
                    }
                    return@launch
                }
                val thumbs = PdfHelper.renderThumbnails(contentResolver, uri)
                val oldPages = _uiState.value.organizePages
                val defaultRange = if (pages > 0) "1-$pages" else ""
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        organizeFile = PdfFileItem(uri = uri, name = name, pageCount = pages),
                        organizePages = thumbs,
                        splitRangeInput = defaultRange,
                        splitChunkSizeInput = "1"
                    )
                }
                recycleThumbnails(oldPages)
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        errorMessage = e.localizedMessage ?: "Could not load PDF pages."
                    )
                }
            }
        }
    }

    fun rotateOrganizePage(index: Int) {
        _uiState.update { state ->
            if (index !in state.organizePages.indices) return@update state
            val mutable = state.organizePages.toMutableList()
            val item = mutable[index]
            mutable[index] = item.copy(rotationDelta = (item.rotationDelta + 90) % 360)
            state.copy(organizePages = mutable)
        }
    }

    fun moveOrganizePage(index: Int, delta: Int) {
        _uiState.update { state ->
            val target = index + delta
            if (index !in state.organizePages.indices || target !in state.organizePages.indices) {
                return@update state
            }
            val mutable = state.organizePages.toMutableList()
            val item = mutable.removeAt(index)
            mutable.add(target, item)
            state.copy(organizePages = mutable)
        }
    }

    fun removeOrganizePage(index: Int) {
        _uiState.update { state ->
            if (index !in state.organizePages.indices) return@update state
            val mutable = state.organizePages.toMutableList()
            val removed = mutable.removeAt(index)
            if (!removed.bitmap.isRecycled) removed.bitmap.recycle()
            state.copy(organizePages = mutable)
        }
    }

    fun executeOrganizeSave(outputUri: Uri) {
        val file = _uiState.value.organizeFile ?: return
        val pages = _uiState.value.organizePages
        if (pages.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update {
                it.copy(isProcessing = true, processingLabel = "Saving organized PDF...", errorMessage = null)
            }
            try {
                PdfHelper.saveOrganizedPdf(contentResolver, cacheDir, file.uri, pages, outputUri)
                val savedName = PdfHelper.getFileName(contentResolver, outputUri)
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        lastSavedUri = outputUri,
                        lastSavedFileName = savedName,
                        lastSavedMimeType = "application/pdf",
                        lastSavedTitle = "PDF Saved"
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        errorMessage = e.localizedMessage ?: "Failed to save organized PDF."
                    )
                }
            }
        }
    }

    fun executeSplitSingle(outputUri: Uri) {
        val state = _uiState.value
        val file = state.organizeFile ?: return
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update {
                it.copy(isProcessing = true, processingLabel = "Extracting pages...", errorMessage = null)
            }
            try {
                val indices = PdfHelper.parsePageSelection(state.splitRangeInput, file.pageCount)
                PdfHelper.splitPdfToSingle(contentResolver, cacheDir, file.uri, indices, outputUri)
                val savedName = PdfHelper.getFileName(contentResolver, outputUri)
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        lastSavedUri = outputUri,
                        lastSavedFileName = savedName,
                        lastSavedMimeType = "application/pdf",
                        lastSavedTitle = "PDF Saved"
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        errorMessage = e.localizedMessage ?: "Failed to split PDF."
                    )
                }
            }
        }
    }

    fun executeSplitZip(outputUri: Uri) {
        val state = _uiState.value
        val file = state.organizeFile ?: return
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update {
                it.copy(isProcessing = true, processingLabel = "Splitting PDF into ZIP...", errorMessage = null)
            }
            try {
                val groups = when (state.splitZipStrategy) {
                    SplitZipStrategy.EVERY_N_PAGES -> {
                        val n = state.splitChunkSizeInput.toIntOrNull()
                            ?: throw IllegalArgumentException("Enter a valid number of pages per file.")
                        PdfHelper.buildChunkGroups(n, file.pageCount)
                    }
                    SplitZipStrategy.BY_RANGES -> {
                        PdfHelper.parseRangeGroups(state.splitRangeInput, file.pageCount)
                    }
                }
                PdfHelper.splitPdfToZip(contentResolver, cacheDir, file.uri, file.name, groups, outputUri)
                val savedName = PdfHelper.getFileName(contentResolver, outputUri)
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        lastSavedUri = outputUri,
                        lastSavedFileName = savedName,
                        lastSavedMimeType = "application/zip",
                        lastSavedTitle = "Split ZIP Saved"
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        errorMessage = e.localizedMessage ?: "Failed to split PDF."
                    )
                }
            }
        }
    }

    // --- Tools (Watermark, Compress, Extract Text) ---
    fun setToolMode(mode: ToolMode) {
        _uiState.update { it.copy(toolMode = mode, errorMessage = null) }
    }

    fun setToolFile(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val name = PdfHelper.getFileName(contentResolver, uri)
            val pages = PdfHelper.getPageCount(contentResolver, cacheDir, uri)
            if (pages == -1) {
                _uiState.update {
                    it.copy(errorMessage = "This PDF is password-protected. Unlock it first in the Protect tab.")
                }
            } else {
                _uiState.update {
                    it.copy(
                        toolFile = PdfFileItem(uri = uri, name = name, pageCount = pages),
                        extractedTextResult = null,
                        extractRangeInput = ""
                    )
                }
            }
        }
    }

    fun updateWatermarkText(text: String) {
        _uiState.update { it.copy(watermarkText = text) }
    }

    fun setCompressionLevel(level: CompressionLevel) {
        _uiState.update { it.copy(compressionLevel = level) }
    }

    fun updateExtractRangeInput(input: String) {
        _uiState.update { it.copy(extractRangeInput = input) }
    }

    fun toggleExtractIncludeHeaders() {
        _uiState.update { it.copy(extractIncludeHeaders = !it.extractIncludeHeaders) }
    }

    fun executeExtractText() {
        val state = _uiState.value
        val file = state.toolFile ?: return
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update {
                it.copy(isProcessing = true, processingLabel = "Extracting text...", errorMessage = null)
            }
            try {
                val result = PdfHelper.extractText(
                    contentResolver = contentResolver,
                    cacheDir = cacheDir,
                    inputUri = file.uri,
                    rangeSpec = state.extractRangeInput,
                    includePageHeaders = state.extractIncludeHeaders
                )
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        extractedTextResult = result
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        errorMessage = e.localizedMessage ?: "Failed to extract text."
                    )
                }
            }
        }
    }

    fun saveExtractedText(outputUri: Uri) {
        val text = _uiState.value.extractedTextResult?.text ?: return
        if (text.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update {
                it.copy(isProcessing = true, processingLabel = "Saving text file...", errorMessage = null)
            }
            try {
                PdfHelper.saveTextFile(contentResolver, outputUri, text)
                val savedName = PdfHelper.getFileName(contentResolver, outputUri)
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        lastSavedUri = outputUri,
                        lastSavedFileName = savedName,
                        lastSavedMimeType = "text/plain",
                        lastSavedTitle = "Text File Saved"
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        errorMessage = e.localizedMessage ?: "Failed to save text file."
                    )
                }
            }
        }
    }

    fun executeTool(outputUri: Uri) {
        val state = _uiState.value
        val file = state.toolFile ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val label = if (state.toolMode == ToolMode.WATERMARK) "Adding watermark..." else "Compressing PDF..."
            _uiState.update { it.copy(isProcessing = true, processingLabel = label, errorMessage = null) }
            try {
                when (state.toolMode) {
                    ToolMode.WATERMARK -> PdfHelper.addDiagonalWatermark(
                        contentResolver,
                        cacheDir,
                        file.uri,
                        state.watermarkText,
                        outputUri
                    )
                    ToolMode.COMPRESS -> PdfHelper.compressPdf(
                        contentResolver,
                        file.uri,
                        state.compressionLevel,
                        outputUri
                    )
                    ToolMode.EXTRACT_TEXT -> return@launch
                }
                val savedName = PdfHelper.getFileName(contentResolver, outputUri)
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        lastSavedUri = outputUri,
                        lastSavedFileName = savedName,
                        lastSavedMimeType = "application/pdf",
                        lastSavedTitle = "PDF Saved"
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        errorMessage = e.localizedMessage ?: "Operation failed."
                    )
                }
            }
        }
    }

    // --- Security ---
    fun setSecurityMode(mode: SecurityMode) {
        _uiState.update { it.copy(securityMode = mode, passwordInput = "", errorMessage = null) }
    }

    fun setSecurityFile(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val name = PdfHelper.getFileName(contentResolver, uri)
            val pages = PdfHelper.getPageCount(contentResolver, cacheDir, uri)
            _uiState.update {
                it.copy(
                    securityFile = PdfFileItem(uri = uri, name = name, pageCount = pages),
                    passwordInput = ""
                )
            }
        }
    }

    fun updatePassword(input: String) {
        _uiState.update { it.copy(passwordInput = input) }
    }

    fun executeSecurity(outputUri: Uri) {
        val state = _uiState.value
        val file = state.securityFile ?: return
        val password = state.passwordInput
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update {
                it.copy(isProcessing = true, processingLabel = "Updating PDF security...", errorMessage = null)
            }
            try {
                when (state.securityMode) {
                    SecurityMode.UNLOCK -> PdfHelper.unlockPdf(contentResolver, cacheDir, file.uri, password, outputUri)
                    SecurityMode.LOCK -> PdfHelper.lockPdf(contentResolver, cacheDir, file.uri, password, outputUri)
                }
                val savedName = PdfHelper.getFileName(contentResolver, outputUri)
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        passwordInput = "",
                        lastSavedUri = outputUri,
                        lastSavedFileName = savedName,
                        lastSavedMimeType = "application/pdf",
                        lastSavedTitle = "PDF Saved"
                    )
                }
            } catch (e: InvalidPasswordException) {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        errorMessage = "Incorrect password. Please check and try again."
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        errorMessage = e.localizedMessage ?: "Operation failed."
                    )
                }
            }
        }
    }
}
