package com.pdfutility.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.pdfutility.app.data.CompressionLevel
import com.pdfutility.app.data.PdfFileItem
import com.pdfutility.app.data.PdfHelper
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

    private val _uiState = MutableStateFlow(PdfUiState())
    val uiState: StateFlow<PdfUiState> = _uiState.asStateFlow()

    fun selectTab(tab: PdfTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun dismissSuccessDialog() {
        _uiState.update { it.copy(lastSavedUri = null, lastSavedFileName = null) }
    }

    fun suggestedFileName(prefix: String): String {
        val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        return "${prefix}_${dateStr}.pdf"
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
                val pages = if (isImg) 1 else PdfHelper.getPageCount(contentResolver, uri)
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
                PdfHelper.mergeMixedFiles(contentResolver, files, outputUri)
                val savedName = PdfHelper.getFileName(contentResolver, outputUri)
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        lastSavedUri = outputUri,
                        lastSavedFileName = savedName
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

    // --- Organize (Visual Page Grid) ---
    fun loadOrganizeFile(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update {
                it.copy(isProcessing = true, processingLabel = "Rendering page previews...", errorMessage = null)
            }
            try {
                val name = PdfHelper.getFileName(contentResolver, uri)
                val pages = PdfHelper.getPageCount(contentResolver, uri)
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
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        organizeFile = PdfFileItem(uri = uri, name = name, pageCount = pages),
                        organizePages = thumbs
                    )
                }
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
            mutable.removeAt(index)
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
                PdfHelper.saveOrganizedPdf(contentResolver, file.uri, pages, outputUri)
                val savedName = PdfHelper.getFileName(contentResolver, outputUri)
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        lastSavedUri = outputUri,
                        lastSavedFileName = savedName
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

    // --- Tools (Watermark & Compress) ---
    fun setToolMode(mode: ToolMode) {
        _uiState.update { it.copy(toolMode = mode, errorMessage = null) }
    }

    fun setToolFile(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val name = PdfHelper.getFileName(contentResolver, uri)
            val pages = PdfHelper.getPageCount(contentResolver, uri)
            if (pages == -1) {
                _uiState.update {
                    it.copy(errorMessage = "This PDF is password-protected. Unlock it first in the Protect tab.")
                }
            } else {
                _uiState.update {
                    it.copy(toolFile = PdfFileItem(uri = uri, name = name, pageCount = pages))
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
                }
                val savedName = PdfHelper.getFileName(contentResolver, outputUri)
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        lastSavedUri = outputUri,
                        lastSavedFileName = savedName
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
        _uiState.update { it.copy(securityMode = mode, errorMessage = null) }
    }

    fun setSecurityFile(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val name = PdfHelper.getFileName(contentResolver, uri)
            val pages = PdfHelper.getPageCount(contentResolver, uri)
            _uiState.update {
                it.copy(securityFile = PdfFileItem(uri = uri, name = name, pageCount = pages))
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
                    SecurityMode.UNLOCK -> PdfHelper.unlockPdf(contentResolver, file.uri, password, outputUri)
                    SecurityMode.LOCK -> PdfHelper.lockPdf(contentResolver, file.uri, password, outputUri)
                }
                val savedName = PdfHelper.getFileName(contentResolver, outputUri)
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        passwordInput = "",
                        lastSavedUri = outputUri,
                        lastSavedFileName = savedName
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
