package com.arabety.app.data

import android.util.Base64
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.OtpType
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.OTP
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.realtime.broadcastFlow
import io.github.jan.supabase.realtime.channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.merge
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SupabaseArabetyRepository @Inject constructor(
    private val supabase: SupabaseClient,
) : ArabetyRepository {
    override fun session(): SessionState {
        val session = supabase.auth.currentSessionOrNull() ?: return SessionState(false)
        val isAdmin = runCatching {
            val payload = session.accessToken.split('.')[1]
            val decoded = String(Base64.decode(payload, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING))
            Json.parseToJsonElement(decoded).jsonObject["app_metadata"]?.jsonObject
                ?.get("is_admin")?.jsonPrimitive?.booleanOrNull == true
        }.getOrDefault(false)
        return SessionState(true, session.user?.id, isAdmin)
    }

    override suspend fun requestOtp(phone: String) {
        require(InputValidation.isEgyptianPhone(phone)) { "Use an Egyptian number in +20 format." }
        supabase.auth.signInWith(OTP) { this.phone = phone }
    }

    override suspend fun verifyOtp(phone: String, code: String) {
        require(InputValidation.isOtp(code)) { "Enter the six-digit code." }
        supabase.auth.verifyPhoneOtp(type = OtpType.Phone.SMS, phone = phone, token = code)
    }

    override suspend fun signOut() = supabase.auth.signOut()

    override suspend fun profile(): Profile {
        val userId = requireNotNull(session().userId)
        return supabase.from("profiles").select { filter { eq("id", userId) } }.decodeSingle()
    }

    override suspend fun updateProfile(displayName: String) {
        val userId = requireNotNull(session().userId)
        supabase.from("profiles").update({ set("display_name", displayName.trim()) }) {
            filter { eq("id", userId) }
        }
    }

    override suspend fun specializations(): List<Specialization> =
        supabase.from("specializations").select { filter { eq("active", true) } }.decodeList()

    override suspend fun searchWorkshops(
        lat: Double,
        lng: Double,
        radiusMeters: Int,
        specialtyIds: List<String>,
    ): List<WorkshopSearchResult> {
        val params = buildJsonObject {
            put("p_lat", lat)
            put("p_lng", lng)
            put("p_radius_m", radiusMeters)
            put("p_specialty_ids", buildJsonArray { specialtyIds.forEach { add(it) } })
            put("p_limit", 50)
            put("p_offset", 0)
        }
        return supabase.postgrest.rpc("search_workshops", params).decodeList()
    }

    override suspend fun workshop(id: String): Workshop =
        supabase.from("workshops").select { filter { eq("id", id) } }.decodeSingle()

    override suspend fun availableSlots(workshopId: String, fromDate: String, toDate: String): List<AvailabilitySlot> =
        supabase.postgrest.rpc("get_available_slots", buildJsonObject {
            put("p_workshop_id", workshopId)
            put("p_from_date", fromDate)
            put("p_to_date", toDate)
        }).decodeList()

    override suspend fun book(workshopId: String, startsAt: String): Appointment =
        supabase.postgrest.rpc("book_appointment", buildJsonObject {
            put("p_workshop_id", workshopId)
            put("p_starts_at", startsAt)
        }).decodeSingle()

    override suspend fun cancel(appointmentId: String, reason: String): Appointment =
        supabase.postgrest.rpc("cancel_appointment", buildJsonObject {
            put("p_appointment_id", appointmentId)
            put("p_reason", reason)
        }).decodeSingle()

    override suspend fun appointments(): List<Appointment> =
        supabase.from("appointments").select().decodeList()

    override suspend fun complete(appointmentId: String, noShow: Boolean): Appointment =
        supabase.postgrest.rpc("set_appointment_outcome", buildJsonObject {
            put("p_appointment_id", appointmentId)
            put("p_outcome", if (noShow) "no_show" else "completed")
        }).decodeSingle()

    override suspend fun submitReview(appointmentId: String, rating: Int, body: String) {
        require(InputValidation.isRating(rating))
        supabase.from("reviews").upsert(buildJsonObject {
            put("appointment_id", appointmentId)
            put("rating", rating)
            put("body", body.trim())
        }) { onConflict = "appointment_id" }
    }

    override suspend fun reviewsForWorkshop(workshopId: String): List<Review> =
        supabase.from("reviews").select { filter { eq("workshop_id", workshopId) } }.decodeList()

    override suspend fun createWorkshop(
        name: String,
        address: String,
        lat: Double,
        lng: Double,
        fee: Double,
    ): Workshop = supabase.postgrest.rpc("create_workshop", buildJsonObject {
        put("p_name", name.trim())
        put("p_address", address.trim())
        put("p_lat", lat)
        put("p_lng", lng)
        put("p_diagnostic_fee", fee)
    }).decodeSingle()

    override suspend fun addSpecialty(workshopId: String, specialtyId: String) {
        supabase.from("workshop_specializations").upsert(buildJsonObject {
            put("workshop_id", workshopId)
            put("specialization_id", specialtyId)
            put("status", "pending")
        }) { onConflict = "workshop_id,specialization_id" }
    }

    override suspend fun setAvailability(rule: AvailabilityRuleInput) {
        supabase.from("availability_rules").upsert(rule) {
            onConflict = "workshop_id,weekday,start_local,end_local"
        }
    }

    override suspend fun closeDate(exception: AvailabilityExceptionInput) {
        supabase.from("availability_exceptions").upsert(exception) {
            onConflict = "workshop_id,local_date"
        }
    }

    override suspend fun submitWorkshop(workshopId: String): Workshop =
        supabase.postgrest.rpc("submit_workshop", buildJsonObject { put("p_workshop_id", workshopId) }).decodeSingle()

    override suspend fun pendingWorkshops(): List<Workshop> =
        supabase.from("workshops").select { filter { eq("status", "pending") } }.decodeList()

    override suspend fun workshopSpecialties(workshopId: String): List<WorkshopSpecialty> =
        supabase.from("workshop_specializations").select { filter { eq("workshop_id", workshopId) } }.decodeList()

    override suspend fun adminReview(request: AdminReviewRequest) {
        val function = if (request.specializationId == null) "admin_review_workshop" else "admin_review_specialization"
        supabase.postgrest.rpc(function, buildJsonObject {
            put("p_workshop_id", request.workshopId)
            put("p_status", request.status)
            request.reason?.let { put("p_reason", it) }
            request.specializationId?.let { put("p_specialization_id", it) }
        })
    }

    override suspend fun registerDeviceToken(token: String) {
        val userId = session().userId ?: return
        supabase.from("device_tokens").upsert(buildJsonObject {
            put("token", token)
            put("user_id", userId)
            put("platform", "android")
        }) { onConflict = "token" }
    }

    override fun appointmentEvents(): Flow<Unit> = flow {
        val userId = session().userId ?: return@flow
        val channel = supabase.channel("user:$userId") { isPrivate = true }
        val events = merge(
            channel.broadcastFlow<JsonObject>("INSERT"),
            channel.broadcastFlow<JsonObject>("UPDATE"),
        )
        channel.subscribe(blockUntilSubscribed = true)
        try {
            events.collect { emit(Unit) }
        } finally {
            channel.unsubscribe()
        }
    }
}
