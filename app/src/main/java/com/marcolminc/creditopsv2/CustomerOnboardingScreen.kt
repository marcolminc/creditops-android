package com.marcolminc.creditopsv2

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.MapProperties
import com.google.maps.android.compose.MapUiSettings
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberMarkerState
import com.google.gson.JsonParser
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.Response
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.util.UUID
import kotlin.math.roundToInt

private enum class SectionSaveStatus { Empty, LocalSaved, Synced, SyncFailed }

private enum class OnboardingSection(val label: String) {
    CustomerDetails("Customer"),
    BusinessEmployment("Business"),
    LocationGps("Location"),
    Guarantors("Guarantors"),
    CustomerEvidences("Evidence"),
    GuarantorEvidences("Guarantor Docs"),
    ReviewSubmit("Review")
}

private data class LocationTarget(val type: String, val guarantorPosition: Int? = null)

private data class EvidenceTarget(
    val type: String,
    val label: String,
    val guarantorPosition: Int? = null
) : java.io.Serializable

private data class EvidenceStatus(
    val captured: Boolean = false,
    val uploaded: Boolean = false,
    val label: String = "",
    val error: String? = null,
    val localUri: String? = null
)

private data class RateLimitOverlayState(
    val action: String,
    val retryAfterSeconds: Int
)

private data class GuarantorFormState(
    val id: Int? = null,
    val clientUuid: String = UUID.randomUUID().toString(),
    val fullName: String = "",
    val phone: String = "",
    val relationship: String = "",
    val address: String = "",
    val identityType: String = "nida",
    val identityNumber: String = "",
    val workplaceName: String = "",
    val workplaceType: String = "business",
    val workplaceAddress: String = "",
    val collateralDescription: String = "",
    val collateralValue: String = "",
    val homeLatitude: Double? = null,
    val homeLongitude: Double? = null,
    val homeAccuracyM: Double? = null,
    val workplaceLatitude: Double? = null,
    val workplaceLongitude: Double? = null,
    val workplaceAccuracyM: Double? = null,
    val collateralLatitude: Double? = null,
    val collateralLongitude: Double? = null,
    val collateralAccuracyM: Double? = null
)

class OnboardingDraftLocalStore(context: Context) {
    private val ownerId = SessionManager(context).getUser()?.id
    private val prefs = context.getSharedPreferences(
        ownerId?.let { "creditops_onboarding_drafts_user_$it" } ?: "creditops_onboarding_drafts_signed_out",
        Context.MODE_PRIVATE
    )

    fun get(key: String, field: String): String? = prefs.getString("$key.$field", null)

    fun put(key: String, field: String, value: String?) {
        prefs.edit().putString("$key.$field", value ?: "").apply()
    }

    fun putBool(key: String, field: String, value: Boolean) {
        prefs.edit().putBoolean("$key.$field", value).apply()
    }

    fun getBool(key: String, field: String): Boolean = prefs.getBoolean("$key.$field", false)

    fun candidateKeys(draft: CustomerOnboardingDto?): List<String> {
        return listOfNotNull(draft?.id?.toString(), draft?.clientUuid).distinct()
    }

    fun firstNonBlank(keys: List<String>, field: String): String? {
        return keys.firstNotNullOfOrNull { key -> get(key, field)?.takeIf { it.isNotBlank() } }
    }

    fun displayName(draft: CustomerOnboardingDto): String {
        return firstNonBlank(candidateKeys(draft), "fullName") ?: draft.displayName()
    }

    fun displayPhone(draft: CustomerOnboardingDto): String {
        return firstNonBlank(candidateKeys(draft), "phone") ?: draft.displayPhone()
    }

    fun displayBusinessName(draft: CustomerOnboardingDto): String {
        val businessName = firstNonBlank(candidateKeys(draft), "businessName")
        val businessType = firstNonBlank(candidateKeys(draft), "businessType")
        return businessName ?: draft.business?.businessName ?: draft.businessName ?: businessType?.replaceFirstChar { it.titlecase() } ?: draft.displayBusinessName()
    }

    fun markDraftKey(key: String?) {
        if (key.isNullOrBlank()) return
        val current = prefs.getStringSet("draft_keys", emptySet()).orEmpty().toMutableSet()
        current.add(key)
        prefs.edit().putStringSet("draft_keys", current).apply()
    }

    fun setStatus(keys: Collection<String>, status: String) {
        val editor = prefs.edit()
        keys.filter { it.isNotBlank() }.forEach { key -> editor.putString("$key.status", status) }
        editor.apply()
    }

    private fun removeDraft(key: String) {
        val current = prefs.getStringSet("draft_keys", emptySet()).orEmpty().toMutableSet()
        current.remove(key)
        val editor = prefs.edit().putStringSet("draft_keys", current)
        prefs.all.keys.filter { it.startsWith("$key.") }.forEach(editor::remove)
        editor.apply()
    }

    fun reconcileWithRemote(remoteDrafts: List<CustomerOnboardingDto>) {
        val remoteIds = remoteDrafts.mapNotNull { it.id }.toSet()
        val remoteClientUuids = remoteDrafts.mapNotNull { it.clientUuid }.toSet()
        val keys = prefs.getStringSet("draft_keys", emptySet()).orEmpty().toList()

        keys.forEach { key ->
            val serverId = key.toIntOrNull() ?: get(key, "serverId")?.toIntOrNull()
            val isSynced = serverId != null
            val stillRemote = serverId in remoteIds || key in remoteClientUuids
            if (isSynced && !stillRemote) removeDraft(key)
        }
    }

    fun reconcileWithActiveCustomers(customers: List<CustomerDto>) {
        val activePhones = customers.mapNotNull { it.phone }.toSet()
        val activeIds = customers.mapNotNull { it.id }.toSet()
        val keys = prefs.getStringSet("draft_keys", emptySet()).orEmpty().toList()

        keys.forEach { key ->
            val phone = get(key, "phone")
            val serverId = key.toIntOrNull() ?: get(key, "serverId")?.toIntOrNull()
            if (activePhones.contains(phone) || (serverId != null && activeIds.contains(serverId))) {
                removeDraft(key)
            }
        }
    }

    fun localDrafts(): List<CustomerOnboardingDto> {
        val keys = prefs.getStringSet("draft_keys", emptySet()).orEmpty()
        return keys.mapNotNull { key ->
            val serverIdForLocalKey = get(key, "serverId")?.takeIf { it.isNotBlank() }
            if (key.toIntOrNull() == null && serverIdForLocalKey != null && serverIdForLocalKey in keys) return@mapNotNull null
            val name = get(key, "fullName")?.takeIf { it.isNotBlank() }
            val phone = get(key, "phone")?.takeIf { it.isNotBlank() }
            val businessType = get(key, "businessType")?.takeIf { it.isNotBlank() } ?: "draft"
            val businessName = get(key, "businessName")?.takeIf { it.isNotBlank() }
            if (name == null && phone == null && businessName == null && businessType == "draft") return@mapNotNull null
            CustomerOnboardingDto(
                id = key.toIntOrNull() ?: serverIdForLocalKey?.toIntOrNull(),
                status = get(key, "status")?.takeIf { it.isNotBlank() } ?: "draft",
                clientUuid = if (key.toIntOrNull() == null) key else null,
                fullName = name,
                phone = phone,
                businessName = businessName,
                businessType = businessType,
                monthlyRevenueEstimate = get(key, "monthlyRevenueEstimate")?.toDoubleOrNull(),
                currentTakeawayAmount = get(key, "takeawayAmount")?.toDoubleOrNull(),
                businessAgeMonths = get(key, "businessAgeMonths")?.toIntOrNull(),
                identityDocumentType = get(key, "identityType")?.takeIf { it.isNotBlank() },
                identityDocumentNumber = get(key, "identityNumber")?.takeIf { it.isNotBlank() }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerOnboardingScreen(
    existingDraft: CustomerOnboardingDto? = null,
    onCreated: () -> Unit,
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    val sessionManager = remember { SessionManager(context) }
    val cache = remember { OnboardingDraftLocalStore(context) }
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current

    var savedOnboardingId by rememberSaveable(existingDraft?.id) { mutableStateOf(existingDraft?.id) }
    val clientUuid = rememberSaveable(existingDraft?.id) { existingDraft?.clientUuid ?: UUID.randomUUID().toString() }
    val localKey = remember(existingDraft?.id, clientUuid) { existingDraft?.id?.toString() ?: clientUuid }
    val localLookupKeys = remember(existingDraft?.id, existingDraft?.clientUuid, clientUuid) {
        listOfNotNull(existingDraft?.id?.toString(), existingDraft?.clientUuid, clientUuid).distinct()
    }

    fun cached(field: String, fallback: String?): String {
        return cache.firstNonBlank(localLookupKeys, field) ?: fallback.orEmpty()
    }

    fun cachedDouble(field: String, fallback: Double?): Double? {
        return localLookupKeys.firstNotNullOfOrNull { key -> cache.get(key, field)?.toDoubleOrNull() } ?: fallback
    }

    var currentSection by rememberSaveable(existingDraft?.id) { mutableStateOf(OnboardingSection.CustomerDetails) }
    var businessType by rememberSaveable(localKey) { mutableStateOf(cached("businessType", existingDraft?.business?.businessType ?: existingDraft?.businessType ?: "small").ifBlank { "small" }) }

    fun isBusinessCustomer(): Boolean = businessType == "small" || businessType == "medium"

    fun requiredCustomerEvidenceTypes(): List<EvidenceTarget> {
        val base = mutableListOf(
            EvidenceTarget("customer_photo", "Customer photo"),
            EvidenceTarget("identity_document_front", "ID front"),
            EvidenceTarget("identity_document_back", "ID back"),
            EvidenceTarget("home_photo", "Home photo")
        )
        if (isBusinessCustomer()) {
            base.add(EvidenceTarget("business_photo", "Business photo"))
            base.add(EvidenceTarget("asset_inventory_photo", "Stock / asset photo"))
        } else {
            base.add(EvidenceTarget("salary_slip", "Salary slip"))
        }
        return base
    }

    fun requiredGuarantorEvidenceTargets(position: Int): List<EvidenceTarget> = listOf(
        EvidenceTarget("guarantor_identity_document_front", "Guarantor $position ID front", position),
        EvidenceTarget("guarantor_identity_document_back", "Guarantor $position ID back", position),
        EvidenceTarget("guarantor_home_photo", "Guarantor $position home photo", position),
        EvidenceTarget("guarantor_workplace_photo", "Guarantor $position workplace photo", position),
        EvidenceTarget("guarantor_collateral_photo", "Guarantor $position collateral photo", position)
    )

    var fullName by rememberSaveable(localKey) { mutableStateOf(cached("fullName", existingDraft?.customer?.fullName ?: existingDraft?.fullName)) }
    var phone by rememberSaveable(localKey) { mutableStateOf(cached("phone", existingDraft?.customer?.phone ?: existingDraft?.phone)) }
    var gender by rememberSaveable(localKey) { mutableStateOf(cached("gender", existingDraft?.customer?.gender ?: "female").ifBlank { "female" }) }
    var identityType by rememberSaveable(localKey) { mutableStateOf(cached("identityType", existingDraft?.customer?.identityDocumentType ?: existingDraft?.identityDocumentType ?: "nida").ifBlank { "nida" }) }
    var identityNumber by rememberSaveable(localKey) { mutableStateOf(cached("identityNumber", existingDraft?.customer?.identityDocumentNumber ?: existingDraft?.identityDocumentNumber)) }

    var businessName by rememberSaveable(localKey) { mutableStateOf(cached("businessName", existingDraft?.business?.businessName ?: existingDraft?.businessName)) }
    var monthlyRevenueEstimate by rememberSaveable(localKey) { mutableStateOf(cached("monthlyRevenueEstimate", (existingDraft?.business?.monthlyRevenueEstimate ?: existingDraft?.monthlyRevenueEstimate)?.toLong()?.toString())) }
    var takeawayAmount by rememberSaveable(localKey) { mutableStateOf(cached("takeawayAmount", (existingDraft?.business?.currentTakeawayAmount ?: existingDraft?.currentTakeawayAmount)?.toLong()?.toString())) }
    var businessAgeMonths by rememberSaveable(localKey) { mutableStateOf(cached("businessAgeMonths", (existingDraft?.business?.businessAgeMonths ?: existingDraft?.businessAgeMonths)?.toString())) }


    val draftLocation = remember(existingDraft?.id) { existingDraft?.resolvedLocation() }
    var homeLatitude by rememberSaveable(localKey) { mutableStateOf(cachedDouble("homeLatitude", draftLocation?.homeLatitude)) }
    var homeLongitude by rememberSaveable(localKey) { mutableStateOf(cachedDouble("homeLongitude", draftLocation?.homeLongitude)) }
    var homeAccuracyM by rememberSaveable(localKey) { mutableStateOf(cachedDouble("homeAccuracyM", draftLocation?.homeAccuracyM)) }
    var businessLatitude by rememberSaveable(localKey) { mutableStateOf(cachedDouble("businessLatitude", draftLocation?.businessLatitude)) }
    var businessLongitude by rememberSaveable(localKey) { mutableStateOf(cachedDouble("businessLongitude", draftLocation?.businessLongitude)) }
    var businessAccuracyM by rememberSaveable(localKey) { mutableStateOf(cachedDouble("businessAccuracyM", draftLocation?.businessAccuracyM)) }

    var guarantor1 by remember(localKey) { mutableStateOf(GuarantorFormState()) }
    var guarantor2 by remember(localKey) { mutableStateOf(GuarantorFormState()) }


    val evidenceStatuses = remember(localKey) { mutableStateMapOf<String, EvidenceStatus>() }
    var pendingLocationTarget by remember { mutableStateOf<LocationTarget?>(null) }
    var showLocationServicesOverlay by remember { mutableStateOf(false) }
    var pendingEvidenceTarget by rememberSaveable { mutableStateOf<EvidenceTarget?>(null) }
    var pendingEvidenceUri by rememberSaveable { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var successMessage by remember { mutableStateOf<String?>(null) }
    val sectionErrors = remember(localKey) { mutableStateMapOf<OnboardingSection, String?>() }
    var retryOverlay by remember { mutableStateOf<RateLimitOverlayState?>(null) }
    var retryCountdownSeconds by remember { mutableStateOf(0) }
    val sectionStatuses = remember(localKey) { mutableStateMapOf<OnboardingSection, SectionSaveStatus>() }

    LaunchedEffect(retryOverlay) {
        val overlay = retryOverlay ?: return@LaunchedEffect
        retryCountdownSeconds = overlay.retryAfterSeconds
        while (retryCountdownSeconds > 0) {
            delay(1000)
            retryCountdownSeconds -= 1
        }
    }

    fun digitsOnly(value: String): String = value.filter { it.isDigit() }
    fun numberOrNull(value: String): Double? = value.trim().replace(",", "").takeIf { it.isNotBlank() }?.toDoubleOrNull()
    fun intOrNull(value: String): Int? = value.trim().replace(",", "").takeIf { it.isNotBlank() }?.toIntOrNull()
    fun accuracyMetersForApi(value: Double?): Int? = value?.takeIf { it.isFinite() }?.roundToInt()?.coerceAtLeast(0)
    fun accuracyTextPart(value: Double?): RequestBody? = accuracyMetersForApi(value)?.toString()?.toRequestBody("text/plain".toMediaTypeOrNull())
    fun isValidPhone(value: String): Boolean = digitsOnly(value).length in 9..15
    fun isValidAmount(value: String): Boolean = value.isBlank() || (numberOrNull(value) != null && (numberOrNull(value) ?: 0.0) >= 0.0)
    fun isValidAgeMonths(value: String): Boolean = value.isBlank() || ((intOrNull(value) ?: -1) in 0..1200)
    fun canSyncDraftToServer(): Boolean = fullName.trim().length >= 2 && isValidPhone(phone) && (businessType != "")

    fun showToast(message: String) {
        Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    }

    fun retryAfterSeconds(response: Response<*>): Int {
        val headerSeconds = response.headers()["Retry-After"]?.trim()?.toIntOrNull()
        return (headerSeconds ?: 30).coerceIn(1, 300)
    }

    fun showRateLimit(action: String, response: Response<*>) {
        val seconds = retryAfterSeconds(response)
        retryOverlay = RateLimitOverlayState(action = action, retryAfterSeconds = seconds)
        showToast("Too many requests. Please retry after $seconds seconds.")
    }

    suspend fun <T> apiCallWithOneRetry(action: String, call: suspend () -> Response<T>): Response<T> {
        val first = call()
        if (first.code() != 429) return first
        val waitSeconds = retryAfterSeconds(first)
        showToast("Too many requests while $action. Retrying once...")
        delay(waitSeconds.coerceAtMost(5) * 1000L)
        val second = call()
        if (second.code() == 429) showRateLimit(action, second)
        return second
    }

    fun statusOf(section: OnboardingSection): SectionSaveStatus {
        sectionStatuses[section]?.let { return it }
        val cachedStatus = cache.firstNonBlank(localLookupKeys, "section.${section.name}.status")
        return cachedStatus?.let { runCatching { SectionSaveStatus.valueOf(it) }.getOrNull() } ?: SectionSaveStatus.Empty
    }

    fun setSectionStatus(section: OnboardingSection, status: SectionSaveStatus, message: String? = null) {
        sectionStatuses[section] = status
        sectionErrors[section] = message
        listOfNotNull(localKey, clientUuid, existingDraft?.clientUuid, savedOnboardingId?.toString()).distinct().forEach { key ->
            cache.put(key, "section.${section.name}.status", status.name)
            cache.put(key, "section.${section.name}.error", message)
        }
    }

    fun selectSection(section: OnboardingSection) {
        currentSection = section
        successMessage = null
        errorMessage = null
    }

    fun buildDraftRequest(includeLocation: Boolean): CustomerOnboardingDraftRequest = CustomerOnboardingDraftRequest(
        clientUuid = clientUuid,
        customer = OnboardingCustomerPayload(
            fullName = fullName.trim(),
            phone = digitsOnly(phone),
            gender = gender,
            dateOfBirth = null,
            identityDocumentType = identityType.takeIf { it.isNotBlank() },
            identityDocumentNumber = identityNumber.trim().ifBlank { null },
            address = null
        ),
        business = OnboardingBusinessPayload(
            businessName = if (isBusinessCustomer()) businessName.trim().ifBlank { null } else null,
            businessType = businessType,
            businessLocation = null,
            monthlyRevenueEstimate = if (isBusinessCustomer()) numberOrNull(monthlyRevenueEstimate) else null,
            currentTakeawayAmount = if (businessType == "employment") numberOrNull(takeawayAmount) else null,
            businessAgeMonths = intOrNull(businessAgeMonths)
        ),
        location = OnboardingLocationRequestPayload(
            businessLatitude = if (includeLocation) businessLatitude else null,
            businessLongitude = if (includeLocation) businessLongitude else null,
            businessAccuracyM = null,
            homeLatitude = if (includeLocation) homeLatitude else null,
            homeLongitude = if (includeLocation) homeLongitude else null,
            homeAccuracyM = null
        ),
        lastClientUpdatedAt = OffsetDateTime.now().toString()
    )

    fun sectionValidationErrors(section: OnboardingSection): List<String> {
        val errors = mutableListOf<String>()
        when (section) {
            OnboardingSection.CustomerDetails -> {
                if (fullName.trim().length < 2) errors += "Enter the customer's full name."
                if (!isValidPhone(phone)) errors += "Enter a valid phone number."
                if (identityNumber.isNotBlank() && identityType.isBlank()) errors += "Select the identity document type."
            }
            OnboardingSection.BusinessEmployment -> {
                if (businessType !in setOf("small", "medium", "employment")) errors += "Select customer type."
                if (isBusinessCustomer()) {
                    if (businessName.isBlank()) errors += "Enter the business name."
                    if (monthlyRevenueEstimate.isNotBlank() && !isValidAmount(monthlyRevenueEstimate)) errors += "Monthly revenue estimate must be a valid amount."
                }
                if (businessType == "employment" && takeawayAmount.isNotBlank() && !isValidAmount(takeawayAmount)) errors += "Current takeaway amount must be a valid amount."
                if (!isValidAgeMonths(businessAgeMonths)) errors += "Business / employment age must be between 0 and 1200 months."
            }
            OnboardingSection.Guarantors -> {
                fun checkPartial(position: Int, g: GuarantorFormState) {
                    val hasAny = listOf(g.fullName, g.phone, g.relationship, g.address, g.identityNumber, g.workplaceName, g.workplaceAddress, g.collateralDescription, g.collateralValue).any { it.isNotBlank() }
                    if (!hasAny) return
                    if (g.fullName.trim().length < 2) errors += "Guarantor $position needs a full name."
                    if (!isValidPhone(g.phone)) errors += "Guarantor $position needs a valid phone number."
                    if (g.collateralValue.isNotBlank() && !isValidAmount(g.collateralValue)) errors += "Guarantor $position collateral value must be a valid amount."
                }
                if (isBusinessCustomer()) {
                    checkPartial(1, guarantor1)
                    checkPartial(2, guarantor2)
                }
            }
            else -> Unit
        }
        return errors
    }

    fun evidenceKey(target: EvidenceTarget): String = target.guarantorPosition?.let { "g$it.${target.type}" } ?: target.type

    fun rememberEvidenceState(target: EvidenceTarget, captured: Boolean, uploaded: Boolean, error: String? = null, localUri: String? = null) {
        val key = evidenceKey(target)
        evidenceStatuses[key] = EvidenceStatus(
            captured = captured,
            uploaded = uploaded,
            label = target.label,
            error = error,
            localUri = localUri
        )
        cache.putBool(localKey, "evidence.$key.captured", captured)
        cache.putBool(localKey, "evidence.$key.uploaded", uploaded)
        cache.put(localKey, "evidence.$key.error", error)
        cache.put(localKey, "evidence.$key.uri", localUri)
        savedOnboardingId?.let { id ->
            cache.putBool(id.toString(), "evidence.$key.captured", captured)
            cache.putBool(id.toString(), "evidence.$key.uploaded", uploaded)
            cache.put(id.toString(), "evidence.$key.error", error)
            cache.put(id.toString(), "evidence.$key.uri", localUri)
        }
    }

    fun markEvidenceCaptured(target: EvidenceTarget, localUri: String?) {
        rememberEvidenceState(target, captured = true, uploaded = false, error = null, localUri = localUri)
    }

    fun markEvidenceUploaded(target: EvidenceTarget, error: String? = null, localUri: String? = null) {
        rememberEvidenceState(target, captured = true, uploaded = error == null, error = error, localUri = localUri)
    }

    fun isEvidenceCaptured(type: String, guarantorPosition: Int? = null): Boolean {
        val key = guarantorPosition?.let { "g$it.$type" } ?: type
        val savedIdHasEvidence = savedOnboardingId?.let { cache.getBool(it.toString(), "evidence.$key.captured") || cache.getBool(it.toString(), "evidence.$key") } ?: false
        return evidenceStatuses[key]?.captured == true || cache.getBool(localKey, "evidence.$key.captured") || cache.getBool(localKey, "evidence.$key") || savedIdHasEvidence
    }

    fun isEvidenceUploaded(type: String, guarantorPosition: Int? = null): Boolean {
        val key = guarantorPosition?.let { "g$it.$type" } ?: type
        val savedIdHasEvidence = savedOnboardingId?.let { cache.getBool(it.toString(), "evidence.$key.uploaded") || cache.getBool(it.toString(), "evidence.$key") } ?: false
        return evidenceStatuses[key]?.uploaded == true || cache.getBool(localKey, "evidence.$key.uploaded") || cache.getBool(localKey, "evidence.$key") || savedIdHasEvidence
    }

    fun evidenceStatusFor(target: EvidenceTarget): EvidenceStatus {
        val key = evidenceKey(target)
        val live = evidenceStatuses[key]
        if (live != null) return live
        val uploaded = isEvidenceUploaded(target.type, target.guarantorPosition)
        val captured = uploaded || isEvidenceCaptured(target.type, target.guarantorPosition)
        val localUri = cache.get(localKey, "evidence.$key.uri")?.takeIf { it.isNotBlank() }
        val error = cache.get(localKey, "evidence.$key.error")?.takeIf { it.isNotBlank() }
        return EvidenceStatus(captured = captured, uploaded = uploaded, label = target.label, error = error, localUri = localUri)
    }

    fun cacheCurrentState() {
        val keys = listOfNotNull(
            localKey,
            clientUuid,
            existingDraft?.clientUuid,
            savedOnboardingId?.toString()
        ).distinct()
        keys.forEach { key ->
            cache.markDraftKey(key)
            if (savedOnboardingId != null && key == clientUuid) cache.put(key, "serverId", savedOnboardingId?.toString())
            cache.put(key, "status", cache.get(key, "status")?.takeIf { it.isNotBlank() } ?: existingDraft?.status ?: "draft")
            cache.put(key, "fullName", fullName)
            cache.put(key, "phone", phone)
            cache.put(key, "gender", gender)
            cache.put(key, "identityType", identityType)
            cache.put(key, "identityNumber", identityNumber)
            cache.put(key, "businessType", businessType)
            cache.put(key, "businessName", businessName)
            cache.put(key, "monthlyRevenueEstimate", monthlyRevenueEstimate)
            cache.put(key, "takeawayAmount", takeawayAmount)
            cache.put(key, "businessAgeMonths", businessAgeMonths)
            cache.put(key, "homeLatitude", homeLatitude?.toString())
            cache.put(key, "homeLongitude", homeLongitude?.toString())
            cache.put(key, "homeAccuracyM", homeAccuracyM?.toString())
            cache.put(key, "businessLatitude", businessLatitude?.toString())
            cache.put(key, "businessLongitude", businessLongitude?.toString())
            cache.put(key, "businessAccuracyM", businessAccuracyM?.toString())
            listOf(1 to guarantor1, 2 to guarantor2).forEach { (position, g) ->
                cache.put(key, "g$position.id", g.id?.toString())
                cache.put(key, "g$position.clientUuid", g.clientUuid)
                cache.put(key, "g$position.fullName", g.fullName)
                cache.put(key, "g$position.phone", g.phone)
                cache.put(key, "g$position.relationship", g.relationship)
                cache.put(key, "g$position.address", g.address)
                cache.put(key, "g$position.identityType", g.identityType)
                cache.put(key, "g$position.identityNumber", g.identityNumber)
                cache.put(key, "g$position.workplaceName", g.workplaceName)
                cache.put(key, "g$position.workplaceType", g.workplaceType)
                cache.put(key, "g$position.workplaceAddress", g.workplaceAddress)
                cache.put(key, "g$position.collateralDescription", g.collateralDescription)
                cache.put(key, "g$position.collateralValue", g.collateralValue)
                cache.put(key, "g$position.homeLatitude", g.homeLatitude?.toString())
                cache.put(key, "g$position.homeLongitude", g.homeLongitude?.toString())
                cache.put(key, "g$position.homeAccuracyM", g.homeAccuracyM?.toString())
                cache.put(key, "g$position.workplaceLatitude", g.workplaceLatitude?.toString())
                cache.put(key, "g$position.workplaceLongitude", g.workplaceLongitude?.toString())
                cache.put(key, "g$position.workplaceAccuracyM", g.workplaceAccuracyM?.toString())
                cache.put(key, "g$position.collateralLatitude", g.collateralLatitude?.toString())
                cache.put(key, "g$position.collateralLongitude", g.collateralLongitude?.toString())
                cache.put(key, "g$position.collateralAccuracyM", g.collateralAccuracyM?.toString())
            }
        }
    }

    fun cachedGuarantor(position: Int, dto: OnboardingGuarantorDto? = null): GuarantorFormState {
        val prefix = "g$position"
        fun c(field: String, fallback: String? = null): String {
            return localLookupKeys.firstNotNullOfOrNull { key -> cache.get(key, "$prefix.$field")?.takeIf { it.isNotBlank() } } ?: fallback.orEmpty()
        }
        fun d(field: String, fallback: Double? = null): Double? {
            return localLookupKeys.firstNotNullOfOrNull { key -> cache.get(key, "$prefix.$field")?.toDoubleOrNull() } ?: fallback
        }
        return GuarantorFormState(
            id = localLookupKeys.firstNotNullOfOrNull { key -> cache.get(key, "$prefix.id")?.toIntOrNull() } ?: dto?.id,
            clientUuid = c("clientUuid", dto?.clientUuid ?: UUID.randomUUID().toString()).ifBlank { UUID.randomUUID().toString() },
            fullName = c("fullName", dto?.fullName),
            phone = c("phone", dto?.phone),
            relationship = c("relationship", dto?.relationship),
            address = c("address", dto?.address),
            identityType = c("identityType", dto?.identityType ?: "nida").ifBlank { "nida" },
            identityNumber = c("identityNumber", dto?.identityNumber),
            workplaceName = c("workplaceName", dto?.workplaceName),
            workplaceType = c("workplaceType", dto?.workplaceType ?: "business").ifBlank { "business" },
            workplaceAddress = c("workplaceAddress", dto?.workplaceAddress),
            collateralDescription = c("collateralDescription", dto?.collateralDescription),
            collateralValue = c("collateralValue", dto?.collateralValue?.toLong()?.toString()),
            homeLatitude = d("homeLatitude", dto?.homeLatitude),
            homeLongitude = d("homeLongitude", dto?.homeLongitude),
            homeAccuracyM = d("homeAccuracyM", dto?.homeAccuracyM),
            workplaceLatitude = d("workplaceLatitude", dto?.workplaceLatitude),
            workplaceLongitude = d("workplaceLongitude", dto?.workplaceLongitude),
            workplaceAccuracyM = d("workplaceAccuracyM", dto?.workplaceAccuracyM),
            collateralLatitude = d("collateralLatitude"),
            collateralLongitude = d("collateralLongitude"),
            collateralAccuracyM = d("collateralAccuracyM")
        )
    }

    LaunchedEffect(localKey) {
        guarantor1 = cachedGuarantor(1, existingDraft?.guarantors?.firstOrNull { it.guarantorPosition == 1 })
        guarantor2 = cachedGuarantor(2, existingDraft?.guarantors?.firstOrNull { it.guarantorPosition == 2 })
        existingDraft?.evidences?.forEach { evidence ->
            evidence.evidenceType?.let { type -> evidenceStatuses[type] = EvidenceStatus(captured = true, uploaded = true, label = type.replace('_', ' ')) }
        }
        existingDraft?.id?.let { id ->
            val auth = sessionManager.getAuthHeader() ?: return@let
            runCatching {
                val detailResponse = NetworkClient.api.customerOnboarding(auth, id)
                val detail = detailResponse.body()?.data
                if (detailResponse.isSuccessful && detail != null) {
                    if (fullName.isBlank()) fullName = detail.displayName().takeIf { it != "Draft customer" }.orEmpty()
                    if (phone.isBlank()) phone = detail.displayPhone().takeIf { it != "No phone" }.orEmpty()
                    if (identityNumber.isBlank()) identityNumber = detail.customer?.identityDocumentNumber ?: detail.identityDocumentNumber.orEmpty()
                    if (businessName.isBlank()) businessName = detail.business?.businessName ?: detail.businessName.orEmpty()
                    if (monthlyRevenueEstimate.isBlank()) monthlyRevenueEstimate = (detail.business?.monthlyRevenueEstimate ?: detail.monthlyRevenueEstimate)?.toLong()?.toString().orEmpty()
                    if (takeawayAmount.isBlank()) takeawayAmount = (detail.business?.currentTakeawayAmount ?: detail.currentTakeawayAmount)?.toLong()?.toString().orEmpty()
                    if (businessAgeMonths.isBlank()) businessAgeMonths = (detail.business?.businessAgeMonths ?: detail.businessAgeMonths)?.toString().orEmpty()
                    detail.gpsVerifications.forEach { verification ->
                        when (verification.verificationType) {
                            "customer_home" -> {
                                homeLatitude = homeLatitude ?: verification.latitude
                                homeLongitude = homeLongitude ?: verification.longitude
                                homeAccuracyM = homeAccuracyM ?: verification.accuracyM
                            }
                            "customer_business" -> {
                                businessLatitude = businessLatitude ?: verification.latitude
                                businessLongitude = businessLongitude ?: verification.longitude
                                businessAccuracyM = businessAccuracyM ?: verification.accuracyM
                            }
                        }
                    }
                }
            }
            runCatching {
                val response = NetworkClient.api.customerGuarantors(auth, id)
                if (response.isSuccessful) {
                    val items = response.body()?.data.orEmpty()
                    items.firstOrNull { it.guarantorPosition == 1 }?.let { guarantor1 = cachedGuarantor(1, it) }
                    items.firstOrNull { it.guarantorPosition == 2 }?.let { guarantor2 = cachedGuarantor(2, it) }
                    items.forEach { guarantor ->
                        val position = guarantor.guarantorPosition ?: return@forEach
                        guarantor.evidences.forEach { evidence ->
                            evidence.evidenceType?.let { type ->
                                evidenceStatuses["g$position.$type"] = EvidenceStatus(captured = true, uploaded = true, label = type.replace('_', ' '))
                            }
                        }
                    }
                }
            }
        }
    }

    fun nextSection(): OnboardingSection {
        val sections = OnboardingSection.entries
        val index = sections.indexOf(currentSection)
        return sections.getOrElse(index + 1) { currentSection }
    }

    fun previousSection(): OnboardingSection {
        val sections = OnboardingSection.entries
        val index = sections.indexOf(currentSection)
        return sections.getOrElse(index - 1) { currentSection }
    }

    fun textPart(value: String): RequestBody = value.toRequestBody("text/plain".toMediaTypeOrNull())

    fun safeEvidenceFileName(name: String): String = name.replace(Regex("[^A-Za-z0-9_-]"), "_")

    fun createEvidenceCaptureUri(target: EvidenceTarget): Uri {
        val evidenceDir = File(context.cacheDir, "evidence").apply { mkdirs() }
        val file = File(evidenceDir, "${safeEvidenceFileName(evidenceKey(target))}_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    fun sampledEvidenceBytes(uri: Uri, maxSide: Int = 1600): ByteArray {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while ((bounds.outWidth / sample) > maxSide || (bounds.outHeight / sample) > maxSide) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample.coerceAtLeast(1) }
        val bitmap = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
            ?: throw IllegalStateException("Camera file could not be decoded for upload: $uri")
        var quality = 84
        var bytes: ByteArray
        do {
            val stream = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality, stream)
            bytes = stream.toByteArray()
            quality -= 10
        } while (bytes.size > 4_800_000 && quality >= 54)
        return bytes
    }

    fun uriEvidencePart(uri: Uri, name: String): MultipartBody.Part {
        val bytes = sampledEvidenceBytes(uri)
        val body = bytes.toRequestBody("image/jpeg".toMediaTypeOrNull())
        return MultipartBody.Part.createFormData("file", "${safeEvidenceFileName(name)}.jpg", body)
    }

    fun capturedAtForApi(): String = LocalDateTime.now().withNano(0).toString()

    fun hasPermission(permission: String): Boolean = ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    fun hasLocationPermission(): Boolean = hasPermission(Manifest.permission.ACCESS_FINE_LOCATION) || hasPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
    fun isLocationServiceEnabled(): Boolean {
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val gpsEnabled = runCatching { locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)
        val networkEnabled = runCatching { locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)
        return gpsEnabled || networkEnabled
    }
    fun openLocationSettings() {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
        }.onFailure {
            errorMessage = "Open Location in device Settings, turn it on, then return to continue."
        }
    }

    @SuppressLint("MissingPermission")
    fun captureLocation(target: LocationTarget) {
        if (!hasLocationPermission()) return
        if (!isLocationServiceEnabled()) {
            pendingLocationTarget = target
            showLocationServicesOverlay = true
            return
        }
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
        val latestLocation: Location? = providers.mapNotNull { provider ->
            runCatching { if (locationManager.isProviderEnabled(provider)) locationManager.getLastKnownLocation(provider) else null }.getOrNull()
        }.maxByOrNull { it.time }

        if (latestLocation == null) {
            errorMessage = "Location is not ready yet. Move to an open area, wait a moment, then try again."
            return
        }

        fun applyToGuarantor(g: GuarantorFormState): GuarantorFormState = when (target.type) {
            "guarantor_home" -> g.copy(homeLatitude = latestLocation.latitude, homeLongitude = latestLocation.longitude, homeAccuracyM = latestLocation.accuracy.toDouble())
            "guarantor_workplace" -> g.copy(workplaceLatitude = latestLocation.latitude, workplaceLongitude = latestLocation.longitude, workplaceAccuracyM = latestLocation.accuracy.toDouble())
            "collateral_location" -> g.copy(collateralLatitude = latestLocation.latitude, collateralLongitude = latestLocation.longitude, collateralAccuracyM = latestLocation.accuracy.toDouble())
            else -> g
        }

        when (target.type) {
            "customer_home" -> {
                homeLatitude = latestLocation.latitude
                homeLongitude = latestLocation.longitude
                homeAccuracyM = latestLocation.accuracy.toDouble()
            }
            "customer_business" -> {
                businessLatitude = latestLocation.latitude
                businessLongitude = latestLocation.longitude
                businessAccuracyM = latestLocation.accuracy.toDouble()
            }
            else -> {
                if (target.guarantorPosition == 1) guarantor1 = applyToGuarantor(guarantor1)
                if (target.guarantorPosition == 2) guarantor2 = applyToGuarantor(guarantor2)
            }
        }
        cacheCurrentState()
        errorMessage = null
        successMessage = "Location captured. Save this section to sync it."
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permissions ->
        val granted = permissions.values.any { it }
        val target = pendingLocationTarget
        when {
            !granted -> {
                errorMessage = "Location permission is required for onboarding verification."
                pendingLocationTarget = null
            }
            target == null -> Unit
            !isLocationServiceEnabled() -> showLocationServicesOverlay = true
            else -> {
                captureLocation(target)
                pendingLocationTarget = null
            }
        }
    }

    fun requestLocationCapture(target: LocationTarget) {
        pendingLocationTarget = target
        errorMessage = null
        successMessage = null
        when {
            !isLocationServiceEnabled() -> showLocationServicesOverlay = true
            hasLocationPermission() -> {
                captureLocation(target)
                if (!showLocationServicesOverlay) pendingLocationTarget = null
            }
            else -> locationPermissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
        }
    }

    fun apiErrorDetails(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val root = JsonParser.parseString(raw)
            if (!root.isJsonObject) return@runCatching emptyList<String>()
            val obj = root.asJsonObject
            val lines = mutableListOf<String>()
            val errorsObj = obj.getAsJsonObject("errors")
            if (errorsObj != null) {
                errorsObj.entrySet().forEach { entry ->
                    val field = entry.key
                    val value = entry.value
                    when {
                        value.isJsonArray -> value.asJsonArray.forEach { item ->
                            if (item.isJsonPrimitive) lines += "$field: ${item.asString}"
                        }
                        value.isJsonPrimitive -> lines += "$field: ${value.asString}"
                    }
                }
            } else {
                obj.get("message")?.takeIf { it.isJsonPrimitive }?.asString?.takeIf { it.isNotBlank() }?.let { lines += it }
            }
            lines.distinct()
        }.getOrElse { emptyList() }
    }

    fun friendlyApiError(code: Int, raw: String? = null, action: String = "Request"): String {
        val details = apiErrorDetails(raw)
        return when (code) {
            401 -> "Session expired. Please sign in again."
            403 -> "You don't have permission to perform this action."
            422 -> if (details.isNotEmpty()) details.joinToString("\n") { "• $it" } else "Some information is missing or invalid."
            429 -> "Too many requests. Please wait a moment."
            in 500..599 -> "Server error. Your progress is saved on this device."
            else -> "Connection issue ($code). Please try again."
        }
    }

    fun localFailure(action: String, e: Throwable): String {
        return "$action failed locally. Your progress is saved on this device."
    }

    suspend fun persistDraftAndSection(): Boolean {
        cacheCurrentState()
        var serverSyncHadError = false
        fun registerSyncError(message: String, affectedSection: OnboardingSection = currentSection) {
            serverSyncHadError = true
            errorMessage = message
            sectionErrors[affectedSection] = message
        }

        val authHeader = sessionManager.getAuthHeader()
        if (authHeader == null) {
            return true
        }

        if (!canSyncDraftToServer()) {
            return true
        }

        val request = buildDraftRequest(includeLocation = currentSection == OnboardingSection.LocationGps || currentSection == OnboardingSection.ReviewSubmit)

        val response = apiCallWithOneRetry("saving onboarding draft") {
            NetworkClient.api.createCustomerOnboarding(authHeader, request)
        }
        if (!response.isSuccessful) {
            val rawError = response.errorBody()?.string()
            registerSyncError(friendlyApiError(response.code(), rawError, "Saving onboarding draft"))
            if (response.code() == 401) sessionManager.clear()
            return false
        }
        savedOnboardingId = response.body()?.data?.id ?: savedOnboardingId
        cacheCurrentState()

        val onboardingId = savedOnboardingId ?: return true
        
        var allSubSyncSucceeded = true

        suspend fun saveCustomerGps(type: String, lat: Double?, lon: Double?, acc: Double?): Boolean {
            if (lat != null && lon != null) {
                val r = runCatching {
                    val gpsResponse = NetworkClient.api.createGpsVerification(
                        authHeader,
                        onboardingId,
                        GpsVerificationRequest(
                            clientUuid = UUID.randomUUID().toString(),
                            verificationType = type,
                            latitude = lat,
                            longitude = lon,
                            accuracyM = accuracyMetersForApi(acc),
                            capturedAt = capturedAtForApi(),
                            verificationStatus = if ((acc ?: 0.0) > 30.0) "flagged" else "verified"
                        )
                    )
                    if (!gpsResponse.isSuccessful) {
                        val raw = gpsResponse.errorBody()?.string()
                        val msg = friendlyApiError(gpsResponse.code(), raw, "Syncing $type GPS")
                        sectionErrors[OnboardingSection.LocationGps] = msg
                        errorMessage = msg
                        false
                    } else true
                }.getOrElse { e ->
                    val msg = localFailure("Syncing $type GPS", e)
                    sectionErrors[OnboardingSection.LocationGps] = msg
                    errorMessage = msg
                    false
                }
                return r
            }
            return true
        }

        if (currentSection == OnboardingSection.LocationGps) {
            if (!saveCustomerGps("customer_home", homeLatitude, homeLongitude, homeAccuracyM)) allSubSyncSucceeded = false
            if (!saveCustomerGps("customer_business", businessLatitude, businessLongitude, businessAccuracyM)) allSubSyncSucceeded = false
        }

        suspend fun saveGuarantor(position: Int, g: GuarantorFormState): Pair<GuarantorFormState, Boolean> {
            val hasAnyDetails = listOf(g.fullName, g.phone, g.relationship, g.address, g.identityNumber, g.workplaceName, g.workplaceAddress, g.collateralDescription, g.collateralValue).any { it.isNotBlank() } ||
                listOf(g.homeLatitude, g.workplaceLatitude, g.collateralLatitude).any { it != null }
            if (!hasAnyDetails) return g to true
            if (g.fullName.trim().length < 2 || !isValidPhone(g.phone)) return g to true

            val r = NetworkClient.api.createGuarantor(
                authHeader,
                onboardingId,
                OnboardingGuarantorPayload(
                    clientUuid = g.clientUuid,
                    guarantorPosition = position,
                    fullName = g.fullName.trim(),
                    phone = digitsOnly(g.phone),
                    relationship = g.relationship.trim().ifBlank { null },
                    address = g.address.trim().ifBlank { null },
                    identityType = g.identityType.takeIf { it.isNotBlank() },
                    identityNumber = g.identityNumber.trim().ifBlank { null },
                    homeLatitude = g.homeLatitude,
                    homeLongitude = g.homeLongitude,
                    homeAccuracyM = accuracyMetersForApi(g.homeAccuracyM),
                    workplaceName = g.workplaceName.trim().ifBlank { null },
                    workplaceType = g.workplaceType.takeIf { it.isNotBlank() },
                    workplaceAddress = g.workplaceAddress.trim().ifBlank { null },
                    workplaceLatitude = g.workplaceLatitude,
                    workplaceLongitude = g.workplaceLongitude,
                    workplaceAccuracyM = accuracyMetersForApi(g.workplaceAccuracyM),
                    collateralDescription = g.collateralDescription.trim().ifBlank { null },
                    collateralValue = numberOrNull(g.collateralValue)
                )
            )
            if (!r.isSuccessful) {
                val raw = r.errorBody()?.string()
                val msg = friendlyApiError(r.code(), raw, "Saving guarantor $position")
                sectionErrors[OnboardingSection.Guarantors] = msg
                errorMessage = msg
                return g to false
            }
            val saved = r.body()?.data
            val withId = g.copy(id = saved?.id ?: g.id)
            val gid = withId.id
            var gpsOk = true
            if (gid != null) {
                suspend fun saveGuarantorGps(type: String, lat: Double?, lon: Double?, acc: Double?): Boolean {
                    if (lat != null && lon != null) {
                        return runCatching {
                            val gpsResponse = NetworkClient.api.createGpsVerification(
                                authHeader,
                                onboardingId,
                                GpsVerificationRequest(
                                    clientUuid = UUID.randomUUID().toString(),
                                    customerOnboardingGuarantorId = gid,
                                    verificationType = type,
                                    latitude = lat,
                                    longitude = lon,
                                    accuracyM = accuracyMetersForApi(acc),
                                    capturedAt = capturedAtForApi(),
                                    verificationStatus = if ((acc ?: 0.0) > 30.0) "flagged" else "verified"
                                )
                            )
                            if (!gpsResponse.isSuccessful) {
                                val raw = gpsResponse.errorBody()?.string()
                                val msg = friendlyApiError(gpsResponse.code(), raw, "Syncing guarantor $position $type GPS")
                                sectionErrors[OnboardingSection.Guarantors] = msg
                                errorMessage = msg
                                false
                            } else true
                        }.getOrElse { e ->
                            val msg = localFailure("Syncing guarantor $position $type GPS", e)
                            sectionErrors[OnboardingSection.Guarantors] = msg
                            errorMessage = msg
                            false
                        }
                    }
                    return true
                }
                if (!saveGuarantorGps("guarantor_home", withId.homeLatitude, withId.homeLongitude, withId.homeAccuracyM)) gpsOk = false
                if (!saveGuarantorGps("guarantor_workplace", withId.workplaceLatitude, withId.workplaceLongitude, withId.workplaceAccuracyM)) gpsOk = false
                if (!saveGuarantorGps("collateral_location", withId.collateralLatitude, withId.collateralLongitude, withId.collateralAccuracyM)) gpsOk = false
            }
            return withId to gpsOk
        }

        if (isBusinessCustomer() && currentSection == OnboardingSection.Guarantors) {
            val (g1, ok1) = saveGuarantor(1, guarantor1)
            guarantor1 = g1
            if (!ok1) allSubSyncSucceeded = false
            val (g2, ok2) = saveGuarantor(2, guarantor2)
            guarantor2 = g2
            if (!ok2) allSubSyncSucceeded = false
            cacheCurrentState()
        }

        return !serverSyncHadError && allSubSyncSucceeded
    }

    fun saveSection(moveNext: Boolean = false) {
        val sectionBeingSaved = currentSection
        scope.launch {
            isSaving = true
            errorMessage = null
            successMessage = null
            try {
                val validationErrors = if (moveNext) sectionValidationErrors(sectionBeingSaved) else emptyList()
                if (validationErrors.isNotEmpty()) {
                    val joinedErrors = validationErrors.joinToString("\n")
                    setSectionStatus(sectionBeingSaved, SectionSaveStatus.LocalSaved, joinedErrors)
                    errorMessage = joinedErrors
                    return@launch
                }
                setSectionStatus(sectionBeingSaved, SectionSaveStatus.LocalSaved)
                val synced = persistDraftAndSection()
                if (synced) {
                    setSectionStatus(sectionBeingSaved, SectionSaveStatus.Synced, null)
                    successMessage = if (savedOnboardingId == null) "Section saved on this device." else "Section saved and synced."
                    if (moveNext) selectSection(nextSection())
                } else {
                    // Only update the status of the section that actually failed
                    val currentError = sectionErrors[sectionBeingSaved] ?: errorMessage
                    setSectionStatus(sectionBeingSaved, SectionSaveStatus.SyncFailed, currentError)
                    
                    successMessage = "Section saved on this device. Sync issue is kept on this section for review."
                    // In case of error, prevent the section from saving and continuing to the next section
                    // We already set successMessage above, but let's clear it if we want to be strict about errors
                    if (moveNext) {
                        // Stay on current section to fix errors
                        errorMessage = currentError
                        successMessage = null
                    }
                }
            } catch (e: Exception) {
                val details = localFailure("Saving section", e)
                setSectionStatus(sectionBeingSaved, SectionSaveStatus.SyncFailed, details)
                errorMessage = details
            } finally {
                isSaving = false
            }
        }
    }

    fun saveAndClose() {
        scope.launch {
            isSaving = true
            errorMessage = null
            successMessage = null
            try {
                setSectionStatus(currentSection, SectionSaveStatus.LocalSaved)
                persistDraftAndSection().also { synced ->
                    if (synced) setSectionStatus(currentSection, SectionSaveStatus.Synced) else setSectionStatus(currentSection, SectionSaveStatus.SyncFailed, errorMessage)
                }
                onCancel()
            } catch (e: Exception) {
                cacheCurrentState()
                onCancel()
            } finally {
                isSaving = false
            }
        }
    }

    suspend fun ensureServerDraftIdForSync(action: String): Boolean {
        cacheCurrentState()
        if (savedOnboardingId != null) return true
        val authHeader = sessionManager.getAuthHeader() ?: run {
            errorMessage = "Cannot sync while signed out. Your draft is saved on this device; sign in and retry $action."
            return false
        }
        if (!canSyncDraftToServer()) {
            errorMessage = "Cannot sync yet. Enter customer full name, a valid phone number, and customer type before $action."
            return false
        }
        val response = apiCallWithOneRetry(action) {
            NetworkClient.api.createCustomerOnboarding(authHeader, buildDraftRequest(includeLocation = false))
        }
        if (!response.isSuccessful) {
            val raw = response.errorBody()?.string()
            errorMessage = friendlyApiError(response.code(), raw, action)
            if (response.code() == 401) sessionManager.clear()
            return false
        }
        savedOnboardingId = response.body()?.data?.id ?: savedOnboardingId
        cacheCurrentState()
        return savedOnboardingId != null
    }

    suspend fun syncGuarantorDetailsForEvidence(position: Int): Boolean {
        val authHeader = sessionManager.getAuthHeader() ?: run {
            errorMessage = "Cannot sync guarantor $position while signed out. Sign in and retry."
            return false
        }
        if (!ensureServerDraftIdForSync("preparing guarantor $position evidence upload")) return false
        val onboardingId = savedOnboardingId ?: return false
        val guarantor = if (position == 1) guarantor1 else guarantor2
        val validationErrors = mutableListOf<String>()
        if (guarantor.fullName.trim().length < 2) validationErrors += "Guarantor $position needs a full name before evidence can sync."
        if (!isValidPhone(guarantor.phone)) validationErrors += "Guarantor $position needs a valid phone number before evidence can sync."
        if (guarantor.collateralValue.isNotBlank() && !isValidAmount(guarantor.collateralValue)) validationErrors += "Guarantor $position collateral value must be a valid amount."
        if (validationErrors.isNotEmpty()) {
            errorMessage = validationErrors.joinToString("\n")
            setSectionStatus(OnboardingSection.Guarantors, SectionSaveStatus.SyncFailed, errorMessage)
            return false
        }
        val response = apiCallWithOneRetry("saving guarantor $position for evidence upload") {
            NetworkClient.api.createGuarantor(
                authHeader,
                onboardingId,
                OnboardingGuarantorPayload(
                    clientUuid = guarantor.clientUuid,
                    guarantorPosition = position,
                    fullName = guarantor.fullName.trim(),
                    phone = digitsOnly(guarantor.phone),
                    relationship = guarantor.relationship.trim().ifBlank { null },
                    address = guarantor.address.trim().ifBlank { null },
                    identityType = guarantor.identityType.takeIf { it.isNotBlank() },
                    identityNumber = guarantor.identityNumber.trim().ifBlank { null },
                    homeLatitude = guarantor.homeLatitude,
                    homeLongitude = guarantor.homeLongitude,
                    homeAccuracyM = accuracyMetersForApi(guarantor.homeAccuracyM),
                    workplaceName = guarantor.workplaceName.trim().ifBlank { null },
                    workplaceType = guarantor.workplaceType.takeIf { it.isNotBlank() },
                    workplaceAddress = guarantor.workplaceAddress.trim().ifBlank { null },
                    workplaceLatitude = guarantor.workplaceLatitude,
                    workplaceLongitude = guarantor.workplaceLongitude,
                    workplaceAccuracyM = accuracyMetersForApi(guarantor.workplaceAccuracyM),
                    collateralDescription = guarantor.collateralDescription.trim().ifBlank { null },
                    collateralValue = numberOrNull(guarantor.collateralValue)
                )
            )
        }
        if (!response.isSuccessful) {
            val raw = response.errorBody()?.string()
            errorMessage = friendlyApiError(response.code(), raw, "Saving guarantor $position")
            setSectionStatus(OnboardingSection.Guarantors, SectionSaveStatus.SyncFailed, errorMessage)
            if (response.code() == 401) sessionManager.clear()
            return false
        }
        val saved = response.body()?.data
        if (position == 1) guarantor1 = guarantor1.copy(id = saved?.id ?: guarantor1.id) else guarantor2 = guarantor2.copy(id = saved?.id ?: guarantor2.id)
        cacheCurrentState()
        setSectionStatus(OnboardingSection.Guarantors, SectionSaveStatus.Synced)
        return true
    }

    fun evidenceSectionFor(target: EvidenceTarget): OnboardingSection = if (target.guarantorPosition == null) OnboardingSection.CustomerEvidences else OnboardingSection.GuarantorEvidences

    fun markEvidenceSectionAfterUpload(target: EvidenceTarget, uploadedSuccessfully: Boolean, error: String? = null) {
        val section = evidenceSectionFor(target)
        if (!uploadedSuccessfully) {
            setSectionStatus(section, SectionSaveStatus.SyncFailed, error)
            return
        }
        val allUploaded = if (section == OnboardingSection.CustomerEvidences) {
            requiredCustomerEvidenceTypes().all { isEvidenceUploaded(it.type, it.guarantorPosition) || (it.type == target.type && it.guarantorPosition == target.guarantorPosition) }
        } else {
            (1..2).flatMap { requiredGuarantorEvidenceTargets(it) }.all { isEvidenceUploaded(it.type, it.guarantorPosition) || (it.type == target.type && it.guarantorPosition == target.guarantorPosition) }
        }
        setSectionStatus(section, if (allUploaded) SectionSaveStatus.Synced else SectionSaveStatus.LocalSaved)
    }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val target = pendingEvidenceTarget
        val uri = pendingEvidenceUri?.let { Uri.parse(it) }
        pendingEvidenceTarget = null
        pendingEvidenceUri = null
        if (target == null || uri == null) return@rememberLauncherForActivityResult
        if (!success) {
            errorMessage = "Camera did not return a photo for ${target.label}. Try again."
            return@rememberLauncherForActivityResult
        }
        markEvidenceCaptured(target, uri.toString())
        setSectionStatus(evidenceSectionFor(target), SectionSaveStatus.LocalSaved)
        scope.launch {
            isSaving = true
            errorMessage = null
            successMessage = null
            try {
                if (!ensureServerDraftIdForSync("uploading ${target.label}")) {
                    val msg = errorMessage ?: "The photo is saved on this device, but the server draft is not ready yet."
                    markEvidenceUploaded(target, msg, uri.toString())
                    markEvidenceSectionAfterUpload(target, uploadedSuccessfully = false, error = msg)
                    return@launch
                }
                val authHeader = sessionManager.getAuthHeader() ?: run {
                    val msg = "Session expired before uploading ${target.label}. The photo is kept on this device. Sign in and retake/sync it."
                    markEvidenceUploaded(target, msg, uri.toString())
                    markEvidenceSectionAfterUpload(target, uploadedSuccessfully = false, error = msg)
                    errorMessage = msg
                    return@launch
                }
                val onboardingId = savedOnboardingId ?: run {
                    val msg = "Cannot upload ${target.label}: the server draft has no onboarding id yet. Enter customer name and phone, then save again."
                    markEvidenceUploaded(target, msg, uri.toString())
                    markEvidenceSectionAfterUpload(target, uploadedSuccessfully = false, error = msg)
                    errorMessage = msg
                    return@launch
                }

                fun locationForEvidence(): Triple<Double?, Double?, Double?> = when (target.type) {
                    "home_photo" -> Triple(homeLatitude, homeLongitude, homeAccuracyM)
                    "business_photo", "asset_inventory_photo" -> Triple(businessLatitude, businessLongitude, businessAccuracyM)
                    "guarantor_home_photo" -> if (target.guarantorPosition == 1) Triple(guarantor1.homeLatitude, guarantor1.homeLongitude, guarantor1.homeAccuracyM) else Triple(guarantor2.homeLatitude, guarantor2.homeLongitude, guarantor2.homeAccuracyM)
                    "guarantor_workplace_photo" -> if (target.guarantorPosition == 1) Triple(guarantor1.workplaceLatitude, guarantor1.workplaceLongitude, guarantor1.workplaceAccuracyM) else Triple(guarantor2.workplaceLatitude, guarantor2.workplaceLongitude, guarantor2.workplaceAccuracyM)
                    "guarantor_collateral_photo" -> if (target.guarantorPosition == 1) Triple(guarantor1.collateralLatitude, guarantor1.collateralLongitude, guarantor1.collateralAccuracyM) else Triple(guarantor2.collateralLatitude, guarantor2.collateralLongitude, guarantor2.collateralAccuracyM)
                    else -> Triple(null, null, null)
                }

                val filePart = uriEvidencePart(uri, target.type)
                val (lat, lon, acc) = locationForEvidence()
                val response = if (target.guarantorPosition == null) {
                    apiCallWithOneRetry("uploading ${target.label}") {
                        NetworkClient.api.uploadCustomerOnboardingEvidence(
                            authHeader,
                            onboardingId,
                            filePart,
                            textPart(target.type),
                            textPart(UUID.randomUUID().toString()),
                            textPart(capturedAtForApi()),
                            lat?.toString()?.let { textPart(it) },
                            lon?.toString()?.let { textPart(it) },
                            accuracyTextPart(acc),
                            textPart("Captured in CreditOps app: ${target.label}")
                        )
                    }
                } else {
                    val position = target.guarantorPosition
                    var guarantor = if (position == 1) guarantor1 else guarantor2
                    if (guarantor.id == null) {
                        if (!syncGuarantorDetailsForEvidence(position)) {
                            val msg = errorMessage ?: "Cannot upload ${target.label}: guarantor $position is not synced yet."
                            markEvidenceUploaded(target, msg, uri.toString())
                            markEvidenceSectionAfterUpload(target, uploadedSuccessfully = false, error = msg)
                            return@launch
                        }
                        guarantor = if (position == 1) guarantor1 else guarantor2
                    }
                    val guarantorId = guarantor.id ?: run {
                        val msg = "Cannot upload ${target.label}: guarantor $position has no server id after sync."
                        markEvidenceUploaded(target, msg, uri.toString())
                        markEvidenceSectionAfterUpload(target, uploadedSuccessfully = false, error = msg)
                        errorMessage = msg
                        return@launch
                    }
                    apiCallWithOneRetry("uploading ${target.label}") {
                        NetworkClient.api.uploadGuarantorEvidence(
                            authHeader,
                            onboardingId,
                            guarantorId,
                            filePart,
                            textPart(target.type),
                            textPart(UUID.randomUUID().toString()),
                            textPart(capturedAtForApi()),
                            lat?.toString()?.let { textPart(it) },
                            lon?.toString()?.let { textPart(it) },
                            accuracyTextPart(acc),
                            textPart("Captured in CreditOps app: ${target.label}")
                        )
                    }
                }

                if (response.isSuccessful) {
                    markEvidenceUploaded(target, localUri = uri.toString())
                    markEvidenceSectionAfterUpload(target, uploadedSuccessfully = true)
                    successMessage = "${target.label} captured and synced."
                } else {
                    val rawError = response.errorBody()?.string()
                    val details = friendlyApiError(response.code(), rawError, "Uploading ${target.label}")
                    markEvidenceUploaded(target, details, uri.toString())
                    markEvidenceSectionAfterUpload(target, uploadedSuccessfully = false, error = details)
                    errorMessage = details
                    if (response.code() == 401) sessionManager.clear()
                }
            } catch (e: Exception) {
                val details = localFailure("Uploading ${target.label}", e)
                markEvidenceUploaded(target, details, uri.toString())
                markEvidenceSectionAfterUpload(target, uploadedSuccessfully = false, error = details)
                errorMessage = details
            } finally {
                isSaving = false
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            val target = pendingEvidenceTarget
            if (target != null) {
                val uri = createEvidenceCaptureUri(target)
                pendingEvidenceUri = uri.toString()
                cameraLauncher.launch(uri)
            }
        } else {
            errorMessage = "Camera permission is required to capture evidence."
        }
    }

    fun requestEvidenceCapture(target: EvidenceTarget) {
        pendingEvidenceTarget = target
        pendingEvidenceUri = null
        errorMessage = null
        successMessage = null
        if (hasPermission(Manifest.permission.CAMERA)) {
            val uri = createEvidenceCaptureUri(target)
            pendingEvidenceUri = uri.toString()
            cameraLauncher.launch(uri)
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    fun buildChecklist(): List<Pair<String, Boolean>> {
        val list = mutableListOf<Pair<String, Boolean>>()
        list += "Customer name and phone" to (fullName.isNotBlank() && phone.isNotBlank())
        list += "Identity type and number" to (identityType.isNotBlank() && identityNumber.isNotBlank())
        list += "Business / employment details" to when {
            isBusinessCustomer() -> businessName.isNotBlank() && numberOrNull(monthlyRevenueEstimate) != null && intOrNull(businessAgeMonths) != null
            else -> numberOrNull(takeawayAmount) != null && intOrNull(businessAgeMonths) != null
        }
        list += "Customer home GPS" to (homeLatitude != null && homeLongitude != null)
        list += "Business / workplace GPS" to (businessLatitude != null && businessLongitude != null)
        requiredCustomerEvidenceTypes().forEach { target -> list += target.label to isEvidenceUploaded(target.type) }
        if (isBusinessCustomer()) {
            list += "Two guarantors" to (guarantor1.fullName.isNotBlank() && guarantor1.phone.isNotBlank() && guarantor2.fullName.isNotBlank() && guarantor2.phone.isNotBlank())
            list += "Guarantor identity details" to (guarantor1.identityNumber.isNotBlank() && guarantor2.identityNumber.isNotBlank())
            list += "Guarantor GPS verification" to listOf(guarantor1, guarantor2).all { g ->
                g.homeLatitude != null && g.workplaceLatitude != null && g.collateralLatitude != null
            }
            (1..2).forEach { position -> requiredGuarantorEvidenceTargets(position).forEach { target -> list += target.label to isEvidenceUploaded(target.type, position) } }
        }
        return list
    }

    fun submitForReview() {
        val checklist = buildChecklist()
        val firstMissing = checklist.firstOrNull { !it.second }
        if (firstMissing != null) {
            errorMessage = "Complete: ${firstMissing.first}."
            selectSection(OnboardingSection.ReviewSubmit)
            return
        }
        scope.launch {
            isSubmitting = true
            errorMessage = null
            successMessage = null
            try {
                if (!persistDraftAndSection()) return@launch
                val authHeader = sessionManager.getAuthHeader() ?: return@launch
                val id = savedOnboardingId ?: return@launch
                val response = apiCallWithOneRetry("submitting onboarding") {
                    NetworkClient.api.submitCustomerOnboarding(authHeader, id)
                }
                if (response.isSuccessful) {
                    cache.setStatus(
                        listOfNotNull(localKey, clientUuid, existingDraft?.clientUuid, id.toString()).distinct(),
                        "submitted"
                    )
                    successMessage = "Submitted for review."
                    onCreated()
                } else {
                    val rawError = response.errorBody()?.string()
                    errorMessage = friendlyApiError(response.code(), rawError, "Submitting onboarding")
                    if (response.code() == 401) sessionManager.clear()
                }
            } catch (e: Exception) {
                errorMessage = localFailure("Submitting onboarding", e)
            } finally {
                isSubmitting = false
            }
        }
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = if (savedOnboardingId == null) "New onboarding" else "Continue onboarding",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Complete one section at a time. You can save and close at any point.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
            )

            SectionStepper(selected = currentSection, statusOf = { statusOf(it) }, onSelected = { selectSection(it) })

            when (currentSection) {
                OnboardingSection.CustomerDetails -> CustomerSection(
                    fullName = fullName,
                    onFullNameChange = { fullName = it; setSectionStatus(OnboardingSection.CustomerDetails, SectionSaveStatus.LocalSaved) },
                    phone = phone,
                    onPhoneChange = { phone = it; setSectionStatus(OnboardingSection.CustomerDetails, SectionSaveStatus.LocalSaved) },
                    gender = gender,
                    onGenderChange = { gender = it; setSectionStatus(OnboardingSection.CustomerDetails, SectionSaveStatus.LocalSaved) },
                    identityType = identityType,
                    onIdentityTypeChange = { identityType = it; setSectionStatus(OnboardingSection.CustomerDetails, SectionSaveStatus.LocalSaved) },
                    identityNumber = identityNumber,
                    onIdentityNumberChange = { identityNumber = it; setSectionStatus(OnboardingSection.CustomerDetails, SectionSaveStatus.LocalSaved) },
                    onNext = { focusManager.moveFocus(FocusDirection.Down) }
                )
                OnboardingSection.BusinessEmployment -> BusinessSection(
                    businessType = businessType,
                    onBusinessTypeChange = {
                        businessType = it
                        setSectionStatus(OnboardingSection.BusinessEmployment, SectionSaveStatus.LocalSaved)
                        errorMessage = null
                        successMessage = null
                    },
                    businessName = businessName,
                    onBusinessNameChange = { businessName = it; setSectionStatus(OnboardingSection.BusinessEmployment, SectionSaveStatus.LocalSaved) },
                    monthlyRevenueEstimate = monthlyRevenueEstimate,
                    onMonthlyRevenueEstimateChange = { monthlyRevenueEstimate = it; setSectionStatus(OnboardingSection.BusinessEmployment, SectionSaveStatus.LocalSaved) },
                    takeawayAmount = takeawayAmount,
                    onTakeawayAmountChange = { takeawayAmount = it; setSectionStatus(OnboardingSection.BusinessEmployment, SectionSaveStatus.LocalSaved) },
                    businessAgeMonths = businessAgeMonths,
                    onBusinessAgeMonthsChange = { businessAgeMonths = it; setSectionStatus(OnboardingSection.BusinessEmployment, SectionSaveStatus.LocalSaved) },
                    onNext = { focusManager.moveFocus(FocusDirection.Down) }
                )
                OnboardingSection.LocationGps -> LocationSection(
                    businessType = businessType,
                    homeLatitude = homeLatitude,
                    homeLongitude = homeLongitude,
                    homeAccuracyM = homeAccuracyM,
                    businessLatitude = businessLatitude,
                    businessLongitude = businessLongitude,
                    businessAccuracyM = businessAccuracyM,
                    onCaptureHome = {
                        requestLocationCapture(LocationTarget("customer_home"))
                        setSectionStatus(OnboardingSection.LocationGps, SectionSaveStatus.LocalSaved)
                    },
                    onCaptureBusiness = {
                        requestLocationCapture(LocationTarget("customer_business"))
                        setSectionStatus(OnboardingSection.LocationGps, SectionSaveStatus.LocalSaved)
                    }
                )
                OnboardingSection.Guarantors -> GuarantorSection(
                    businessType = businessType,
                    guarantor1 = guarantor1,
                    onGuarantor1Change = { guarantor1 = it; setSectionStatus(OnboardingSection.Guarantors, SectionSaveStatus.LocalSaved) },
                    guarantor2 = guarantor2,
                    onGuarantor2Change = { guarantor2 = it; setSectionStatus(OnboardingSection.Guarantors, SectionSaveStatus.LocalSaved) },
                    onCaptureLocation = {
                        requestLocationCapture(it)
                        setSectionStatus(OnboardingSection.Guarantors, SectionSaveStatus.LocalSaved)
                    },
                    onNext = { focusManager.moveFocus(FocusDirection.Down) }
                )
                OnboardingSection.CustomerEvidences -> EvidenceSection(
                    title = "Customer evidences",
                    targets = requiredCustomerEvidenceTypes(),
                    evidenceStatus = { target -> evidenceStatusFor(target) },
                    onCapture = { requestEvidenceCapture(it) }
                )
                OnboardingSection.GuarantorEvidences -> {
                    if (isBusinessCustomer()) {
                        EvidenceSection(
                            title = "Guarantor evidences",
                            targets = requiredGuarantorEvidenceTargets(1) + requiredGuarantorEvidenceTargets(2),
                            evidenceStatus = { target -> evidenceStatusFor(target) },
                            onCapture = { requestEvidenceCapture(it) }
                        )
                    } else {
                        SectionCard(title = "Guarantor evidences") {
                            AssistInfo("Employment onboarding does not require guarantors. Continue to review and submit.")
                        }
                    }
                }
                OnboardingSection.ReviewSubmit -> ReviewSubmitSection(checklist = buildChecklist(), onSubmit = { submitForReview() }, isSubmitting = isSubmitting)
            }

            val currentSectionError = remember(currentSection, sectionStatuses.size, errorMessage, sectionErrors.size) {
                // Only show persistent section errors if the section is actually in SyncFailed state.
                // This prevents old errors from resurfacing if a section was later fixed/synced.
                val persistentError = sectionErrors[currentSection].takeIf { statusOf(currentSection) == SectionSaveStatus.SyncFailed }
                persistentError ?: errorMessage?.takeIf { !isSaving && !isSubmitting }
            }

            currentSectionError?.let { MessageCard(text = it, error = true) }
            successMessage?.let { MessageCard(text = it, error = false) }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { if (currentSection == OnboardingSection.CustomerDetails) saveAndClose() else selectSection(previousSection()) },
                    enabled = !isSaving && !isSubmitting,
                    modifier = Modifier.weight(0.8f).height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    if (currentSection == OnboardingSection.CustomerDetails) {
                        Text("Save & Close", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    } else {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Back", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                }

                OutlinedButton(
                    onClick = { saveSection(moveNext = false) },
                    enabled = !isSaving && !isSubmitting,
                    modifier = Modifier.weight(0.7f).height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp)
                ) {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Save", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = { if (currentSection == OnboardingSection.ReviewSubmit) submitForReview() else saveSection(moveNext = true) },
                    enabled = !isSaving && !isSubmitting,
                    modifier = Modifier.weight(1.3f).height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    if (isSaving || isSubmitting) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Saving...", style = MaterialTheme.typography.labelMedium)
                    } else {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        val btnText = if (currentSection == OnboardingSection.ReviewSubmit) "Submit" else "Save & Continue"
                        Text(btnText, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(modifier = Modifier.height(100.dp))
        }
    }

    if (showLocationServicesOverlay) {
        LocationServicesOverlay(
            onOpenSettings = { openLocationSettings() },
            onTryAgain = {
                val target = pendingLocationTarget
                if (target == null) {
                    showLocationServicesOverlay = false
                } else {
                    when {
                        !isLocationServiceEnabled() -> errorMessage = "Turn on Location services, then tap Try again."
                        hasLocationPermission() -> {
                            showLocationServicesOverlay = false
                            captureLocation(target)
                            pendingLocationTarget = null
                        }
                        else -> {
                            showLocationServicesOverlay = false
                            locationPermissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                        }
                    }
                }
            },
            onDismiss = {
                showLocationServicesOverlay = false
                pendingLocationTarget = null
            }
        )
    }

    retryOverlay?.let { overlay ->
        RateLimitOverlay(
            action = overlay.action,
            seconds = retryCountdownSeconds,
            onDismiss = { retryOverlay = null }
        )
    }
}

@Composable
private fun RateLimitOverlay(
    action: String,
    seconds: Int,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
            tonalElevation = 10.dp,
            shadowElevation = 12.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.18f))
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    modifier = Modifier.size(70.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.10f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Error, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(36.dp))
                    }
                }
                Text("Too many requests", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
                Text(
                    "CreditOps retried $action once in the background. Please wait before trying again.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f),
                    textAlign = TextAlign.Center
                )
                Text(
                    if (seconds > 0) "Retry in ${seconds}s" else "You can retry now",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary
                )
                OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(18.dp)) {
                    Text(if (seconds > 0) "Keep waiting" else "Continue", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun LocationServicesOverlay(
    onOpenSettings: () -> Unit,
    onTryAgain: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            shadowElevation = 10.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.18f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    modifier = Modifier.size(70.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.LocationOn,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }
                Text(
                    "Turn on location services",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center
                )
                Text(
                    "CreditOps needs device Location turned on before GPS can be captured for customer, business, guarantor, and collateral verification.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f),
                    textAlign = TextAlign.Center
                )
                Button(
                    onClick = onOpenSettings,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Text("Open Location Settings", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onTryAgain,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Text("I have turned it on", fontWeight = FontWeight.Bold)
                }
                TextButton(onClick = onDismiss) {
                    Text("Not now")
                }
            }
        }
    }
}

@Composable
private fun SectionStepper(
    selected: OnboardingSection,
    statusOf: (OnboardingSection) -> SectionSaveStatus,
    onSelected: (OnboardingSection) -> Unit
) {
    val sections = OnboardingSection.entries
    val currentIndex = sections.indexOf(selected).coerceAtLeast(0)
    val progress = (currentIndex + 1).toFloat() / sections.size.toFloat()

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Step ${currentIndex + 1} of ${sections.size}",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = selected.label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f)
            )
        }
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth().height(6.dp),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            sections.forEachIndexed { index, section ->
                val active = selected == section
                val status = statusOf(section)
                val done = status == SectionSaveStatus.Synced || status == SectionSaveStatus.LocalSaved
                val failed = status == SectionSaveStatus.SyncFailed
                Surface(
                    modifier = Modifier.size(if (active) 32.dp else 28.dp),
                    shape = CircleShape,
                    color = when {
                        active -> MaterialTheme.colorScheme.primary
                        status == SectionSaveStatus.Synced -> MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                        status == SectionSaveStatus.LocalSaved -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.15f)
                        failed -> MaterialTheme.colorScheme.error.copy(alpha = 0.13f)
                        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    },
                    border = BorderStroke(
                        1.dp,
                        when {
                            active -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                            failed -> MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
                            done -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                            else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)
                        }
                    ),
                    onClick = { onSelected(section) }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = when {
                                status == SectionSaveStatus.Synced -> "✓"
                                status == SectionSaveStatus.LocalSaved -> "•"
                                failed -> "!"
                                else -> "${index + 1}"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                        )
                    }
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            sections.chunked(4).first().forEach { section ->
                val active = selected == section
                TextButton(onClick = { onSelected(section) }, modifier = Modifier.weight(1f)) {
                    Text(section.label, maxLines = 1, style = MaterialTheme.typography.labelSmall, fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold)
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            sections.drop(4).forEach { section ->
                val active = selected == section
                TextButton(onClick = { onSelected(section) }, modifier = Modifier.weight(1f)) {
                    Text(section.label, maxLines = 1, style = MaterialTheme.typography.labelSmall, fontWeight = if (active) FontWeight.ExtraBold else FontWeight.SemiBold)
                }
            }
        }
        Text(
            text = "✓ synced · • saved on device · ! sync issue",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
        )
    }
}


@Composable
private fun CustomerSection(
    fullName: String,
    onFullNameChange: (String) -> Unit,
    phone: String,
    onPhoneChange: (String) -> Unit,
    gender: String,
    onGenderChange: (String) -> Unit,
    identityType: String,
    onIdentityTypeChange: (String) -> Unit,
    identityNumber: String,
    onIdentityNumberChange: (String) -> Unit,
    onNext: () -> Unit
) {
    SectionCard(title = "Customer details") {
        SimpleTextField(fullName, onFullNameChange, "Full name", "Asha Mteja", onNext = onNext)
        SimpleTextField(phone, onPhoneChange, "Phone", "0712345678", KeyboardType.Phone, onNext = onNext)
        SegmentedChoice("Gender", listOf("female" to "Female", "male" to "Male"), gender, onGenderChange)
        SegmentedChoice("Identity type", listOf("nida" to "NIDA", "voters_card" to "Voter", "passport" to "Passport", "drivers_license" to "Driving licence"), identityType, onIdentityTypeChange)
        SimpleTextField(identityNumber, onIdentityNumberChange, "Identity number", "19940521123456789000", KeyboardType.Number, onNext = onNext)
    }
}

@Composable
private fun BusinessSection(
    businessType: String,
    onBusinessTypeChange: (String) -> Unit,
    businessName: String,
    onBusinessNameChange: (String) -> Unit,
    monthlyRevenueEstimate: String,
    onMonthlyRevenueEstimateChange: (String) -> Unit,
    takeawayAmount: String,
    onTakeawayAmountChange: (String) -> Unit,
    businessAgeMonths: String,
    onBusinessAgeMonthsChange: (String) -> Unit,
    onNext: () -> Unit
) {
    val isBusiness = businessType == "small" || businessType == "medium"
    SectionCard(title = "Business / employment details") {
        SegmentedChoice("Type", listOf("small" to "Small", "medium" to "Medium", "employment" to "Employment"), businessType, onBusinessTypeChange)
        if (isBusiness) {
            SimpleTextField(businessName, onBusinessNameChange, "Business name", "Asha Shop", onNext = onNext)
            SimpleTextField(monthlyRevenueEstimate, onMonthlyRevenueEstimateChange, "Monthly revenue estimate", "1200000", KeyboardType.Number, onNext = onNext)
        } else {
            SimpleTextField(takeawayAmount, onTakeawayAmountChange, "Current takeaway amount", "450000", KeyboardType.Number, onNext = onNext)
        }
        SimpleTextField(businessAgeMonths, onBusinessAgeMonthsChange, "Business / employment age in months", "24", KeyboardType.Number, onNext = onNext)
    }
}

@Composable
private fun LocationSection(
    businessType: String,
    homeLatitude: Double?,
    homeLongitude: Double?,
    homeAccuracyM: Double?,
    businessLatitude: Double?,
    businessLongitude: Double?,
    businessAccuracyM: Double?,
    onCaptureHome: () -> Unit,
    onCaptureBusiness: () -> Unit
) {
    SectionCard(title = "Location / GPS") {
        LocationCaptureRow(
            title = "Customer home",
            latitude = homeLatitude,
            longitude = homeLongitude,
            accuracyM = homeAccuracyM,
            onCapture = onCaptureHome
        )
        LocationCaptureRow(
            title = if (businessType == "employment") "Workplace" else "Business location",
            latitude = businessLatitude,
            longitude = businessLongitude,
            accuracyM = businessAccuracyM,
            onCapture = onCaptureBusiness
        )
    }
}

@Composable
private fun GuarantorSection(
    businessType: String,
    guarantor1: GuarantorFormState,
    onGuarantor1Change: (GuarantorFormState) -> Unit,
    guarantor2: GuarantorFormState,
    onGuarantor2Change: (GuarantorFormState) -> Unit,
    onCaptureLocation: (LocationTarget) -> Unit,
    onNext: () -> Unit
) {
    SectionCard(title = "Guarantors") {
        if (businessType == "small" || businessType == "medium") {
            GuarantorEditor(1, guarantor1, onGuarantor1Change, onCaptureLocation, onNext)
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f))
            GuarantorEditor(2, guarantor2, onGuarantor2Change, onCaptureLocation, onNext)
        } else {
            AssistInfo("Employment customers do not require guarantors. Continue with customer evidence and review.")
        }
    }
}

@Composable
private fun GuarantorEditor(
    position: Int,
    guarantor: GuarantorFormState,
    onChange: (GuarantorFormState) -> Unit,
    onCaptureLocation: (LocationTarget) -> Unit,
    onNext: () -> Unit
) {
    Text("Guarantor $position", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
    SimpleTextField(guarantor.fullName, { onChange(guarantor.copy(fullName = it)) }, "Full name", "Juma Ally", onNext = onNext)
    SimpleTextField(guarantor.phone, { onChange(guarantor.copy(phone = it)) }, "Phone", "0788000001", KeyboardType.Phone, onNext = onNext)
    SimpleTextField(guarantor.relationship, { onChange(guarantor.copy(relationship = it)) }, "Relationship", "Business associate", onNext = onNext)
    SimpleTextField(guarantor.address, { onChange(guarantor.copy(address = it)) }, "Home address / landmark", "Ilala", onNext = onNext)
    SegmentedChoice("Identity type", listOf("nida" to "NIDA", "voters_card" to "Voter", "passport" to "Passport", "drivers_license" to "Driving licence"), guarantor.identityType) { onChange(guarantor.copy(identityType = it)) }
    SimpleTextField(guarantor.identityNumber, { onChange(guarantor.copy(identityNumber = it)) }, "Identity number", "19880101123456789000", KeyboardType.Number, onNext = onNext)
    SegmentedChoice("Workplace / business type", listOf("business" to "Business", "employment" to "Employment"), guarantor.workplaceType) { onChange(guarantor.copy(workplaceType = it)) }
    SimpleTextField(guarantor.workplaceName, { onChange(guarantor.copy(workplaceName = it)) }, "Workplace / business name", "Juma Hardware", onNext = onNext)
    SimpleTextField(guarantor.workplaceAddress, { onChange(guarantor.copy(workplaceAddress = it)) }, "Workplace / business landmark", "Kariakoo", onNext = onNext)
    SimpleTextField(guarantor.collateralDescription, { onChange(guarantor.copy(collateralDescription = it)) }, "Collateral description", "Shop inventory", onNext = onNext)
    SimpleTextField(guarantor.collateralValue, { onChange(guarantor.copy(collateralValue = it)) }, "Collateral estimated value", "500000", KeyboardType.Number, onNext = onNext)
    LocationCaptureRow(
        title = "Guarantor home GPS",
        latitude = guarantor.homeLatitude,
        longitude = guarantor.homeLongitude,
        accuracyM = guarantor.homeAccuracyM
    ) { onCaptureLocation(LocationTarget("guarantor_home", position)) }
    LocationCaptureRow(
        title = "Guarantor workplace GPS",
        latitude = guarantor.workplaceLatitude,
        longitude = guarantor.workplaceLongitude,
        accuracyM = guarantor.workplaceAccuracyM
    ) { onCaptureLocation(LocationTarget("guarantor_workplace", position)) }
    LocationCaptureRow(
        title = "Collateral location GPS",
        latitude = guarantor.collateralLatitude,
        longitude = guarantor.collateralLongitude,
        accuracyM = guarantor.collateralAccuracyM
    ) { onCaptureLocation(LocationTarget("collateral_location", position)) }
}

@Composable
private fun EvidenceSection(
    title: String,
    targets: List<EvidenceTarget>,
    evidenceStatus: (EvidenceTarget) -> EvidenceStatus,
    onCapture: (EvidenceTarget) -> Unit
) {
    SectionCard(title = title) {
        targets.forEach { target -> EvidenceCaptureCard(target = target, status = evidenceStatus(target), onCapture = { onCapture(target) }) }
    }
}

@Composable
private fun EvidenceThumbnail(localUri: String?) {
    if (localUri.isNullOrBlank()) return

    val context = LocalContext.current
    val bitmap = remember(localUri) {
        runCatching {
            context.contentResolver.openInputStream(Uri.parse(localUri))?.use { stream ->
                BitmapFactory.decodeStream(
                    stream,
                    null,
                    BitmapFactory.Options().apply { inSampleSize = 8 }
                )
            }
        }.getOrNull()
    }

    bitmap?.let {
        Image(
            bitmap = it.asImageBitmap(),
            contentDescription = "Captured evidence thumbnail",
            modifier = Modifier
                .size(width = 96.dp, height = 72.dp)
                .clip(RoundedCornerShape(12.dp)),
            contentScale = ContentScale.Crop
        )
    }
}

@Composable
private fun EvidenceCaptureCard(target: EvidenceTarget, status: EvidenceStatus, onCapture: () -> Unit) {
    val uploaded = status.uploaded
    val captured = status.captured
    val hasError = !status.error.isNullOrBlank()
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            1.dp,
            when {
                uploaded -> MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                hasError -> MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)
            }
        ),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(
                modifier = Modifier.size(44.dp),
                shape = CircleShape,
                color = when {
                    uploaded -> MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
                    hasError -> MaterialTheme.colorScheme.error.copy(alpha = 0.10f)
                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        when {
                            uploaded -> Icons.Default.CheckCircle
                            hasError -> Icons.Default.Error
                            else -> Icons.Default.PhotoCamera
                        },
                        contentDescription = null,
                        tint = when {
                            uploaded -> MaterialTheme.colorScheme.primary
                            hasError -> MaterialTheme.colorScheme.error
                            else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                        }
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(target.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    when {
                        uploaded -> "Captured and synced"
                        captured && hasError -> "Captured, sync failed"
                        captured -> "Captured, sync pending"
                        else -> "Use camera to capture"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                )
                if (uploaded && !status.localUri.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    EvidenceThumbnail(status.localUri)
                }

                status.error?.takeIf { it.isNotBlank() }?.let { message ->
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = message.take(900),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
            OutlinedButton(onClick = onCapture, shape = RoundedCornerShape(14.dp)) { Text(if (captured) "Retake" else "Take photo") }
        }
    }
}

@Composable
private fun ReviewSubmitSection(checklist: List<Pair<String, Boolean>>, onSubmit: () -> Unit, isSubmitting: Boolean) {
    val missing = checklist.count { !it.second }
    SectionCard(title = "Review & submit") {
        checklist.forEach { (label, ok) ->
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(if (ok) Icons.Default.CheckCircle else Icons.Default.Error, contentDescription = null, tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = if (ok) FontWeight.Medium else FontWeight.SemiBold)
            }
        }
        Button(onClick = onSubmit, enabled = missing == 0 && !isSubmitting, modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(18.dp)) {
            Text(if (missing == 0) "Submit for review" else "$missing item(s) missing", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

@Composable
private fun SimpleTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    onNext: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        label = { Text(label) },
        placeholder = { Text(placeholder) },
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
        keyboardActions = KeyboardActions(onNext = { onNext?.invoke() }, onDone = { onNext?.invoke() }),
        singleLine = true,
        shape = RoundedCornerShape(16.dp)
    )
}

@Composable
private fun LocationCaptureRow(
    title: String,
    latitude: Double?,
    longitude: Double?,
    accuracyM: Double?,
    onCapture: () -> Unit
) {
    val captured = latitude != null && longitude != null

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = if (captured) Icons.Default.CheckCircle else Icons.Default.LocationOn,
                    contentDescription = null,
                    tint = if (captured) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        text = if (captured) {
                            accuracyM?.let { "${latitude!!.formatCoordinate()}, ${longitude!!.formatCoordinate()} • ±${it.toInt()} m" }
                                ?: "${latitude!!.formatCoordinate()}, ${longitude!!.formatCoordinate()}"
                        } else {
                            "Not captured yet"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                    )
                }
                OutlinedButton(onClick = onCapture, shape = RoundedCornerShape(14.dp)) {
                    Text(if (captured) "Retake" else "Capture")
                }
            }

            if (captured) {
                CapturedLocationPreview(
                    latitude = latitude!!,
                    longitude = longitude!!,
                    title = title
                )
            }
        }
    }
}

@Composable
private fun CapturedLocationPreview(
    latitude: Double,
    longitude: Double,
    title: String
) {
    val target = remember(latitude, longitude) { LatLng(latitude, longitude) }
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(target, 16f)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(170.dp),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp
    ) {
        GoogleMap(
            modifier = Modifier.fillMaxSize(),
            cameraPositionState = cameraPositionState,
            properties = MapProperties(isMyLocationEnabled = false),
            uiSettings = MapUiSettings(
                compassEnabled = false,
                indoorLevelPickerEnabled = false,
                mapToolbarEnabled = false,
                myLocationButtonEnabled = false,
                rotationGesturesEnabled = false,
                scrollGesturesEnabled = false,
                tiltGesturesEnabled = false,
                zoomControlsEnabled = false,
                zoomGesturesEnabled = false
            )
        ) {
            Marker(
                state = rememberMarkerState(position = target),
                title = title
            )
        }
    }
}

private fun Double.formatCoordinate(): String = String.format(java.util.Locale.US, "%.6f", this)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SegmentedChoice(label: String, options: List<Pair<String, String>>, selected: String, onSelected: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, pair ->
                SegmentedButton(
                    selected = selected == pair.first,
                    onClick = { onSelected(pair.first) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                    colors = SegmentedButtonDefaults.colors(
                        activeContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                        activeContentColor = MaterialTheme.colorScheme.primary,
                        activeBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                        inactiveContainerColor = MaterialTheme.colorScheme.surface,
                        inactiveContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f),
                        inactiveBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                    )
                ) { Text(pair.second, maxLines = 1, fontWeight = if (selected == pair.first) FontWeight.Bold else FontWeight.Medium) }
            }
        }
    }
}

@Composable
private fun AssistInfo(text: String) {
    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)) {
        Text(text, modifier = Modifier.padding(14.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f), textAlign = TextAlign.Start)
    }
}

@Composable
private fun MessageCard(text: String, error: Boolean) {
    Surface(shape = RoundedCornerShape(16.dp), color = if (error) MaterialTheme.colorScheme.error.copy(alpha = 0.08f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)) {
        Row(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.Top) {
            Icon(if (error) Icons.Default.Error else Icons.Default.CheckCircle, contentDescription = null, tint = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = text,
                color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f)
            )
        }
    }
}
