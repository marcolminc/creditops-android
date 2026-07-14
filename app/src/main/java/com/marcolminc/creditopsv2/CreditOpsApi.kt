package com.marcolminc.creditopsv2

import com.google.gson.JsonElement
import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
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

    @GET("customers")
    suspend fun customers(
        @Header("Authorization") authorization: String,
        @Query("per_page") perPage: Int = 30,
        @Query("page") page: Int = 1,
        @Query("search") search: String? = null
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

    @GET("collections/due-schedule")
    suspend fun dueSchedule(
        @Header("Authorization") authorization: String,
        @Query("as_of") asOf: String? = null,
        @Query("repayment_cycle") repaymentCycle: String? = null
    ): Response<DueScheduleResponse>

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
        @Query("search") search: String? = null
    ): Response<JsonElement>

    @GET("system/support/audit-events")
    suspend fun supportAuditEvents(
        @Header("Authorization") authorization: String,
        @Query("per_page") perPage: Int = 10,
        @Query("page") page: Int = 1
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
