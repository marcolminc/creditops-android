package com.marcolminc.creditopsv2

import com.google.gson.JsonElement
import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.HTTP
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query

interface CreditOpsApi {
    @POST("auth/login")
    suspend fun login(@Body request: LoginRequest): Response<AuthResponse>

    @POST("auth/change-pin")
    suspend fun changeOwnPin(
        @Header("Authorization") authorization: String,
        @Body request: ChangePinRequest
    ): Response<JsonElement>

    @POST("auth/security-questions/setup")
    suspend fun setupSecurityQuestions(
        @Header("Authorization") authorization: String,
        @Body request: SecurityQuestionsSetupRequest
    ): Response<JsonElement>

    @POST("auth/forgot-pin/start")
    suspend fun startForgotPin(
        @Body request: ForgotPinStartRequest
    ): Response<JsonElement>

    @POST("auth/forgot-pin/verify")
    suspend fun verifyForgotPin(
        @Body request: ForgotPinVerifyRequest
    ): Response<JsonElement>

    @POST("auth/forgot-pin/reset")
    suspend fun resetForgotPin(
        @Body request: ForgotPinResetRequest
    ): Response<JsonElement>

    @GET("customers")
    suspend fun customers(
        @Header("Authorization") authorization: String,
        @Query("per_page") perPage: Int = 30,
        @Query("page") page: Int = 1,
        @Query("search") search: String? = null,
        @Query("status") status: String? = null
    ): Response<JsonElement>

    @GET("customers/{customer}")
    suspend fun customer(
        @Header("Authorization") authorization: String,
        @Path("customer") customerId: Int
    ): Response<JsonElement>

    @GET("customer-onboardings")
    suspend fun customerOnboardings(
        @Header("Authorization") authorization: String,
        @Query("status") status: String? = null,
        @Query("business_type") businessType: String? = null,
        @Query("per_page") perPage: Int = 30,
        @Query("page") page: Int = 1
    ): Response<JsonElement>

    @GET("customer-onboardings/{customerOnboarding}")
    suspend fun customerOnboarding(
        @Header("Authorization") authorization: String,
        @Path("customerOnboarding") onboardingId: Int
    ): Response<ApiDataResponse<CustomerOnboardingDto>>

    @POST("customer-onboardings")
    suspend fun createCustomerOnboarding(
        @Header("Authorization") authorization: String,
        @Body request: CustomerOnboardingDraftRequest
    ): Response<ApiDataResponse<CustomerOnboardingDto>>

    @POST("customer-onboardings/{customerOnboarding}/submit")
    suspend fun submitCustomerOnboarding(
        @Header("Authorization") authorization: String,
        @Path("customerOnboarding") onboardingId: Int
    ): Response<ApiDataResponse<CustomerOnboardingDto>>

    @POST("customer-onboardings/{customerOnboarding}/approve")
    suspend fun approveCustomerOnboarding(
        @Header("Authorization") authorization: String,
        @Path("customerOnboarding") onboardingId: Int,
        @Body request: CustomerOnboardingDecisionRequest
    ): Response<JsonElement>

    @Multipart
    @POST("customer-onboardings/{customerOnboarding}/evidences")
    suspend fun uploadCustomerOnboardingEvidence(
        @Header("Authorization") authorization: String,
        @Path("customerOnboarding") onboardingId: Int,
        @Part file: MultipartBody.Part,
        @Part("evidence_type") evidenceType: RequestBody,
        @Part("client_uuid") clientUuid: RequestBody,
        @Part("captured_at") capturedAt: RequestBody,
        @Part("latitude") latitude: RequestBody? = null,
        @Part("longitude") longitude: RequestBody? = null,
        @Part("accuracy_m") accuracyM: RequestBody? = null,
        @Part("notes") notes: RequestBody? = null
    ): Response<ApiDataResponse<OnboardingEvidenceDto>>

    @GET("customer-onboardings/{customerOnboarding}/guarantors")
    suspend fun customerGuarantors(
        @Header("Authorization") authorization: String,
        @Path("customerOnboarding") onboardingId: Int
    ): Response<ApiListResponse<OnboardingGuarantorDto>>

    @POST("customer-onboardings/{customerOnboarding}/guarantors")
    suspend fun createGuarantor(
        @Header("Authorization") authorization: String,
        @Path("customerOnboarding") onboardingId: Int,
        @Body request: OnboardingGuarantorPayload
    ): Response<ApiDataResponse<OnboardingGuarantorDto>>

    @Multipart
    @POST("customer-onboardings/{customerOnboarding}/guarantors/{guarantor}/evidences")
    suspend fun uploadGuarantorEvidence(
        @Header("Authorization") authorization: String,
        @Path("customerOnboarding") onboardingId: Int,
        @Path("guarantor") guarantorId: Int,
        @Part file: MultipartBody.Part,
        @Part("evidence_type") evidenceType: RequestBody,
        @Part("client_uuid") clientUuid: RequestBody,
        @Part("captured_at") capturedAt: RequestBody,
        @Part("latitude") latitude: RequestBody? = null,
        @Part("longitude") longitude: RequestBody? = null,
        @Part("accuracy_m") accuracyM: RequestBody? = null,
        @Part("notes") notes: RequestBody? = null
    ): Response<ApiDataResponse<OnboardingEvidenceDto>>

    @POST("customer-onboardings/{customerOnboarding}/gps-verifications")
    suspend fun createGpsVerification(
        @Header("Authorization") authorization: String,
        @Path("customerOnboarding") onboardingId: Int,
        @Body request: GpsVerificationRequest
    ): Response<ApiDataResponse<GpsVerificationDto>>

    @GET("loans")
    suspend fun loans(
        @Header("Authorization") authorization: String,
        @Query("status") status: String? = null,
        @Query("customer_id") customerId: Int? = null,
        @Query("repayment_cycle") repaymentCycle: String? = null,
        @Query("search") search: String? = null,
        @Query("per_page") perPage: Int = 30,
        @Query("page") page: Int = 1
    ): Response<JsonElement>

    @POST("customers/{customer}/loan-eligibility-check")
    suspend fun customerLoanEligibility(
        @Header("Authorization") authorization: String,
        @Path("customer") customerId: Int
    ): Response<ApiDataResponse<LoanEligibilityDto>>

    @POST("loans")
    suspend fun createLoan(
        @Header("Authorization") authorization: String,
        @Body request: LoanApplicationRequest
    ): Response<ApiDataResponse<LoanDto>>

    @GET("loans/{loan}")
    suspend fun loan(
        @Header("Authorization") authorization: String,
        @Path("loan") loanId: Int
    ): Response<ApiDataResponse<LoanDto>>

    @POST("loans/{loan}/approve")
    suspend fun approveLoan(
        @Header("Authorization") authorization: String,
        @Path("loan") loanId: Int,
        @Body request: LoanDecisionRequest
    ): Response<ApiDataResponse<LoanDto>>

    @POST("loans/{loan}/reject")
    suspend fun rejectLoan(
        @Header("Authorization") authorization: String,
        @Path("loan") loanId: Int,
        @Body request: LoanDecisionRequest
    ): Response<ApiDataResponse<LoanDto>>

    @POST("loans/{loan}/disburse")
    suspend fun disburseLoan(
        @Header("Authorization") authorization: String,
        @Path("loan") loanId: Int,
        @Body request: LoanDisbursementRequest
    ): Response<ApiDataResponse<LoanDto>>

    @GET("collections/due-schedule")
    suspend fun dueSchedule(
        @Header("Authorization") authorization: String,
        @Query("as_of") asOf: String? = null,
        @Query("repayment_cycle") repaymentCycle: String? = null
    ): Response<DueScheduleResponse>


    @POST("repayments")
    suspend fun createRepayment(
        @Header("Authorization") authorization: String,
        @Body request: RepaymentRequest
    ): Response<ApiDataResponse<RepaymentDto>>

    @GET("repayments/{repayment}/receipt")
    suspend fun repaymentReceipt(
        @Header("Authorization") authorization: String,
        @Path("repayment") repaymentId: Int
    ): Response<ApiDataResponse<RepaymentReceiptDto>>

    @GET("dashboard/overview")
    suspend fun dashboardOverview(
        @Header("Authorization") authorization: String
    ): Response<JsonElement>

    @GET("dashboard/branch-performance")
    suspend fun dashboardBranchPerformance(
        @Header("Authorization") authorization: String,
        @Query("per_page") perPage: Int = 1,
        @Query("page") page: Int = 1
    ): Response<JsonElement>

    @GET("targets/my-current")
    suspend fun myCurrentTargets(
        @Header("Authorization") authorization: String
    ): Response<JsonElement>

    @GET("branches")
    suspend fun branches(
        @Header("Authorization") authorization: String,
        @Query("per_page") perPage: Int = 100,
        @Query("page") page: Int = 1
    ): Response<JsonElement>

    @GET("regions")
    suspend fun regions(
        @Header("Authorization") authorization: String,
        @Query("per_page") perPage: Int = 100,
        @Query("page") page: Int = 1
    ): Response<JsonElement>

    @POST("regions")
    suspend fun createRegion(
        @Header("Authorization") authorization: String,
        @Body request: CreateRegionRequest
    ): Response<JsonElement>

    @PATCH("regions/{region}")
    suspend fun updateRegion(
        @Header("Authorization") authorization: String,
        @Path("region") regionId: Int,
        @Body request: CreateRegionRequest
    ): Response<JsonElement>

    @POST("regions/{region}/activate")
    suspend fun activateRegion(
        @Header("Authorization") authorization: String,
        @Path("region") regionId: Int
    ): Response<JsonElement>

    @POST("regions/{region}/deactivate")
    suspend fun deactivateRegion(
        @Header("Authorization") authorization: String,
        @Path("region") regionId: Int
    ): Response<JsonElement>

    @POST("branches")
    suspend fun createBranch(
        @Header("Authorization") authorization: String,
        @Body request: CreateBranchRequest
    ): Response<JsonElement>

    @PATCH("branches/{branch}")
    suspend fun updateBranch(
        @Header("Authorization") authorization: String,
        @Path("branch") branchId: Int,
        @Body request: CreateBranchRequest
    ): Response<JsonElement>

    @POST("branches/{branch}/activate")
    suspend fun activateBranch(
        @Header("Authorization") authorization: String,
        @Path("branch") branchId: Int
    ): Response<JsonElement>

    @POST("branches/{branch}/deactivate")
    suspend fun deactivateBranch(
        @Header("Authorization") authorization: String,
        @Path("branch") branchId: Int
    ): Response<JsonElement>

    @GET("system/support/overview")
    suspend fun supportOverview(
        @Header("Authorization") authorization: String
    ): Response<JsonElement>

    @GET("system/support/users")
    suspend fun supportUsers(
        @Header("Authorization") authorization: String,
        @Query("per_page") perPage: Int = 15,
        @Query("page") page: Int = 1,
        @Query("search") search: String? = null,
        @Query("role") role: String? = null,
        @Query("status") status: String? = null,
        @Query("branch_id") branchId: Int? = null,
        @Query("region_id") regionId: Int? = null,
        @Query("must_change_pin") mustChangePin: Boolean? = null,
        @Query("disabled") disabled: Boolean? = null
    ): Response<JsonElement>

    @GET("users/{user}")
    suspend fun staffUser(
        @Header("Authorization") authorization: String,
        @Path("user") userId: Int
    ): Response<ApiDataResponse<User>>

    @POST("users")
    suspend fun createStaffUser(
        @Header("Authorization") authorization: String,
        @Body request: CreateStaffUserRequest
    ): Response<ApiDataResponse<User>>

    @POST("users/{user}/reset-pin")
    suspend fun resetStaffUserPin(
        @Header("Authorization") authorization: String,
        @Path("user") userId: Int,
        @Body request: ResetUserPinRequest
    ): Response<ApiDataResponse<User>>

    @POST("users/{user}/force-logout")
    suspend fun forceLogoutStaffUser(
        @Header("Authorization") authorization: String,
        @Path("user") userId: Int,
        @Body request: ForceLogoutUserRequest
    ): Response<ApiDataResponse<User>>

    @GET("system/support/devices")
    suspend fun supportDevices(
        @Header("Authorization") authorization: String,
        @Query("per_page") perPage: Int = 15,
        @Query("page") page: Int = 1,
        @Query("search") search: String? = null,
        @Query("status") status: String? = null,
        @Query("platform") platform: String? = null,
        @Query("user_id") userId: Int? = null,
        @Query("stale_days") staleDays: Int? = null
    ): Response<JsonElement>

    @POST("devices/register")
    suspend fun registerDevice(
        @Header("Authorization") authorization: String,
        @Body request: RegisterDeviceRequest
    ): Response<JsonElement>

    @POST("devices/{userDevice}/disable")
    suspend fun disableDevice(
        @Header("Authorization") authorization: String,
        @Path("userDevice") userDeviceId: Int,
        @Body request: SupportReasonRequest
    ): Response<JsonElement>

    @POST("devices/{userDevice}/reactivate")
    suspend fun reactivateDevice(
        @Header("Authorization") authorization: String,
        @Path("userDevice") userDeviceId: Int,
        @Body request: SupportReasonRequest
    ): Response<JsonElement>

    @POST("devices/{userDevice}/remote-wipe")
    suspend fun remoteWipeDevice(
        @Header("Authorization") authorization: String,
        @Path("userDevice") userDeviceId: Int,
        @Body request: SupportReasonRequest
    ): Response<JsonElement>

    @HTTP(method = "DELETE", path = "devices/{userDevice}", hasBody = true)
    suspend fun deleteDevice(
        @Header("Authorization") authorization: String,
        @Path("userDevice") userDeviceId: Int,
        @Body request: SupportReasonRequest
    ): Response<JsonElement>

    @GET("devices/commands/pending")
    suspend fun pendingDeviceCommands(
        @Header("Authorization") authorization: String,
        @Query("device_id") deviceId: String
    ): Response<JsonElement>

    @POST("devices/commands/{deviceCommand}/acknowledge")
    suspend fun acknowledgeDeviceCommand(
        @Header("Authorization") authorization: String,
        @Path("deviceCommand") deviceCommandId: Int,
        @Body request: DeviceCommandAckRequest
    ): Response<JsonElement>

    @GET("system/support/audit-events")
    suspend fun supportAuditEvents(
        @Header("Authorization") authorization: String,
        @Query("per_page") perPage: Int = 10,
        @Query("page") page: Int = 1,
        @Query("event") event: String? = null,
        @Query("actor_user_id") actorUserId: Int? = null,
        @Query("branch_id") branchId: Int? = null,
        @Query("region_id") regionId: Int? = null,
        @Query("auditable_type") auditableType: String? = null,
        @Query("from_date") fromDate: String? = null,
        @Query("to_date") toDate: String? = null
    ): Response<JsonElement>

    @GET("system/support/pin-reset-tickets")
    suspend fun pinResetTickets(
        @Header("Authorization") authorization: String,
        @Query("per_page") perPage: Int = 15,
        @Query("page") page: Int = 1,
        @Query("status") status: String? = null,
        @Query("device_match_status") deviceMatchStatus: String? = null,
        @Query("search") search: String? = null
    ): Response<JsonElement>

    @POST("system/support/pin-reset-tickets/{pinResetRequest}/resolve-reset-pin")
    suspend fun resolvePinResetTicket(
        @Header("Authorization") authorization: String,
        @Path("pinResetRequest") pinResetRequestId: Int,
        @Body request: ResolvePinResetTicketRequest
    ): Response<JsonElement>

    @POST("system/support/pin-reset-tickets/{pinResetRequest}/reject")
    suspend fun rejectPinResetTicket(
        @Header("Authorization") authorization: String,
        @Path("pinResetRequest") pinResetRequestId: Int,
        @Body request: SupportReasonRequest
    ): Response<JsonElement>

    @GET("customers/{customer}/profile-completeness")
    suspend fun customerProfileCompleteness(
        @Header("Authorization") authorization: String,
        @Path("customer") customerId: Int
    ): Response<ApiDataResponse<ProfileCompletenessDto>>

    companion object {
        const val BASE_URL = "https://creditops-api.duckdns.org/api/v1/"
    }
}
