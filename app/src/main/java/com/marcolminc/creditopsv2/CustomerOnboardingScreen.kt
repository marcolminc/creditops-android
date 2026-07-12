package com.marcolminc.creditopsv2

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.location.Location
import android.location.LocationManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.time.OffsetDateTime
import java.util.UUID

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
)

private data class EvidenceStatus(
    val captured: Boolean = false,
    val uploaded: Boolean = false,
    val label: String = "",
    val error: String? = null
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
    private val prefs = context.getSharedPreferences("creditops_onboarding_drafts", Context.MODE_PRIVATE)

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
                id = key.toIntOrNull(),
                status = "draft",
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

    var savedOnboardingId by remember(existingDraft?.id) { mutableStateOf(existingDraft?.id) }
    val clientUuid = remember(existingDraft?.id) { existingDraft?.clientUuid ?: UUID.randomUUID().toString() }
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

    var currentSection by remember(existingDraft?.id) { mutableStateOf(OnboardingSection.CustomerDetails) }

    var fullName by remember(localKey) { mutableStateOf(cached("fullName", existingDraft?.customer?.fullName ?: existingDraft?.fullName)) }
    var phone by remember(localKey) { mutableStateOf(cached("phone", existingDraft?.customer?.phone ?: existingDraft?.phone)) }
    var gender by remember(localKey) { mutableStateOf(cached("gender", existingDraft?.customer?.gender ?: "female").ifBlank { "female" }) }
    var identityType by remember(localKey) { mutableStateOf(cached("identityType", existingDraft?.customer?.identityDocumentType ?: existingDraft?.identityDocumentType ?: "nida").ifBlank { "nida" }) }
    var identityNumber by remember(localKey) { mutableStateOf(cached("identityNumber", existingDraft?.customer?.identityDocumentNumber ?: existingDraft?.identityDocumentNumber)) }

    var businessType by remember(localKey) { mutableStateOf(cached("businessType", existingDraft?.business?.businessType ?: existingDraft?.businessType ?: "small").ifBlank { "small" }) }
    var businessName by remember(localKey) { mutableStateOf(cached("businessName", existingDraft?.business?.businessName ?: existingDraft?.businessName)) }
    var monthlyRevenueEstimate by remember(localKey) { mutableStateOf(cached("monthlyRevenueEstimate", (existingDraft?.business?.monthlyRevenueEstimate ?: existingDraft?.monthlyRevenueEstimate)?.toLong()?.toString())) }
    var takeawayAmount by remember(localKey) { mutableStateOf(cached("takeawayAmount", (existingDraft?.business?.currentTakeawayAmount ?: existingDraft?.currentTakeawayAmount)?.toLong()?.toString())) }
    var businessAgeMonths by remember(localKey) { mutableStateOf(cached("businessAgeMonths", (existingDraft?.business?.businessAgeMonths ?: existingDraft?.businessAgeMonths)?.toString())) }

    val draftLocation = remember(existingDraft?.id) { existingDraft?.resolvedLocation() }
    var homeLatitude by remember(localKey) { mutableStateOf(cachedDouble("homeLatitude", draftLocation?.homeLatitude)) }
    var homeLongitude by remember(localKey) { mutableStateOf(cachedDouble("homeLongitude", draftLocation?.homeLongitude)) }
    var homeAccuracyM by remember(localKey) { mutableStateOf(cachedDouble("homeAccuracyM", draftLocation?.homeAccuracyM)) }
    var businessLatitude by remember(localKey) { mutableStateOf(cachedDouble("businessLatitude", draftLocation?.businessLatitude)) }
    var businessLongitude by remember(localKey) { mutableStateOf(cachedDouble("businessLongitude", draftLocation?.businessLongitude)) }
    var businessAccuracyM by remember(localKey) { mutableStateOf(cachedDouble("businessAccuracyM", draftLocation?.businessAccuracyM)) }

    var guarantor1 by remember(localKey) { mutableStateOf(GuarantorFormState()) }
    var guarantor2 by remember(localKey) { mutableStateOf(GuarantorFormState()) }

    val evidenceStatuses = remember(localKey) { mutableStateMapOf<String, EvidenceStatus>() }
    var pendingLocationTarget by remember { mutableStateOf<LocationTarget?>(null) }
    var showLocationServicesOverlay by remember { mutableStateOf(false) }
    var pendingEvidenceTarget by remember { mutableStateOf<EvidenceTarget?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var successMessage by remember { mutableStateOf<String?>(null) }

    fun isBusinessCustomer(): Boolean = businessType == "small" || businessType == "medium"
    fun digitsOnly(value: String): String = value.filter { it.isDigit() }
    fun numberOrNull(value: String): Double? = value.trim().replace(",", "").takeIf { it.isNotBlank() }?.toDoubleOrNull()
    fun intOrNull(value: String): Int? = value.trim().replace(",", "").takeIf { it.isNotBlank() }?.toIntOrNull()
    fun isValidPhone(value: String): Boolean = digitsOnly(value).length in 9..15
    fun isValidAmount(value: String): Boolean = value.isBlank() || (numberOrNull(value) != null && (numberOrNull(value) ?: 0.0) >= 0.0)
    fun isValidAgeMonths(value: String): Boolean = value.isBlank() || ((intOrNull(value) ?: -1) in 0..1200)
    fun canSyncDraftToServer(): Boolean = fullName.trim().length >= 2 && isValidPhone(phone) && businessType in setOf("small", "medium", "employment")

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
                if (isBusinessCustomer() && monthlyRevenueEstimate.isNotBlank() && !isValidAmount(monthlyRevenueEstimate)) errors += "Monthly revenue estimate must be a valid amount."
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
    fun markEvidenceUploaded(target: EvidenceTarget, error: String? = null) {
        val key = evidenceKey(target)
        evidenceStatuses[key] = EvidenceStatus(captured = true, uploaded = error == null, label = target.label, error = error)
        cache.putBool(localKey, "evidence.$key", error == null)
        savedOnboardingId?.let { cache.putBool(it.toString(), "evidence.$key", error == null) }
    }
    fun isEvidenceUploaded(type: String, guarantorPosition: Int? = null): Boolean {
        val key = guarantorPosition?.let { "g$it.$type" } ?: type
        val savedIdHasEvidence = savedOnboardingId?.let { cache.getBool(it.toString(), "evidence.$key") } ?: false
        return evidenceStatuses[key]?.uploaded == true || cache.getBool(localKey, "evidence.$key") || savedIdHasEvidence
    }

    fun evidenceStatusFor(target: EvidenceTarget): EvidenceStatus {
        val key = evidenceKey(target)
        val uploaded = isEvidenceUploaded(target.type, target.guarantorPosition)
        val live = evidenceStatuses[key]
        return live ?: EvidenceStatus(captured = uploaded, uploaded = uploaded, label = target.label)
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
            id = cache.get(localKey, "$prefix.id")?.toIntOrNull() ?: dto?.id,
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
            workplaceAccuracyM = d("workplaceAccuracyM", dto?.workplaceAccuracyM)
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
        val sections = OnboardingSection.values()
        val index = sections.indexOf(currentSection)
        return sections.getOrElse(index + 1) { currentSection }
    }

    fun previousSection(): OnboardingSection {
        val sections = OnboardingSection.values()
        val index = sections.indexOf(currentSection)
        return sections.getOrElse(index - 1) { currentSection }
    }

    fun textPart(value: String): RequestBody = value.toRequestBody("text/plain".toMediaTypeOrNull())

    fun bitmapPart(bitmap: Bitmap, name: String): MultipartBody.Part {
        val stream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 86, stream)
        val body = stream.toByteArray().toRequestBody("image/jpeg".toMediaTypeOrNull())
        return MultipartBody.Part.createFormData("file", "$name.jpg", body)
    }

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

    fun readableApiError(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        return when {
            raw.contains("current_takeaway_amount", ignoreCase = true) -> "Current takeaway amount is required for employment customers."
            raw.contains("identity_document", ignoreCase = true) -> "Check the identity document details."
            raw.contains("phone", ignoreCase = true) -> "Check the customer phone number."
            raw.contains("business_type", ignoreCase = true) -> "Select a valid customer type."
            else -> null
        }
    }

    fun friendlyApiError(code: Int, raw: String? = null): String {
        return when (code) {
            401 -> "Your session has expired. Please sign in again, then continue this saved draft."
            403 -> "You do not have permission to perform this action."
            422 -> readableApiError(raw) ?: "Some details need correction. Review the highlighted section and try again."
            in 500..599 -> "The server is temporarily unavailable. Your draft is saved on this device."
            else -> readableApiError(raw) ?: "The request could not be completed. Your draft remains saved."
        }
    }

    suspend fun persistDraftAndSection(): Boolean {
        cacheCurrentState()

        val authHeader = sessionManager.getAuthHeader()
        if (authHeader == null) {
            // Keep section ownership with the app: local draft remains available even before sync.
            return true
        }

        if (!canSyncDraftToServer()) {
            // Section can still be saved locally. The server draft is created once customer name + phone are valid.
            return true
        }

        val request = CustomerOnboardingDraftRequest(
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
            location = OnboardingLocationPayload(
                businessLatitude = businessLatitude,
                businessLongitude = businessLongitude,
                businessAccuracyM = businessAccuracyM,
                homeLatitude = homeLatitude,
                homeLongitude = homeLongitude,
                homeAccuracyM = homeAccuracyM
            ),
            lastClientUpdatedAt = OffsetDateTime.now().toString()
        )

        val response = NetworkClient.api.createCustomerOnboarding(authHeader, request)
        if (!response.isSuccessful) {
            val rawError = response.errorBody()?.string()
            errorMessage = friendlyApiError(response.code(), rawError)
            if (response.code() == 401) sessionManager.clear()
            return false
        }
        savedOnboardingId = response.body()?.data?.id ?: savedOnboardingId
        cacheCurrentState()

        val onboardingId = savedOnboardingId ?: return true

        suspend fun saveCustomerGps(type: String, lat: Double?, lon: Double?, acc: Double?) {
            if (lat != null && lon != null) {
                runCatching {
                    NetworkClient.api.createGpsVerification(
                        authHeader,
                        onboardingId,
                        GpsVerificationRequest(
                            clientUuid = UUID.randomUUID().toString(),
                            verificationType = type,
                            latitude = lat,
                            longitude = lon,
                            accuracyM = acc,
                            capturedAt = OffsetDateTime.now().toString(),
                            verificationStatus = if ((acc ?: 0.0) > 30.0) "flagged" else "verified"
                        )
                    )
                }
            }
        }

        if (currentSection == OnboardingSection.LocationGps || currentSection == OnboardingSection.ReviewSubmit) {
            saveCustomerGps("customer_home", homeLatitude, homeLongitude, homeAccuracyM)
            saveCustomerGps("customer_business", businessLatitude, businessLongitude, businessAccuracyM)
        }

        suspend fun saveGuarantor(position: Int, g: GuarantorFormState): GuarantorFormState {
            val hasAnyDetails = listOf(g.fullName, g.phone, g.relationship, g.address, g.identityNumber, g.workplaceName, g.workplaceAddress, g.collateralDescription, g.collateralValue).any { it.isNotBlank() } ||
                listOf(g.homeLatitude, g.workplaceLatitude, g.collateralLatitude).any { it != null }
            if (!hasAnyDetails) return g
            if (g.fullName.trim().length < 2 || !isValidPhone(g.phone)) return g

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
                    homeAccuracyM = g.homeAccuracyM,
                    workplaceName = g.workplaceName.trim().ifBlank { null },
                    workplaceType = g.workplaceType.takeIf { it.isNotBlank() },
                    workplaceAddress = g.workplaceAddress.trim().ifBlank { null },
                    workplaceLatitude = g.workplaceLatitude,
                    workplaceLongitude = g.workplaceLongitude,
                    workplaceAccuracyM = g.workplaceAccuracyM,
                    collateralDescription = g.collateralDescription.trim().ifBlank { null },
                    collateralValue = numberOrNull(g.collateralValue)
                )
            )
            if (!r.isSuccessful) return g
            val saved = r.body()?.data
            val withId = g.copy(id = saved?.id ?: g.id)
            val gid = withId.id
            if (gid != null) {
                suspend fun saveGuarantorGps(type: String, lat: Double?, lon: Double?, acc: Double?) {
                    if (lat != null && lon != null) {
                        runCatching {
                            NetworkClient.api.createGpsVerification(
                                authHeader,
                                onboardingId,
                                GpsVerificationRequest(
                                    clientUuid = UUID.randomUUID().toString(),
                                    customerOnboardingGuarantorId = gid,
                                    verificationType = type,
                                    latitude = lat,
                                    longitude = lon,
                                    accuracyM = acc,
                                    capturedAt = OffsetDateTime.now().toString(),
                                    verificationStatus = if ((acc ?: 0.0) > 30.0) "flagged" else "verified"
                                )
                            )
                        }
                    }
                }
                saveGuarantorGps("guarantor_home", withId.homeLatitude, withId.homeLongitude, withId.homeAccuracyM)
                saveGuarantorGps("guarantor_workplace", withId.workplaceLatitude, withId.workplaceLongitude, withId.workplaceAccuracyM)
                saveGuarantorGps("collateral_location", withId.collateralLatitude, withId.collateralLongitude, withId.collateralAccuracyM)
            }
            return withId
        }

        if (isBusinessCustomer() && (currentSection == OnboardingSection.Guarantors || currentSection == OnboardingSection.GuarantorEvidences || currentSection == OnboardingSection.ReviewSubmit)) {
            guarantor1 = saveGuarantor(1, guarantor1)
            guarantor2 = saveGuarantor(2, guarantor2)
            cacheCurrentState()
        }

        return true
    }

    fun saveSection(moveNext: Boolean = false) {
        scope.launch {
            isSaving = true
            errorMessage = null
            successMessage = null
            try {
                val validationErrors = if (moveNext) sectionValidationErrors(currentSection) else emptyList()
                if (validationErrors.isNotEmpty()) {
                    errorMessage = validationErrors.joinToString("\n")
                    return@launch
                }
                if (persistDraftAndSection()) {
                    if (moveNext) currentSection = nextSection()
                    successMessage = if (savedOnboardingId == null) "Section saved on this device." else "Section saved and synced."
                }
            } catch (e: Exception) {
                errorMessage = "Section was saved on this device but could not sync. Try again when the connection is stable."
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
                persistDraftAndSection()
                onCancel()
            } catch (e: Exception) {
                cacheCurrentState()
                onCancel()
            } finally {
                isSaving = false
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap ->
        val target = pendingEvidenceTarget
        pendingEvidenceTarget = null
        if (bitmap == null || target == null) return@rememberLauncherForActivityResult
        scope.launch {
            isSaving = true
            errorMessage = null
            successMessage = null
            try {
                if (!persistDraftAndSection()) return@launch
                val authHeader = sessionManager.getAuthHeader() ?: run {
                    errorMessage = "Session expired. Please login again."
                    return@launch
                }
                val onboardingId = savedOnboardingId ?: run {
                    errorMessage = "Enter customer name and phone, then save before capturing evidence."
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

                val (lat, lon, acc) = locationForEvidence()
                val response = if (target.guarantorPosition == null) {
                    NetworkClient.api.uploadCustomerOnboardingEvidence(
                        authHeader,
                        onboardingId,
                        bitmapPart(bitmap, target.type),
                        textPart(target.type),
                        textPart(UUID.randomUUID().toString()),
                        textPart(OffsetDateTime.now().toString()),
                        lat?.toString()?.let { textPart(it) },
                        lon?.toString()?.let { textPart(it) },
                        acc?.toString()?.let { textPart(it) },
                        textPart(target.label)
                    )
                } else {
                    val guarantor = if (target.guarantorPosition == 1) guarantor1 else guarantor2
                    val guarantorId = guarantor.id ?: run {
                        errorMessage = "Save guarantor ${target.guarantorPosition} before capturing this evidence."
                        return@launch
                    }
                    NetworkClient.api.uploadGuarantorEvidence(
                        authHeader,
                        onboardingId,
                        guarantorId,
                        bitmapPart(bitmap, target.type),
                        textPart(target.type),
                        textPart(UUID.randomUUID().toString()),
                        textPart(OffsetDateTime.now().toString()),
                        lat?.toString()?.let { textPart(it) },
                        lon?.toString()?.let { textPart(it) },
                        acc?.toString()?.let { textPart(it) },
                        textPart(target.label)
                    )
                }

                if (response.isSuccessful) {
                    markEvidenceUploaded(target)
                    successMessage = "${target.label} captured and synced."
                } else {
                    markEvidenceUploaded(target, "Sync failed")
                    val rawError = response.errorBody()?.string()
                    errorMessage = friendlyApiError(response.code(), rawError)
                    if (response.code() == 401) sessionManager.clear()
                }
            } catch (e: Exception) {
                markEvidenceUploaded(target, "Sync failed")
                errorMessage = "Evidence could not sync. Check your connection and try again."
            } finally {
                isSaving = false
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) cameraLauncher.launch(null) else errorMessage = "Camera permission is required to capture evidence."
    }

    fun requestEvidenceCapture(target: EvidenceTarget) {
        pendingEvidenceTarget = target
        if (hasPermission(Manifest.permission.CAMERA)) cameraLauncher.launch(null) else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
    }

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
            currentSection = OnboardingSection.ReviewSubmit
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
                val response = NetworkClient.api.submitCustomerOnboarding(authHeader, id)
                if (response.isSuccessful) {
                    successMessage = "Submitted for review."
                    onCreated()
                } else {
                    val rawError = response.errorBody()?.string()
                    errorMessage = friendlyApiError(response.code(), rawError)
                    if (response.code() == 401) sessionManager.clear()
                }
            } catch (e: Exception) {
                errorMessage = "Submission failed. Check your connection and try again."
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

            SectionStepper(selected = currentSection, onSelected = { currentSection = it })

            when (currentSection) {
                OnboardingSection.CustomerDetails -> CustomerSection(
                    fullName = fullName,
                    onFullNameChange = { fullName = it },
                    phone = phone,
                    onPhoneChange = { phone = it },
                    gender = gender,
                    onGenderChange = { gender = it },
                    identityType = identityType,
                    onIdentityTypeChange = { identityType = it },
                    identityNumber = identityNumber,
                    onIdentityNumberChange = { identityNumber = it },
                    onNext = { focusManager.moveFocus(FocusDirection.Down) }
                )
                OnboardingSection.BusinessEmployment -> BusinessSection(
                    businessType = businessType,
                    onBusinessTypeChange = { businessType = it; errorMessage = null; successMessage = null },
                    businessName = businessName,
                    onBusinessNameChange = { businessName = it },
                    monthlyRevenueEstimate = monthlyRevenueEstimate,
                    onMonthlyRevenueEstimateChange = { monthlyRevenueEstimate = it },
                    takeawayAmount = takeawayAmount,
                    onTakeawayAmountChange = { takeawayAmount = it },
                    businessAgeMonths = businessAgeMonths,
                    onBusinessAgeMonthsChange = { businessAgeMonths = it },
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
                    onCaptureHome = { requestLocationCapture(LocationTarget("customer_home")) },
                    onCaptureBusiness = { requestLocationCapture(LocationTarget("customer_business")) }
                )
                OnboardingSection.Guarantors -> GuarantorSection(
                    businessType = businessType,
                    guarantor1 = guarantor1,
                    onGuarantor1Change = { guarantor1 = it },
                    guarantor2 = guarantor2,
                    onGuarantor2Change = { guarantor2 = it },
                    onCaptureLocation = { requestLocationCapture(it) },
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

            errorMessage?.let { MessageCard(text = it, error = true) }
            successMessage?.let { MessageCard(text = it, error = false) }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { if (currentSection == OnboardingSection.CustomerDetails) saveAndClose() else currentSection = previousSection() },
                    enabled = !isSaving && !isSubmitting,
                    modifier = Modifier.weight(0.9f).height(56.dp),
                    shape = RoundedCornerShape(18.dp)
                ) { Text(if (currentSection == OnboardingSection.CustomerDetails) "Save & Close" else "Back", fontWeight = FontWeight.Bold) }

                OutlinedButton(
                    onClick = { saveSection(moveNext = false) },
                    enabled = !isSaving && !isSubmitting,
                    modifier = Modifier.weight(0.9f).height(56.dp),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save", fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = { if (currentSection == OnboardingSection.ReviewSubmit) submitForReview() else saveSection(moveNext = true) },
                    enabled = !isSaving && !isSubmitting,
                    modifier = Modifier.weight(1.4f).height(56.dp),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    if (isSaving || isSubmitting) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Saving...")
                    } else {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (currentSection == OnboardingSection.ReviewSubmit) "Submit" else "Save & Continue", fontWeight = FontWeight.Bold)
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
private fun SectionStepper(selected: OnboardingSection, onSelected: (OnboardingSection) -> Unit) {
    val sections = OnboardingSection.values().toList()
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
                val done = index < currentIndex
                Surface(
                    modifier = Modifier.size(if (active) 32.dp else 28.dp),
                    shape = CircleShape,
                    color = when {
                        active -> MaterialTheme.colorScheme.primary
                        done -> MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    },
                    border = BorderStroke(1.dp, if (active || done) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)),
                    onClick = { onSelected(section) }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = if (done) "✓" else "${index + 1}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f)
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
        LocationCaptureRow("Customer home", homeLatitude != null && homeLongitude != null, homeAccuracyM, onCaptureHome)
        LocationCaptureRow(if (businessType == "employment") "Workplace" else "Business location", businessLatitude != null && businessLongitude != null, businessAccuracyM, onCaptureBusiness)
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
            Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f))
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
    LocationCaptureRow("Guarantor home GPS", guarantor.homeLatitude != null, guarantor.homeAccuracyM) { onCaptureLocation(LocationTarget("guarantor_home", position)) }
    LocationCaptureRow("Guarantor workplace GPS", guarantor.workplaceLatitude != null, guarantor.workplaceAccuracyM) { onCaptureLocation(LocationTarget("guarantor_workplace", position)) }
    LocationCaptureRow("Collateral location GPS", guarantor.collateralLatitude != null, guarantor.collateralAccuracyM) { onCaptureLocation(LocationTarget("collateral_location", position)) }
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
private fun EvidenceCaptureCard(target: EvidenceTarget, status: EvidenceStatus, onCapture: () -> Unit) {
    val uploaded = status.uploaded
    val captured = status.captured
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, if (uploaded) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(modifier = Modifier.size(44.dp), shape = CircleShape, color = if (uploaded) MaterialTheme.colorScheme.primary.copy(alpha = 0.10f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)) {
                Box(contentAlignment = Alignment.Center) { Icon(if (uploaded) Icons.Default.CheckCircle else Icons.Default.PhotoCamera, contentDescription = null, tint = if (uploaded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)) }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(target.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    when {
                        uploaded -> "Captured and synced"
                        captured -> "Captured, sync pending"
                        else -> "Use camera to capture"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                )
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
private fun LocationCaptureRow(title: String, captured: Boolean, accuracyM: Double?, onCapture: () -> Unit) {
    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)) {
        Row(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(if (captured) Icons.Default.CheckCircle else Icons.Default.LocationOn, contentDescription = null, tint = if (captured) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(if (captured) accuracyM?.let { "Location captured • ±${it.toInt()} m" } ?: "Location captured" else "Not captured yet", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f))
            }
            OutlinedButton(onClick = onCapture, shape = RoundedCornerShape(14.dp)) { Text(if (captured) "Retake" else "Capture") }
        }
    }
}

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
        Row(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (error) Icons.Default.Error else Icons.Default.CheckCircle, contentDescription = null, tint = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.width(10.dp))
            Text(text, color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
        }
    }
}
