package com.example.viewmodel

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.ContractAnalysisAiService
import com.example.data.ScanReservationResult
import com.example.data.SignSafeRepository
import com.example.extraction.DocumentTextExtractor
import com.example.extraction.ExtractionException
import com.example.model.AnalysisOutcome
import com.example.model.ContractAnalysisReport
import com.example.model.ScanStage
import com.example.model.UserQuotaProfile
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface ScanUiState {
    data object Idle : ScanUiState
    data class Scanning(val stage: ScanStage, val filename: String) : ScanUiState
    data class Success(val report: ContractAnalysisReport) : ScanUiState
    data class Rejected(val documentTypeDetected: String, val reason: String) : ScanUiState
    data class Error(val message: String, val isAllowanceBlocked: Boolean = false) : ScanUiState
}

class SignSafeViewModel(
    private val repository: SignSafeRepository,
    private val aiService: ContractAnalysisAiService,
    private val currentUserId: String
) : ViewModel() {

    private val scanMutex = Mutex()

    init {
        viewModelScope.launch {
            repository.initQuotaProfileIfAbsent(currentUserId)
        }
    }

    val quotaState: StateFlow<UiState<UserQuotaProfile>> = repository.observeQuotaProfile(currentUserId)
        .map<UserQuotaProfile, UiState<UserQuotaProfile>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing quota profile", rootError)
            emit(UiState.Error(rootError.message ?: "Unable to load scan allowance."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val historyState: StateFlow<UiState<List<ContractAnalysisReport>>> = repository.observeAnalyses(currentUserId)
        .map<List<ContractAnalysisReport>, UiState<List<ContractAnalysisReport>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing analysis history", rootError)
            emit(UiState.Error(rootError.message ?: "Unable to load analysis history."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    private val _scanState = MutableStateFlow<ScanUiState>(ScanUiState.Idle)
    val scanState: StateFlow<ScanUiState> = _scanState.asStateFlow()

    private val _selectedReport = MutableStateFlow<ContractAnalysisReport?>(null)
    val selectedReport: StateFlow<ContractAnalysisReport?> = _selectedReport.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    fun clearActionMessage() {
        _actionMessage.value = null
    }

    fun selectHistoryReport(report: ContractAnalysisReport) {
        _selectedReport.value = report
    }

    fun resetScanState() {
        if (_scanState.value !is ScanUiState.Scanning) {
            _scanState.value = ScanUiState.Idle
        }
    }

    fun analyzeFile(context: Context, uri: Uri, displayFilename: String) {
        runProtectedScan(initialFilename = displayFilename, context = context) {
            withContext(Dispatchers.IO) {
                DocumentTextExtractor.extractFromUri(context.applicationContext, uri)
            }
        }
    }

    fun analyzePastedText(context: Context, rawText: String) {
        runProtectedScan(initialFilename = "Pasted Contract.txt", context = context) {
            DocumentTextExtractor.extractFromPastedText(rawText)
        }
    }

    private fun runProtectedScan(
        initialFilename: String,
        context: Context,
        extractBlock: suspend () -> com.example.extraction.ExtractedDocument
    ) {
        if (!scanMutex.tryLock()) {
            _actionMessage.value = "A scan is already in progress."
            return
        }

        viewModelScope.launch {
            var reservedCreditUsedFreeScan: Boolean? = null
            try {
                // Stage 1: Genuine in-memory text extraction
                _scanState.value = ScanUiState.Scanning(ScanStage.EXTRACTING_TEXT, initialFilename)
                val extracted = extractBlock()

                if (!isNetworkAvailable(context)) {
                    _scanState.value = ScanUiState.Error(
                        "No internet connection detected. Reconnect and try again."
                    )
                    return@launch
                }

                // Atomic allowance & rate-limit gate BEFORE invoking Gemini
                when (val reservation = repository.reserveScanAllowance(currentUserId)) {
                    is ScanReservationResult.Reserved -> {
                        reservedCreditUsedFreeScan = reservation.usedFreeScan
                    }
                    is ScanReservationResult.InsufficientAllowance -> {
                        _scanState.value = ScanUiState.Error(
                            message = reservation.message,
                            isAllowanceBlocked = true
                        )
                        return@launch
                    }
                    is ScanReservationResult.DailyLimitReached -> {
                        _scanState.value = ScanUiState.Error(reservation.message)
                        return@launch
                    }
                    is ScanReservationResult.Failed -> {
                        _scanState.value = ScanUiState.Error(reservation.message)
                        return@launch
                    }
                }

                // Stage 2: Checking freelancer risks via Firebase AI Logic
                _scanState.value = ScanUiState.Scanning(ScanStage.CHECKING_RISKS, extracted.filename)
                val outcome = aiService.analyzeContract(
                    extractedText = extracted.text,
                    originalFilename = extracted.filename,
                    userId = currentUserId
                )

                // Stage 3: Finalizing quotation verification & persistence
                _scanState.value = ScanUiState.Scanning(ScanStage.VERIFYING_QUOTES, extracted.filename)

                when (outcome) {
                    is AnalysisOutcome.RejectedNonFreelance -> {
                        reservedCreditUsedFreeScan?.let { usedFree ->
                            repository.refundCreditIfApplicable(currentUserId, usedFree)
                        }
                        _scanState.value = ScanUiState.Rejected(
                            documentTypeDetected = outcome.documentTypeDetected,
                            reason = outcome.reason
                        )
                    }
                    is AnalysisOutcome.Success -> {
                        val saveResult = repository.saveAnalysisReport(currentUserId, outcome.report)
                        val persisted = saveResult.getOrElse {
                            // Even if cloud history save hit a transient issue, show the verified report and notify
                            _actionMessage.value = "Report ready (history sync failed: ${it.localizedMessage})"
                            outcome.report
                        }
                        _selectedReport.value = persisted
                        _scanState.value = ScanUiState.Success(persisted)
                    }
                }
            } catch (e: ExtractionException) {
                _scanState.value = ScanUiState.Error(e.message ?: "Unable to extract document text.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Contract scan failed", e)
                _scanState.value = ScanUiState.Error(
                    e.localizedMessage ?: "Contract analysis failed. Please try again."
                )
            } finally {
                scanMutex.unlock()
            }
        }
    }

    fun deleteAnalysis(analysisId: String, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            if (analysisId.isBlank()) {
                _selectedReport.value = null
                onDeleted()
                return@launch
            }
            val result = repository.deleteAnalysis(currentUserId, analysisId)
            result.onSuccess {
                if (_selectedReport.value?.id == analysisId) {
                    _selectedReport.value = null
                }
                _actionMessage.value = "Analysis deleted."
                onDeleted()
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Failed to delete analysis."
            }
        }
    }

    fun deleteAllMyData(onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            val result = repository.deleteAllUserData(currentUserId)
            result.onSuccess {
                _selectedReport.value = null
                _scanState.value = ScanUiState.Idle
                _actionMessage.value = "All saved analysis data deleted."
                onComplete()
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Failed to delete user data."
            }
        }
    }

    fun grantDevTestCredit() {
        viewModelScope.launch {
            val result = repository.grantDevTestCredit(currentUserId)
            result.onSuccess {
                _actionMessage.value = "Dev test credit added (+1 scan)."
            }.onFailure { err ->
                _actionMessage.value = err.localizedMessage ?: "Failed to grant test credit."
            }
        }
    }

    private fun isNetworkAvailable(context: Context): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return true
        val activeNetwork = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(activeNetwork) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private companion object {
        const val TAG = "SignSafeVM"
    }
}
