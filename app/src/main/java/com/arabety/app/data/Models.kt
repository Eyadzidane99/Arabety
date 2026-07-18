package com.arabety.app.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Profile(
    val id: String,
    @SerialName("display_name") val displayName: String = "",
    val phone: String? = null,
)

@Serializable
data class Specialization(
    val id: String,
    @SerialName("category_code") val categoryCode: String,
    @SerialName("category_name") val categoryName: String,
    val code: String,
    val name: String,
    @SerialName("sort_order") val sortOrder: Int = 0,
)

@Serializable
data class WorkshopSpecialty(
    @SerialName("workshop_id") val workshopId: String,
    @SerialName("specialization_id") val specializationId: String,
    val status: String,
)

@Serializable
data class WorkshopSearchResult(
    val id: String,
    val name: String,
    val address: String,
    @SerialName("base_diagnostic_fee") val diagnosticFee: Double,
    val latitude: Double,
    val longitude: Double,
    @SerialName("distance_m") val distanceMeters: Double,
    @SerialName("average_rating") val averageRating: Double,
    @SerialName("review_count") val reviewCount: Long,
)

@Serializable
data class Workshop(
    val id: String,
    val name: String,
    val description: String = "",
    val phone: String? = null,
    val address: String,
    @SerialName("base_diagnostic_fee") val diagnosticFee: Double,
    val timezone: String = "Africa/Cairo",
    val status: String,
)

@Serializable
data class AvailabilitySlot(
    @SerialName("starts_at") val startsAt: String,
    @SerialName("ends_at") val endsAt: String,
    @SerialName("available_capacity") val availableCapacity: Int,
)

@Serializable
data class Appointment(
    val id: String,
    @SerialName("owner_id") val ownerId: String,
    @SerialName("workshop_id") val workshopId: String,
    @SerialName("starts_at") val startsAt: String,
    @SerialName("ends_at") val endsAt: String,
    val status: String,
    @SerialName("diagnostic_fee") val diagnosticFee: Double,
    @SerialName("cancellation_reason") val cancellationReason: String? = null,
)

@Serializable
data class Review(
    val id: String? = null,
    @SerialName("appointment_id") val appointmentId: String,
    @SerialName("workshop_id") val workshopId: String = "",
    @SerialName("author_id") val authorId: String = "",
    val rating: Int,
    val body: String,
)

@Serializable
data class AvailabilityRuleInput(
    @SerialName("workshop_id") val workshopId: String,
    val weekday: Int,
    @SerialName("start_local") val startLocal: String,
    @SerialName("end_local") val endLocal: String,
    @SerialName("slot_minutes") val slotMinutes: Int,
    val capacity: Int,
)

@Serializable
data class AvailabilityExceptionInput(
    @SerialName("workshop_id") val workshopId: String,
    @SerialName("local_date") val localDate: String,
    @SerialName("is_closed") val isClosed: Boolean = true,
    val reason: String? = null,
)

@Serializable
data class AdminReviewRequest(
    val workshopId: String,
    val status: String,
    val reason: String? = null,
    val specializationId: String? = null,
)

data class SessionState(
    val authenticated: Boolean,
    val userId: String? = null,
    val isAdmin: Boolean = false,
)
