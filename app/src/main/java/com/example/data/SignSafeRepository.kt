package com.example.data

import android.content.Context
import com.example.BuildConfig
import com.example.R
import com.example.model.CheckStatus
import com.example.model.ContractAnalysisReport
import com.example.model.ContractVerdict
import com.example.model.DeadlineDetails
import com.example.model.MoneyDetails
import com.example.model.NOT_FOUND
import com.example.model.NegotiationScript
import com.example.model.RiskCheckItem
import com.example.model.RiskSeverity
import com.example.model.UserQuotaProfile
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

sealed class ScanReservationResult {
    data class Reserved(val usedFreeScan: Boolean) : ScanReservationResult()
    data class InsufficientAllowance(val message: String) : ScanReservationResult()
    data class DailyLimitReached(val message: String) : ScanReservationResult()
    data class Failed(val message: String) : ScanReservationResult()
}

class SignSafeRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    companion object {
        const val MAX_DAILY_SCANS = 10
        const val MAX_CREDITS_CAP = 25
    }

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun currentUtcDateString(): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return formatter.format(Date())
    }

    fun observeQuotaProfile(userId: String): Flow<UserQuotaProfile> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val docRef = db.collection("users").document(userId)
        val today = currentUtcDateString()

        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) {
                        UserQuotaProfile(
                            userId = userId,
                            freeScanUsed = false,
                            creditsRemaining = 0,
                            dailyScanCount = 0,
                            dailyWindowDate = today
                        )
                    } else {
                        val data = snapshot.data.orEmpty()
                        val storedDate = (data["dailyWindowDate"] as? String).orEmpty().ifBlank { today }
                        val rawDaily = (data["dailyScanCount"] as? Number)?.toInt() ?: 0
                        UserQuotaProfile(
                            userId = userId,
                            freeScanUsed = data["freeScanUsed"] as? Boolean ?: false,
                            creditsRemaining = (data["creditsRemaining"] as? Number)?.toInt() ?: 0,
                            dailyScanCount = if (storedDate == today) rawDaily else 0,
                            dailyWindowDate = today
                        )
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, docRef.path)
                    }
                    throw error
                }
        )
    }

    fun observeAnalyses(userId: String): Flow<List<ContractAnalysisReport>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val colRef = db.collection("users").document(userId).collection("analyses")
        val path = colRef.path

        emitAll(
            colRef.orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { querySnapshot ->
                    querySnapshot.documents.mapNotNull { doc -> decodeAnalysisDocument(doc) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    /**
     * Atomically verifies and consumes either the one-time free scan or 1 credit,
     * plus checks the daily scan cost cap BEFORE calling Gemini.
     */
    suspend fun reserveScanAllowance(userId: String): ScanReservationResult {
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed." }
            val docRef = db.collection("users").document(userId)
            val today = currentUtcDateString()

            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                if (!snap.exists()) {
                    val initMap = mapOf(
                        "userId" to userId,
                        "freeScanUsed" to true,
                        "creditsRemaining" to 0,
                        "dailyScanCount" to 1,
                        "dailyWindowDate" to today,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    tx.set(docRef, initMap)
                    ScanReservationResult.Reserved(usedFreeScan = true)
                } else {
                    val freeUsed = snap.getBoolean("freeScanUsed") ?: false
                    val credits = (snap.getLong("creditsRemaining") ?: 0L).toInt()
                    val storedDate = snap.getString("dailyWindowDate") ?: today
                    val currentDaily = if (storedDate == today) {
                        (snap.getLong("dailyScanCount") ?: 0L).toInt()
                    } else {
                        0
                    }

                    if (currentDaily >= MAX_DAILY_SCANS) {
                        ScanReservationResult.DailyLimitReached(
                            "Daily scan limit ($MAX_DAILY_SCANS) reached for today to protect service capacity. Try again tomorrow."
                        )
                    } else if (!freeUsed) {
                        tx.update(
                            docRef,
                            mapOf(
                                "freeScanUsed" to true,
                                "dailyScanCount" to (currentDaily + 1),
                                "dailyWindowDate" to today,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        ScanReservationResult.Reserved(usedFreeScan = true)
                    } else if (credits > 0) {
                        tx.update(
                            docRef,
                            mapOf(
                                "creditsRemaining" to (credits - 1),
                                "dailyScanCount" to (currentDaily + 1),
                                "dailyWindowDate" to today,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        ScanReservationResult.Reserved(usedFreeScan = false)
                    } else {
                        ScanReservationResult.InsufficientAllowance(
                            "Your 1 free contract scan has been used. Unlock additional scans below (payments coming soon)."
                        )
                    }
                }
            }.await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            ScanReservationResult.Failed(e.localizedMessage ?: "Unable to verify scan allowance.")
        }
    }

    /**
     * Initializes a fresh zero-state user quota profile if not already present in Firestore.
     */
    suspend fun initQuotaProfileIfAbsent(userId: String) {
        val path = "users/$userId"
        try {
            val uid = requireUserId()
            check(uid == userId)
            val docRef = db.collection("users").document(userId)
            val today = currentUtcDateString()
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val initMap = mapOf(
                    "userId" to userId,
                    "freeScanUsed" to false,
                    "creditsRemaining" to 0,
                    "dailyScanCount" to 0,
                    "dailyWindowDate" to today,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(initMap).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
        }
    }

    /**
     * Refunds a reserved credit if document validation/non-freelance rejection happened cleanly
     * without completing a valid report (does NOT un-use free scan if already consumed, or refunds 1 credit when credit was spent).
     */
    suspend fun refundCreditIfApplicable(userId: String, usedFreeScan: Boolean) {
        if (usedFreeScan) return
        val path = "users/$userId"
        try {
            val uid = requireUserId()
            check(uid == userId)
            val docRef = db.collection("users").document(userId)
            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                if (snap.exists()) {
                    val credits = (snap.getLong("creditsRemaining") ?: 0L).toInt()
                    if (credits < MAX_CREDITS_CAP) {
                        tx.update(
                            docRef,
                            mapOf(
                                "creditsRemaining" to (credits + 1),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
                null
            }.await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
        }
    }

    /**
     * Development-only test-credit mechanism. Disabled in production release builds.
     */
    suspend fun grantDevTestCredit(userId: String): Result<Unit> {
        if (!BuildConfig.DEBUG) {
            return Result.failure(IllegalStateException("Test credits are disabled in production builds."))
        }
        val path = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            val docRef = db.collection("users").document(userId)
            val today = currentUtcDateString()

            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                if (!snap.exists()) {
                    tx.set(
                        docRef,
                        mapOf(
                            "userId" to userId,
                            "freeScanUsed" to false,
                            "creditsRemaining" to 1,
                            "dailyScanCount" to 0,
                            "dailyWindowDate" to today,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    val currentCredits = (snap.getLong("creditsRemaining") ?: 0L).toInt()
                    val nextCredits = (currentCredits + 1).coerceAtMost(MAX_CREDITS_CAP)
                    tx.update(
                        docRef,
                        mapOf(
                            "creditsRemaining" to nextCredits,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                null
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Saves ONLY the validated analysis metadata & JSON fields (never raw contract text or source file).
     */
    suspend fun saveAnalysisReport(userId: String, report: ContractAnalysisReport): Result<ContractAnalysisReport> {
        var docPath = "users/$userId/analyses"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            val docRef = db.collection("users").document(userId).collection("analyses").document()
            docPath = docRef.path

            val payload = mapOf(
                "userId" to uid,
                "originalFilename" to report.originalFilename.take(200).ifBlank { "Contract.txt" },
                "fileDeleted" to true,
                "documentTypeDetected" to report.documentTypeDetected.take(120).ifBlank { "Freelance Agreement" },
                "riskScore" to report.riskScore.coerceIn(0, 100),
                "verdict" to report.verdict.name,
                "summary" to report.summary.take(1200).ifBlank { "Contract reviewed." },
                "money" to mapOf(
                    "totalFee" to report.money.totalFee.take(300),
                    "currency" to report.money.currency.take(100),
                    "paymentDue" to report.money.paymentDue.take(300),
                    "killFee" to report.money.killFee.take(300),
                    "lateFee" to report.money.lateFee.take(300)
                ),
                "deadlines" to mapOf(
                    "dates" to report.deadlines.dates.take(400),
                    "noticePeriods" to report.deadlines.noticePeriods.take(400),
                    "renewalTerms" to report.deadlines.renewalTerms.take(400),
                    "missedDeadlineConsequences" to report.deadlines.missedDeadlineConsequences.take(500)
                ),
                "checks" to report.checks.take(8).map { check ->
                    mapOf(
                        "category" to check.category,
                        "status" to check.status.name,
                        "severity" to check.severity.name,
                        "originalQuote" to check.originalQuote.take(600),
                        "explanation" to check.explanation.take(500),
                        "freelancerImpact" to check.freelancerImpact.take(500),
                        "saferAlternative" to check.saferAlternative.take(500)
                    )
                },
                "missingClauses" to report.missingClauses.take(25).map { it.take(250) },
                "negotiationScripts" to report.negotiationScripts.take(16).map { script ->
                    mapOf(
                        "category" to script.category,
                        "title" to script.title.take(150),
                        "message" to script.message.take(1500)
                    )
                },
                "createdAt" to FieldValue.serverTimestamp()
            )

            docRef.set(payload).await()
            Result.success(
                report.copy(
                    id = docRef.id,
                    userId = uid,
                    fileDeleted = true,
                    createdAtMillis = System.currentTimeMillis()
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteAnalysis(userId: String, analysisId: String): Result<Unit> {
        val docPath = "users/$userId/analyses/$analysisId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }
            require(analysisId.isNotBlank()) { "Analysis ID must not be blank." }
            db.collection("users").document(userId).collection("analyses").document(analysisId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteAllUserData(userId: String): Result<Unit> {
        val rootPath = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch" }

            val analysesSnap = db.collection("users").document(userId)
                .collection("analyses").get().await()
            val docs = analysesSnap.documents
            for (chunk in docs.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            db.collection("users").document(userId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, rootPath)
            Result.failure(e)
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun decodeAnalysisDocument(doc: DocumentSnapshot): ContractAnalysisReport? {
        val data = doc.data ?: return null
        val moneyMap = data["money"] as? Map<String, Any?> ?: emptyMap()
        val deadlinesMap = data["deadlines"] as? Map<String, Any?> ?: emptyMap()
        val checksList = data["checks"] as? List<Map<String, Any?>> ?: emptyList()
        val missingList = data["missingClauses"] as? List<*> ?: emptyList<Any>()
        val scriptsList = data["negotiationScripts"] as? List<Map<String, Any?>> ?: emptyList()
        val createdAt = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            ?: Timestamp.now()

        return ContractAnalysisReport(
            id = doc.id,
            userId = data["userId"] as? String ?: "",
            originalFilename = data["originalFilename"] as? String ?: "Contract",
            fileDeleted = data["fileDeleted"] as? Boolean ?: true,
            documentTypeDetected = data["documentTypeDetected"] as? String ?: "Freelance Agreement",
            riskScore = (data["riskScore"] as? Number)?.toInt() ?: 0,
            verdict = ContractVerdict.fromRaw(data["verdict"] as? String),
            summary = data["summary"] as? String ?: "",
            money = MoneyDetails(
                totalFee = moneyMap["totalFee"] as? String ?: NOT_FOUND,
                currency = moneyMap["currency"] as? String ?: NOT_FOUND,
                paymentDue = moneyMap["paymentDue"] as? String ?: NOT_FOUND,
                killFee = moneyMap["killFee"] as? String ?: NOT_FOUND,
                lateFee = moneyMap["lateFee"] as? String ?: NOT_FOUND
            ),
            deadlines = DeadlineDetails(
                dates = deadlinesMap["dates"] as? String ?: NOT_FOUND,
                noticePeriods = deadlinesMap["noticePeriods"] as? String ?: NOT_FOUND,
                renewalTerms = deadlinesMap["renewalTerms"] as? String ?: NOT_FOUND,
                missedDeadlineConsequences = deadlinesMap["missedDeadlineConsequences"] as? String ?: NOT_FOUND
            ),
            checks = checksList.map { item ->
                RiskCheckItem(
                    category = item["category"] as? String ?: "",
                    status = CheckStatus.fromRaw(item["status"] as? String),
                    severity = RiskSeverity.fromRaw(item["severity"] as? String),
                    originalQuote = item["originalQuote"] as? String ?: NOT_FOUND,
                    explanation = item["explanation"] as? String ?: "",
                    freelancerImpact = item["freelancerImpact"] as? String ?: "",
                    saferAlternative = item["saferAlternative"] as? String ?: ""
                )
            },
            missingClauses = missingList.mapNotNull { it as? String },
            negotiationScripts = scriptsList.map { script ->
                NegotiationScript(
                    category = script["category"] as? String ?: "",
                    title = script["title"] as? String ?: "",
                    message = script["message"] as? String ?: ""
                )
            },
            createdAtMillis = createdAt.toDate().time
        )
    }
}
