package com.marcolminc.creditopsv2

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.text.NumberFormat
import java.time.LocalDate
import java.util.Locale
import java.util.concurrent.TimeUnit

class NotificationSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val session = SessionManager(applicationContext)
        val user = session.getUser() ?: return Result.success()
        val auth = session.getAuthHeader() ?: return Result.success()

        return try {
            NotificationSyncEngine.sync(
                context = applicationContext,
                user = user,
                authorization = auth,
                showTray = true
            )
            Result.success()
        } catch (_: java.io.IOException) {
            Result.retry()
        } catch (_: Exception) {
            Result.success()
        }
    }
}

object NotificationWorkScheduler {
    private const val PERIODIC_WORK = "creditops_notification_periodic_sync"
    private const val IMMEDIATE_WORK = "creditops_notification_immediate_sync"

    fun schedule(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val periodic = PeriodicWorkRequestBuilder<NotificationSyncWorker>(30, TimeUnit.MINUTES)
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            PERIODIC_WORK,
            ExistingPeriodicWorkPolicy.UPDATE,
            periodic
        )
    }

    fun syncNow(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<NotificationSyncWorker>()
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            IMMEDIATE_WORK,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(PERIODIC_WORK)
        WorkManager.getInstance(context).cancelUniqueWork(IMMEDIATE_WORK)
    }
}

object NotificationSyncEngine {
    suspend fun sync(
        context: Context,
        user: User,
        authorization: String,
        showTray: Boolean
    ) {
        val repository = NotificationRepository.get(context)
        when (user.role.lowercase(Locale.ROOT)) {
            "fo" -> {
                syncFieldOfficerLoans(repository, user, authorization, showTray)
                syncDueCollections(repository, user, authorization, showTray)
            }
            "bm" -> syncBranchPendingLoans(repository, user, authorization, showTray)
        }
        repository.refresh(user.id)
    }

    private suspend fun syncFieldOfficerLoans(
        repository: NotificationRepository,
        user: User,
        authorization: String,
        showTray: Boolean
    ) {
        val response = NetworkClient.api.loans(
            authorization = authorization,
            perPage = 100,
            page = 1
        )
        if (!response.isSuccessful) return
        val loans = parseLoansPayload(response.body())
        val seededKey = "fo_loan_status_seeded"
        val seeded = repository.readSyncState(user.id, seededKey) == "1"

        loans.forEach { loan ->
            val loanId = loan.id ?: return@forEach
            val currentStatus = loan.status?.lowercase(Locale.ROOT) ?: return@forEach
            val stateKey = "loan_status_$loanId"
            val previousStatus = repository.readSyncState(user.id, stateKey)
            if (seeded && previousStatus != null && previousStatus != currentStatus) {
                val event = loanStatusEvent(loan, previousStatus, currentStatus)
                if (event != null) {
                    repository.insert(
                        userId = user.id,
                        eventKey = "loan_status:$loanId:$currentStatus",
                        title = event.first,
                        message = event.second,
                        category = if (currentStatus == "rejected") "attention" else "workflow",
                        destination = NOTIFICATION_DESTINATION_LOANS,
                        entityId = loanId,
                        showTray = showTray
                    )
                }
            }
            repository.writeSyncState(user.id, stateKey, currentStatus)
        }
        if (!seeded) repository.writeSyncState(user.id, seededKey, "1")
    }

    private fun loanStatusEvent(
        loan: LoanDto,
        previousStatus: String,
        currentStatus: String
    ): Pair<String, String>? {
        val customer = loan.displayCustomer()
        val number = loan.id?.let { "Loan #$it" } ?: "Loan"
        return when (currentStatus) {
            "approved" -> "Loan approved" to "$number for $customer was approved and is awaiting disbursement."
            "rejected" -> {
                val reason = loan.rejectionReason?.trim().orEmpty()
                val suffix = if (reason.isBlank()) "Open the loan to review and amend it." else "Reason: $reason"
                "Loan needs amendment" to "$number for $customer was rejected. $suffix"
            }
            "disbursed", "active" -> "Loan disbursed" to "$number for $customer is now active."
            "defaulted" -> "Loan moved to default" to "$number for $customer requires collection follow-up."
            "closed" -> "Loan closed" to "$number for $customer has been fully settled."
            else -> if (previousStatus == "applied") {
                "Loan status updated" to "$number for $customer changed to ${currentStatus.replace('_', ' ')}."
            } else null
        }
    }

    private suspend fun syncDueCollections(
        repository: NotificationRepository,
        user: User,
        authorization: String,
        showTray: Boolean
    ) {
        val response = NetworkClient.api.dueSchedule(authorization = authorization)
        if (!response.isSuccessful) return
        val payload = response.body() ?: return
        val summary = payload.resolvedSummary()
        val customerCount = summary.customerCount ?: payload.resolvedCustomers().size
        val total = summary.totalCollectable
            ?: ((summary.todayDueAmount ?: 0.0) + (summary.arrearsAmount ?: 0.0))
        if (customerCount <= 0 && total <= 0.0) return

        val formatter = NumberFormat.getNumberInstance(Locale.US).apply { maximumFractionDigits = 0 }
        repository.insert(
            userId = user.id,
            eventKey = "daily_collections:${LocalDate.now()}",
            title = "Collections ready for today",
            message = "$customerCount customer${if (customerCount == 1) "" else "s"} • TZS ${formatter.format(total)} collectable.",
            category = "reminder",
            destination = NOTIFICATION_DESTINATION_COLLECTIONS,
            showTray = showTray
        )
    }

    private suspend fun syncBranchPendingLoans(
        repository: NotificationRepository,
        user: User,
        authorization: String,
        showTray: Boolean
    ) {
        val response = NetworkClient.api.loans(
            authorization = authorization,
            status = "applied",
            perPage = 100,
            page = 1
        )
        if (!response.isSuccessful) return
        val pending = parseLoansPayload(response.body())
        val currentIds = pending.mapNotNull { it.id }.toSet()
        val stateKey = "bm_pending_loan_ids"
        val previousRaw = repository.readSyncState(user.id, stateKey)
        val previousIds = previousRaw
            ?.split(',')
            ?.mapNotNull { it.toIntOrNull() }
            ?.toSet()
            ?: emptySet()

        if (previousRaw != null) {
            val newIds = currentIds - previousIds
            val newLoans = pending.filter { loan -> loan.id?.let { it in newIds } == true }
            if (newLoans.size > 5) {
                repository.insert(
                    userId = user.id,
                    eventKey = "bm_new_loans:${currentIds.sorted().joinToString("-")}",
                    title = "${newLoans.size} new loan applications",
                    message = "Open Branch Approvals to review the new applications.",
                    category = "workflow",
                    destination = NOTIFICATION_DESTINATION_APPROVALS,
                    showTray = showTray
                )
            } else {
                newLoans.forEach { loan ->
                    val loanId = loan.id ?: return@forEach
                    val principal = loan.principalAmount?.let {
                        NumberFormat.getNumberInstance(Locale.US).apply { maximumFractionDigits = 0 }.format(it)
                    }
                    val amountText = principal?.let { " for TZS $it" }.orEmpty()
                    repository.insert(
                        userId = user.id,
                        eventKey = "bm_new_loan:$loanId",
                        title = "New loan application",
                        message = "${loan.displayCustomer()} submitted Loan #$loanId$amountText.",
                        category = "workflow",
                        destination = NOTIFICATION_DESTINATION_APPROVALS,
                        entityId = loanId,
                        showTray = showTray
                    )
                }
            }
        }

        repository.writeSyncState(
            user.id,
            stateKey,
            currentIds.sorted().joinToString(",")
        )
    }
}
