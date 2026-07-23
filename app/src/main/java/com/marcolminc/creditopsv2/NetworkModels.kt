package com.marcolminc.creditopsv2

import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.annotations.SerializedName

// ---------- Auth ----------

data class LoginRequest(
    val phone: String,
    val pin: String,
    @SerializedName("device_id") val deviceId: String? = null,
    @SerializedName("device_name") val deviceName: String? = null,
    val platform: String? = null
)

data class AuthResponse(
    @SerializedName("token_type") val tokenType: String,
    @SerializedName("access_token") val accessToken: String,
    @SerializedName("user") val user: User,
    @SerializedName("must_change_pin") val mustChangePin: Boolean = false
) {
    fun requiresPinChange(): Boolean = mustChangePin || user.mustChangePin
}

data class ChangePinRequest(
    @SerializedName("current_pin") val currentPin: String,
    @SerializedName("new_pin") val newPin: String,
    @SerializedName("new_pin_confirmation") val newPinConfirmation: String
)

data class User(
    val id: Int,
    val name: String,
    val phone: String,
    val role: String,
    @SerializedName("branch_id") val branchId: Int?,
    @SerializedName("region_id") val regionId: Int?,
    val status: String,
    @SerializedName("must_change_pin") val mustChangePin: Boolean = false,
    @SerializedName("officer_code") val officerCode: String? = null,
    @SerializedName("profile_photo_url") val profilePhotoUrl: String? = null,
    @SerializedName("avatar_url") val avatarUrl: String? = null,
    @SerializedName("branch_name") val branchName: String? = null,
    @SerializedName("branch_code") val branchCode: String? = null,
    @SerializedName("region_name") val regionName: String? = null,
    @SerializedName("region_code") val regionCode: String? = null,
    @SerializedName("security_questions_set") val securityQuestionsSet: Boolean = false,
    val permissions: List<String> = emptyList()
)


// ---------- Sys Admin user management ----------

data class CreateStaffUserRequest(
    val name: String,
    val phone: String,
    val role: String,
    @SerializedName("branch_id") val branchId: Int? = null,
    @SerializedName("region_id") val regionId: Int? = null,
    @SerializedName("temporary_pin") val temporaryPin: String,
    @SerializedName("support_reason") val supportReason: String
)

data class CreateRegionRequest(
    val name: String,
    val code: String
)

data class CreateBranchRequest(
    @SerializedName("region_id") val regionId: Int,
    val name: String,
    val code: String
)

data class ResetUserPinRequest(
    @SerializedName("temporary_pin") val temporaryPin: String,
    @SerializedName("support_reason") val supportReason: String
)

data class ForceLogoutUserRequest(
    @SerializedName("support_reason") val supportReason: String
)

data class SupportReasonRequest(
    @SerializedName("support_reason") val supportReason: String
)

data class RegisterDeviceRequest(
    @SerializedName("device_id") val deviceId: String,
    @SerializedName("device_name") val deviceName: String,
    val platform: String = "android",
    @SerializedName("app_version") val appVersion: String? = null,
    @SerializedName("os_version") val osVersion: String? = null
)

data class DeviceCommandAckRequest(
    @SerializedName("device_id") val deviceId: String
)

data class SecurityQuestionAnswerRequest(
    @SerializedName("question_text") val questionText: String,
    val answer: String,
    @SerializedName("question_key") val questionKey: String? = null
)

data class SecurityQuestionsSetupRequest(
    val questions: List<SecurityQuestionAnswerRequest>
)

data class ForgotPinStartRequest(
    val phone: String,
    val email: String? = null,
    @SerializedName("device_id") val deviceId: String? = null,
    @SerializedName("device_name") val deviceName: String? = null,
    val platform: String? = "android"
)

data class ForgotPinAnswerRequest(
    @SerializedName("question_id") val questionId: Int,
    val answer: String
)

data class ForgotPinVerifyRequest(
    @SerializedName("request_id") val requestId: Int,
    val answers: List<ForgotPinAnswerRequest>
)

data class ForgotPinResetRequest(
    @SerializedName("pin_reset_token") val pinResetToken: String,
    @SerializedName("new_pin") val newPin: String,
    @SerializedName("new_pin_confirmation") val newPinConfirmation: String
)

data class ResolvePinResetTicketRequest(
    @SerializedName("support_reason") val supportReason: String,
    @SerializedName("temporary_pin") val temporaryPin: String? = null
)

// ---------- Generic Laravel wrappers ----------

data class ApiListResponse<T>(
    val data: List<T> = emptyList(),
    val meta: Map<String, Any>? = null,
    val links: Map<String, Any>? = null
)

data class ApiDataResponse<T>(
    val data: T? = null,
    val message: String? = null,
    val meta: Map<String, Any>? = null
)

// ---------- Customers ----------

data class CustomerDto(
    val id: Int? = null,
    val name: String? = null,
    @SerializedName("full_name") val fullName: String? = null,
    val phone: String? = null,
    @SerializedName("business_name") val businessName: String? = null,
    @SerializedName("business_type") val businessType: String? = null,
    @SerializedName("business_location") val businessLocation: String? = null,
    @SerializedName(
        value = "monthly_revenue_estimate",
        alternate = ["monthly_revenue", "monthly_income_estimate", "monthly_income"]
    ) val monthlyRevenueEstimate: Double? = null,
    @SerializedName(
        value = "current_takeaway_amount",
        alternate = [
            "current_take_home_amount",
            "take_home_amount",
            "takeaway_amount",
            "net_salary",
            "net_monthly_income"
        ]
    ) val currentTakeawayAmount: Double? = null,
    @SerializedName("business_age_months") val businessAgeMonths: Int? = null,
    val status: String? = null,
    @SerializedName("identity_document_type") val identityDocumentType: String? = null,
    @SerializedName("identity_document_number") val identityDocumentNumber: String? = null,
    @SerializedName("profile_completeness_percent") val profileCompletenessPercent: Double? = null
) {
    fun displayName(): String = fullName ?: name ?: "Unnamed Customer"
    fun displayBusiness(): String = businessName ?: businessType?.replaceFirstChar { it.titlecase() } ?: "No business captured"
}

data class ProfileCompletenessDto(
    val percent: Double? = null,
    @SerializedName("completeness_percent") val completenessPercent: Double? = null,
    @SerializedName("loan_readiness") val loanReadiness: String? = null,
    @SerializedName("onboarding_id") val onboardingId: Int? = null,
    @SerializedName("missing_items") val missingItems: List<String> = emptyList()
) {
    fun resolvedPercent(): Double = completenessPercent ?: percent ?: 0.0
}

// ---------- Customer onboarding ----------

data class CustomerOnboardingDraftRequest(
    @SerializedName("client_uuid") val clientUuid: String,
    val customer: OnboardingCustomerPayload,
    val business: OnboardingBusinessPayload,
    val location: OnboardingLocationRequestPayload,
    @SerializedName("sync_status") val syncStatus: String = "synced",
    @SerializedName("last_client_updated_at") val lastClientUpdatedAt: String
)

data class OnboardingCustomerPayload(
    @SerializedName("full_name") val fullName: String,
    val phone: String,
    val gender: String? = null,
    @SerializedName("date_of_birth") val dateOfBirth: String? = null,
    @SerializedName("identity_document_type") val identityDocumentType: String? = null,
    @SerializedName("identity_document_number") val identityDocumentNumber: String? = null,
    val address: String? = null
)

data class OnboardingBusinessPayload(
    @SerializedName("business_name") val businessName: String? = null,
    @SerializedName("business_type") val businessType: String,
    @SerializedName("business_location") val businessLocation: String? = null,
    @SerializedName("monthly_revenue_estimate") val monthlyRevenueEstimate: Double? = null,
    @SerializedName("current_takeaway_amount") val currentTakeawayAmount: Double? = null,
    @SerializedName("business_age_months") val businessAgeMonths: Int? = null
)


data class OnboardingLocationRequestPayload(
    @SerializedName("business_latitude") val businessLatitude: Double? = null,
    @SerializedName("business_longitude") val businessLongitude: Double? = null,
    @SerializedName("business_accuracy_m") val businessAccuracyM: Int? = null,
    @SerializedName("home_latitude") val homeLatitude: Double? = null,
    @SerializedName("home_longitude") val homeLongitude: Double? = null,
    @SerializedName("home_accuracy_m") val homeAccuracyM: Int? = null
)

data class OnboardingLocationPayload(
    @SerializedName("business_latitude") val businessLatitude: Double? = null,
    @SerializedName("business_longitude") val businessLongitude: Double? = null,
    @SerializedName("business_accuracy_m") val businessAccuracyM: Double? = null,
    @SerializedName("home_latitude") val homeLatitude: Double? = null,
    @SerializedName("home_longitude") val homeLongitude: Double? = null,
    @SerializedName("home_accuracy_m") val homeAccuracyM: Double? = null
)

data class OnboardingGuarantorPayload(
    @SerializedName("client_uuid") val clientUuid: String,
    @SerializedName("guarantor_position") val guarantorPosition: Int,
    @SerializedName("full_name") val fullName: String,
    val phone: String,
    val relationship: String? = null,
    val address: String? = null,
    @SerializedName("identity_document_type") val identityType: String? = null,
    @SerializedName("identity_document_number") val identityNumber: String? = null,
    @SerializedName("home_latitude") val homeLatitude: Double? = null,
    @SerializedName("home_longitude") val homeLongitude: Double? = null,
    @SerializedName("home_accuracy_m") val homeAccuracyM: Int? = null,
    @SerializedName("workplace_or_business_name") val workplaceName: String? = null,
    @SerializedName("workplace_or_business_type") val workplaceType: String? = null,
    @SerializedName("workplace_or_business_address") val workplaceAddress: String? = null,
    @SerializedName("workplace_latitude") val workplaceLatitude: Double? = null,
    @SerializedName("workplace_longitude") val workplaceLongitude: Double? = null,
    @SerializedName("workplace_accuracy_m") val workplaceAccuracyM: Int? = null,
    @SerializedName("collateral_description") val collateralDescription: String? = null,
    @SerializedName("collateral_estimated_value") val collateralValue: Double? = null,
    val notes: String? = null
)

data class CustomerOnboardingDecisionRequest(
    @SerializedName("decision_notes") val decisionNotes: String? = null,
    @SerializedName("approved_customer_status") val approvedCustomerStatus: String = "active"
)

data class CustomerOnboardingDto(
    val id: Int? = null,
    val status: String? = null,
    @SerializedName("client_uuid") val clientUuid: String? = null,
    @SerializedName("customer_id") val customerId: Int? = null,
    @SerializedName("branch_id") val branchId: Int? = null,
    @SerializedName("region_id") val regionId: Int? = null,
    @SerializedName("officer_id") val officerId: Int? = null,
    val customer: OnboardingCustomerSnapshot? = null,
    val business: OnboardingBusinessSnapshot? = null,
    val location: OnboardingLocationPayload? = null,
    @SerializedName("customer_name") val customerName: String? = null,
    @SerializedName("full_name") val fullName: String? = null,
    val phone: String? = null,
    @SerializedName("business_name") val businessName: String? = null,
    @SerializedName("business_type") val businessType: String? = null,
    @SerializedName("business_location") val businessLocation: String? = null,
    @SerializedName("monthly_revenue_estimate") val monthlyRevenueEstimate: Double? = null,
    @SerializedName("current_takeaway_amount") val currentTakeawayAmount: Double? = null,
    @SerializedName("business_age_months") val businessAgeMonths: Int? = null,
    @SerializedName("home_latitude") val homeLatitude: Double? = null,
    @SerializedName("home_longitude") val homeLongitude: Double? = null,
    @SerializedName("home_accuracy_m") val homeAccuracyM: Double? = null,
    @SerializedName("business_latitude") val businessLatitude: Double? = null,
    @SerializedName("business_longitude") val businessLongitude: Double? = null,
    @SerializedName("business_accuracy_m") val businessAccuracyM: Double? = null,
    val evidences: List<OnboardingEvidenceDto> = emptyList(),
    val guarantors: List<OnboardingGuarantorDto> = emptyList(),
    @SerializedName("gps_verifications") val gpsVerifications: List<GpsVerificationDto> = emptyList(),
    @SerializedName("evidences_count") val evidencesCount: Int? = null,
    @SerializedName("gps_verifications_count") val gpsVerificationsCount: Int? = null,
    @SerializedName("guarantors_count") val guarantorsCount: Int? = null,
    @SerializedName("identity_document_type") val identityDocumentType: String? = null,
    @SerializedName("identity_document_number") val identityDocumentNumber: String? = null
) {
    fun displayName(): String = customer?.fullName ?: customerName ?: fullName ?: "Draft customer"
    fun displayPhone(): String = customer?.phone ?: phone ?: "Phone not captured"
    fun displayBusinessType(): String = business?.businessType ?: businessType ?: "draft"
    fun displayBusinessName(): String {
        return business?.businessName
            ?: businessName
            ?: displayBusinessType().replaceFirstChar { it.titlecase() }
    }

    fun resolvedLocation(): OnboardingLocationPayload {
        return location ?: OnboardingLocationPayload(
            businessLatitude = businessLatitude,
            businessLongitude = businessLongitude,
            businessAccuracyM = businessAccuracyM,
            homeLatitude = homeLatitude,
            homeLongitude = homeLongitude,
            homeAccuracyM = homeAccuracyM
        )
    }
}

data class OnboardingCustomerSnapshot(
    @SerializedName("full_name") val fullName: String? = null,
    val phone: String? = null,
    val gender: String? = null,
    @SerializedName("date_of_birth") val dateOfBirth: String? = null,
    val address: String? = null,
    @SerializedName("identity_document_type") val identityDocumentType: String? = null,
    @SerializedName("identity_document_number") val identityDocumentNumber: String? = null
)

data class OnboardingBusinessSnapshot(
    @SerializedName("business_name") val businessName: String? = null,
    @SerializedName("business_type") val businessType: String? = null,
    @SerializedName("business_location") val businessLocation: String? = null,
    @SerializedName("monthly_revenue_estimate") val monthlyRevenueEstimate: Double? = null,
    @SerializedName("current_takeaway_amount") val currentTakeawayAmount: Double? = null,
    @SerializedName("business_age_months") val businessAgeMonths: Int? = null
)

data class OnboardingGuarantorDto(
    val id: Int? = null,
    @SerializedName("client_uuid") val clientUuid: String? = null,
    @SerializedName("guarantor_position") val guarantorPosition: Int? = null,
    @SerializedName("full_name") val fullName: String? = null,
    val phone: String? = null,
    val relationship: String? = null,
    val address: String? = null,
    @SerializedName("identity_document_type") val identityType: String? = null,
    @SerializedName("identity_document_number") val identityNumber: String? = null,
    @SerializedName("home_latitude") val homeLatitude: Double? = null,
    @SerializedName("home_longitude") val homeLongitude: Double? = null,
    @SerializedName("home_accuracy_m") val homeAccuracyM: Double? = null,
    @SerializedName("workplace_or_business_name") val workplaceName: String? = null,
    @SerializedName("workplace_or_business_type") val workplaceType: String? = null,
    @SerializedName("workplace_or_business_address") val workplaceAddress: String? = null,
    @SerializedName("workplace_latitude") val workplaceLatitude: Double? = null,
    @SerializedName("workplace_longitude") val workplaceLongitude: Double? = null,
    @SerializedName("workplace_accuracy_m") val workplaceAccuracyM: Double? = null,
    @SerializedName("collateral_description") val collateralDescription: String? = null,
    @SerializedName("collateral_estimated_value") val collateralValue: Double? = null,
    val notes: String? = null,
    val evidences: List<OnboardingEvidenceDto> = emptyList(),
    @SerializedName("gps_verifications") val gpsVerifications: List<GpsVerificationDto> = emptyList()
)

data class OnboardingEvidenceDto(
    val id: Int? = null,
    @SerializedName("evidence_type") val evidenceType: String? = null,
    @SerializedName(value = "file_url", alternate = ["url", "download_url", "path", "file_path"]) val fileUrl: String? = null,
    @SerializedName("client_uuid") val clientUuid: String? = null
)

data class GpsVerificationRequest(
    @SerializedName("client_uuid") val clientUuid: String,
    @SerializedName("customer_onboarding_guarantor_id") val customerOnboardingGuarantorId: Int? = null,
    @SerializedName("verification_type") val verificationType: String,
    val latitude: Double,
    val longitude: Double,
    @SerializedName("accuracy_m") val accuracyM: Int? = null,
    @SerializedName("captured_at") val capturedAt: String,
    @SerializedName("verification_status") val verificationStatus: String = "verified",
    val notes: String? = null
)

data class GpsVerificationDto(
    val id: Int? = null,
    @SerializedName("verification_type") val verificationType: String? = null,
    @SerializedName("customer_onboarding_guarantor_id") val customerOnboardingGuarantorId: Int? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    @SerializedName("accuracy_m") val accuracyM: Double? = null,
    @SerializedName("verification_status") val verificationStatus: String? = null
)

// ---------- Loans ----------

data class LoanApplicationRequest(
    @SerializedName("client_uuid") val clientUuid: String,
    @SerializedName("customer_id") val customerId: Int,
    @SerializedName("principal_amount") val principalAmount: Double,
    @SerializedName("interest_amount") val interestAmount: Double? = null,
    @SerializedName("repayment_cycle") val repaymentCycle: String,
    @SerializedName("term_days") val termDays: Int,
    val notes: String? = null
)

data class LoanDecisionRequest(
    val notes: String? = null
)

data class LoanDisbursementRequest(
    val notes: String? = null,
    @SerializedName("salary_due_day") val salaryDueDay: Int? = null
)

data class LoanEligibilityDto(
    @SerializedName("customer_id") val customerId: Int? = null,
    @SerializedName("customer_name") val customerName: String? = null,
    @SerializedName("business_type") val businessType: String? = null,
    @SerializedName("profile_completeness_percent") val profileCompletenessPercent: Double? = null,
    val classification: String? = null,
    @SerializedName("eligible_for_application") val eligibleForApplication: Boolean? = null,
    @SerializedName("loan_readiness") val loanReadiness: String? = null,
    @SerializedName("manager_review_required") val managerReviewRequired: Boolean? = null,
    @SerializedName("block_reason") val blockReason: String? = null,
    @SerializedName("missing_items") val missingItems: List<String> = emptyList()
) {
    fun isBlocked(): Boolean = eligibleForApplication == false || loanReadiness == "block_loan_application"
    fun needsManagerReview(): Boolean = managerReviewRequired == true || loanReadiness == "requires_manager_review"
}

data class LoanDto(
    val id: Int? = null,
    @SerializedName("client_uuid") val clientUuid: String? = null,
    @SerializedName("customer_id") val customerId: Int? = null,
    @SerializedName("customer_name") val customerName: String? = null,
    val customer: CustomerDto? = null,
    @SerializedName("principal_amount") val principalAmount: Double? = null,
    @SerializedName("interest_amount") val interestAmount: Double? = null,
    @SerializedName(value = "total_amount", alternate = ["total_payable", "payable_amount"]) val totalAmount: Double? = null,
    @SerializedName(value = "outstanding_balance", alternate = ["balance", "remaining_balance"]) val outstandingBalance: Double? = null,
    @SerializedName("repayment_cycle") val repaymentCycle: String? = null,
    @SerializedName("term_days") val termDays: Int? = null,
    @SerializedName("salary_due_day") val salaryDueDay: Int? = null,
    val status: String? = null,
    val notes: String? = null,
    @SerializedName(
        value = "rejection_reason",
        alternate = ["rejection_notes", "decision_notes", "review_notes"]
    ) val rejectionReason: String? = null,
    @SerializedName(value = "applied_at", alternate = ["created_at"]) val appliedAt: String? = null,
    @SerializedName("approved_at") val approvedAt: String? = null,
    @SerializedName("disbursed_at") val disbursedAt: String? = null
) {
    fun displayCustomer(): String = customer?.displayName() ?: customerName ?: "Customer #${customerId ?: "-"}"
    fun resolvedTotal(): Double = totalAmount ?: ((principalAmount ?: 0.0) + (interestAmount ?: 0.0))
}

// ---------- Collections / dashboard ----------

data class DueScheduleResponse(
    val data: DueScheduleData? = null,
    val summary: DueScheduleSummary? = null,
    val customers: List<DueCustomerDto>? = null,
    val message: String? = null
) {
    fun resolvedSummary(): DueScheduleSummary = data?.summary ?: summary ?: DueScheduleSummary()
    fun resolvedCustomers(): List<DueCustomerDto> = data?.customers ?: customers ?: emptyList()
}

data class DueScheduleData(
    val summary: DueScheduleSummary? = null,
    val customers: List<DueCustomerDto> = emptyList()
)

data class DueScheduleSummary(
    @SerializedName("today_due_amount") val todayDueAmount: Double? = null,
    @SerializedName("arrears_amount") val arrearsAmount: Double? = null,
    @SerializedName("total_collectable") val totalCollectable: Double? = null,
    @SerializedName("collected_today") val collectedToday: Double? = null,
    @SerializedName("remaining_amount") val remainingAmount: Double? = null,
    @SerializedName("achievement_percent") val achievementPercent: Double? = null,
    @SerializedName("customer_count") val customerCount: Int? = null,
    @SerializedName("installment_count") val installmentCount: Int? = null,
    @SerializedName("refreshed_overdue_count") val refreshedOverdueCount: Int? = null
)

data class DueCustomerDto(
    @SerializedName("customer_id") val customerId: Int? = null,
    @SerializedName("customer_name") val customerName: String? = null,
    val phone: String? = null,
    @SerializedName("business_name") val businessName: String? = null,
    @SerializedName("business_type") val businessType: String? = null,
    @SerializedName("business_location") val businessLocation: String? = null,
    @SerializedName("monthly_revenue_estimate") val monthlyRevenueEstimate: Double? = null,
    @SerializedName("current_takeaway_amount") val currentTakeawayAmount: Double? = null,
    @SerializedName("business_age_months") val businessAgeMonths: Int? = null,
    @SerializedName("customer_status") val customerStatus: String? = null,
    @SerializedName("loan_id") val loanId: Int? = null,
    @SerializedName("loan_status") val loanStatus: String? = null,
    @SerializedName("repayment_cycle") val repaymentCycle: String? = null,
    @SerializedName("salary_due_day") val salaryDueDay: Int? = null,
    @SerializedName("today_due_amount") val todayDueAmount: Double? = null,
    @SerializedName("arrears_amount") val arrearsAmount: Double? = null,
    @SerializedName("total_collectable") val totalCollectable: Double? = null,
    @SerializedName("earliest_due_date") val earliestDueDate: String? = null,
    @SerializedName("installment_count") val installmentCount: Int? = null,
    val gps: DueGpsDto? = null,
    val installments: List<DueInstallmentDto> = emptyList()
)

data class DueGpsDto(
    val latitude: Double? = null,
    val longitude: Double? = null,
    @SerializedName("accuracy_m") val accuracyM: Double? = null
)

data class DueInstallmentDto(
    val id: Int? = null,
    @SerializedName(value = "installment_number", alternate = ["sequence", "number"]) val installmentNumber: Int? = null,
    @SerializedName("due_date") val dueDate: String? = null,
    @SerializedName(value = "amount_due", alternate = ["due_amount", "installment_amount"]) val amountDue: Double? = null,
    @SerializedName(value = "paid_amount", alternate = ["amount_paid"]) val paidAmount: Double? = null,
    @SerializedName(value = "outstanding_amount", alternate = ["remaining_amount", "balance_due"]) val outstandingAmount: Double? = null,
    val status: String? = null
) {
    fun resolvedOutstanding(): Double = outstandingAmount ?: ((amountDue ?: 0.0) - (paidAmount ?: 0.0)).coerceAtLeast(0.0)
}

// ---------- Repayments ----------

data class RepaymentRequest(
    @SerializedName("client_uuid") val clientUuid: String,
    @SerializedName("idempotency_key") val idempotencyKey: String,
    @SerializedName("loan_id") val loanId: Int,
    val amount: Double,
    val method: String = "cash",
    val reference: String? = null,
    @SerializedName("collected_at") val collectedAt: String,
    @SerializedName("sync_status") val syncStatus: String = "synced",
    val notes: String? = null
)

data class RepaymentDto(
    val id: Int? = null,
    @SerializedName("client_uuid") val clientUuid: String? = null,
    @SerializedName("idempotency_key") val idempotencyKey: String? = null,
    @SerializedName("loan_id") val loanId: Int? = null,
    @SerializedName("customer_id") val customerId: Int? = null,
    val amount: Double? = null,
    val method: String? = null,
    val reference: String? = null,
    @SerializedName("collected_at") val collectedAt: String? = null,
    @SerializedName("sync_status") val syncStatus: String? = null,
    val notes: String? = null,
    @SerializedName("receipt_number") val receiptNumber: String? = null,
    @SerializedName("created_at") val createdAt: String? = null
)

data class RepaymentReceiptDto(
    @SerializedName("receipt_number") val receiptNumber: String? = null,
    @SerializedName("verification_code") val verificationCode: String? = null,
    @SerializedName("issued_at") val issuedAt: String? = null,
    val repayment: RepaymentReceiptPaymentDto? = null,
    val customer: RepaymentReceiptCustomerDto? = null,
    val loan: RepaymentReceiptLoanDto? = null,
    val collector: RepaymentReceiptCollectorDto? = null,
    val branch: RepaymentReceiptOrganisationDto? = null,
    val region: RepaymentReceiptOrganisationDto? = null
)

data class RepaymentReceiptPaymentDto(
    val id: Int? = null,
    @SerializedName("client_uuid") val clientUuid: String? = null,
    @SerializedName("amount_paid") val amountPaid: Double? = null,
    val method: String? = null,
    val reference: String? = null,
    @SerializedName("collected_at") val collectedAt: String? = null,
    @SerializedName("sync_status") val syncStatus: String? = null,
    val notes: String? = null
)

data class RepaymentReceiptCustomerDto(
    val id: Int? = null,
    @SerializedName("client_uuid") val clientUuid: String? = null,
    val name: String? = null,
    val phone: String? = null,
    @SerializedName("business_name") val businessName: String? = null,
    @SerializedName("business_type") val businessType: String? = null,
    val status: String? = null
)

data class RepaymentReceiptLoanDto(
    val id: Int? = null,
    @SerializedName("client_uuid") val clientUuid: String? = null,
    @SerializedName("principal_amount") val principalAmount: Double? = null,
    @SerializedName("interest_amount") val interestAmount: Double? = null,
    @SerializedName("total_payable") val totalPayable: Double? = null,
    @SerializedName("total_paid_to_date") val totalPaidToDate: Double? = null,
    @SerializedName("outstanding_balance") val outstandingBalance: Double? = null,
    @SerializedName("repayment_cycle") val repaymentCycle: String? = null,
    val status: String? = null
)

data class RepaymentReceiptCollectorDto(
    val id: Int? = null,
    val name: String? = null,
    val phone: String? = null,
    val role: String? = null
)

data class RepaymentReceiptOrganisationDto(
    val id: Int? = null,
    val name: String? = null,
    val code: String? = null
)

// ---------- Officer targets ----------

data class OfficerTargetDto(
    val id: Int? = null,
    @SerializedName("target_type") val targetType: String? = null,
    @SerializedName("target_value") val targetValue: Double? = null,
    val unit: String? = null,
    val status: String? = null,
    val achievement: TargetAchievementDto? = null,
    @SerializedName("actual_value") val actualValue: Double? = null,
    @SerializedName("achievement_percent") val achievementPercent: Double? = null,
    val direction: String? = null,
    val details: TargetAchievementDetails? = null
) {
    fun resolvedActual(): Double = achievement?.actualValue ?: actualValue ?: details?.outsideSumsPercent ?: 0.0
    fun resolvedAchievementPercent(): Double = achievement?.achievementPercent ?: achievementPercent ?: 0.0
    fun resolvedDirection(): String? = achievement?.direction ?: direction
    fun resolvedDetails(): TargetAchievementDetails? = achievement?.details ?: details
}

data class TargetAchievementDto(
    @SerializedName("actual_value") val actualValue: Double? = null,
    @SerializedName("achievement_percent") val achievementPercent: Double? = null,
    val status: String? = null,
    val direction: String? = null,
    val details: TargetAchievementDetails? = null
)

data class TargetAchievementDetails(
    @SerializedName("outside_sums_amount") val outsideSumsAmount: Double? = null,
    @SerializedName("active_portfolio_amount") val activePortfolioAmount: Double? = null,
    @SerializedName("outside_sums_percent") val outsideSumsPercent: Double? = null,
    @SerializedName("target_outside_sums_percent") val targetOutsideSumsPercent: Double? = null,
    @SerializedName("target_met") val targetMet: Boolean? = null
)

// ---------- Flexible Laravel response parsing ----------

private val creditOpsGson = Gson()

fun parseCustomersPayload(payload: JsonElement?): List<CustomerDto> {
    return payload.extractLaravelDataItems().mapNotNull { item ->
        runCatching { creditOpsGson.fromJson(item, CustomerDto::class.java) }.getOrNull()
    }
}

fun parseCustomerPayload(payload: JsonElement?): CustomerDto? {
    val item = payload.extractLaravelDataObject() ?: return null
    val customer = runCatching { creditOpsGson.fromJson(item, CustomerDto::class.java) }.getOrNull() ?: return null
    if (!item.isJsonObject) return customer

    val root = item.asJsonObject
    val businessSources = mutableListOf(root)
    root.objectValue("business")?.let { businessSources.add(it) }
    for (key in listOf("onboarding", "customer_onboarding", "latest_onboarding", "source_onboarding")) {
        val onboarding = root.objectValue(key) ?: continue
        businessSources.add(onboarding)
        onboarding.objectValue("business")?.let { businessSources.add(it) }
    }

    return customer.copy(
        businessName = customer.businessName
            ?: businessSources.firstString("business_name", "workplace_name", "workplace_or_business_name"),
        businessType = customer.businessType
            ?: businessSources.firstString("business_type", "workplace_type", "workplace_or_business_type"),
        monthlyRevenueEstimate = customer.monthlyRevenueEstimate
            ?: businessSources.firstDouble(
                "monthly_revenue_estimate",
                "monthly_revenue",
                "monthly_income_estimate",
                "monthly_income"
            ),
        currentTakeawayAmount = customer.currentTakeawayAmount
            ?: businessSources.firstDouble(
                "current_takeaway_amount",
                "current_take_home_amount",
                "take_home_amount",
                "takeaway_amount",
                "net_salary",
                "net_monthly_income"
            ),
        businessAgeMonths = customer.businessAgeMonths
            ?: businessSources.firstInt("business_age_months", "business_age")
    )
}

private fun com.google.gson.JsonObject.objectValue(name: String): com.google.gson.JsonObject? {
    val value = get(name) ?: return null
    return value.takeIf { it.isJsonObject }?.asJsonObject
}

private fun List<com.google.gson.JsonObject>.firstString(vararg keys: String): String? {
    for (source in this) {
        for (key in keys) {
            val value = source.get(key) ?: continue
            if (value.isJsonNull || !value.isJsonPrimitive) continue
            val text = runCatching { value.asString.trim() }.getOrNull().orEmpty()
            if (text.isNotEmpty()) return text
        }
    }
    return null
}

private fun List<com.google.gson.JsonObject>.firstDouble(vararg keys: String): Double? {
    for (source in this) {
        for (key in keys) {
            val value = source.get(key) ?: continue
            if (value.isJsonNull || !value.isJsonPrimitive) continue
            runCatching { value.asDouble }.getOrNull()?.let { return it }
            runCatching { value.asString.replace(",", "").trim().toDouble() }.getOrNull()?.let { return it }
        }
    }
    return null
}

private fun List<com.google.gson.JsonObject>.firstInt(vararg keys: String): Int? {
    for (source in this) {
        for (key in keys) {
            val value = source.get(key) ?: continue
            if (value.isJsonNull || !value.isJsonPrimitive) continue
            runCatching { value.asInt }.getOrNull()?.let { return it }
            runCatching { value.asString.trim().toInt() }.getOrNull()?.let { return it }
        }
    }
    return null
}

fun parseLoansPayload(payload: JsonElement?): List<LoanDto> {
    return payload.extractLaravelDataItems().mapNotNull { item ->
        runCatching { creditOpsGson.fromJson(item, LoanDto::class.java) }.getOrNull()
    }
}

fun parseOfficerTargetsPayload(payload: JsonElement?): List<OfficerTargetDto> {
    return payload.extractLaravelDataItems().mapNotNull { item ->
        runCatching { creditOpsGson.fromJson(item, OfficerTargetDto::class.java) }.getOrNull()
    }
}

fun parseOnboardingDraftsPayload(payload: JsonElement?): List<CustomerOnboardingDto> {
    return payload.extractLaravelDataItems().mapNotNull { item ->
        runCatching { creditOpsGson.fromJson(item, CustomerOnboardingDto::class.java) }.getOrNull()
    }
}

private fun JsonElement?.extractLaravelDataObject(): JsonElement? {
    if (this == null || !isJsonObject) return null

    val root = asJsonObject
    val data = root.get("data")
    if (data == null) return this
    if (!data.isJsonObject) return null

    val nested = data.asJsonObject.get("data")
    return if (nested != null && nested.isJsonObject) nested else data
}

private fun JsonElement?.extractLaravelDataItems(): List<JsonElement> {
    if (this == null || !isJsonObject) return emptyList()

    val data = asJsonObject.get("data") ?: return emptyList()

    if (data.isJsonArray) {
        return data.asJsonArray.map { it }
    }

    if (data.isJsonObject) {
        val nestedData = data.asJsonObject.get("data")
        if (nestedData != null && nestedData.isJsonArray) {
            return nestedData.asJsonArray.map { it }
        }
    }

    return emptyList()
}


fun hasMoreLaravelPages(payload: JsonElement?): Boolean {
    if (payload == null || !payload.isJsonObject) return false
    val data = payload.asJsonObject.get("data")
    if (data != null && data.isJsonObject) {
        val obj = data.asJsonObject
        val current = obj.get("current_page")?.asInt ?: obj.get("currentPage")?.asInt
        val last = obj.get("last_page")?.asInt ?: obj.get("lastPage")?.asInt
        if (current != null && last != null) return current < last
        val next = obj.get("next_page_url")
        if (next != null && !next.isJsonNull) return true
    }
    return false
}

