package com.pdfutility.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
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

    // --- Merge ---
    fun addMergeFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val newItems = uris.map { uri ->
                val name = PdfHelper.getFileName(contentResolver, uri)
                val pages = PdfHelper.getPageCount(contentResolver, uri)
                PdfFileItem(uri = uri, name = name, pageCount = pages)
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
        if (files.size < 2) return
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null) }
            try {
                PdfHelper.mergePdfs(contentResolver, files.map { it.uri }, outputUri)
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
                        errorMessage = e.localizedMessage ?: "Failed to merge PDFs."
                    )
                }
            }
        }
    }

    // --- Split ---
    fun setSplitFile(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null) }
            val name = PdfHelper.getFileName(contentResolver, uri)
            val pages = PdfHelper.getPageCount(contentResolver, uri)
            if (pages == -1) {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        errorMessage = "This PDF is password-protected. Unlock it first in the Protect tab."
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        splitFile = PdfFileItem(uri = uri, name = name, pageCount = pages),
                        pageRangeInput = if (pages > 0) "1-$pages" else "",
                        rangeError = null
                    )
                }
            }
        }
    }

    fun updatePageRange(input: String) {
        val maxPages = _uiState.value.splitFile?.pageCount ?: 0
        val error = if (input.isBlank() || maxPages <= 0) {
            null
        } else {
            PdfHelper.parsePageRanges(input, maxPages).exceptionOrNull()?.message
        }
        _uiState.update { it.copy(pageRangeInput = input, rangeError = error) }
    }

    fun executeSplit(outputUri: Uri) {
        val file = _uiState.value.splitFile ?: return
        val parsed = PdfHelper.parsePageRanges(_uiState.value.pageRangeInput, file.pageCount)
        val pages = parsed.getOrElse { err ->
            _uiState.update { it.copy(rangeError = err.message) }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null) }
            try {
                PdfHelper.splitPdf(contentResolver, file.uri, pages, outputUri)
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
                        errorMessage = e.localizedMessage ?: "Failed to extract pages."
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
            _uiState.update { it.copy(isProcessing = true, errorMessage = null) }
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
