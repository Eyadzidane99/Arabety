package com.arabety.app.data

import kotlinx.coroutines.flow.Flow

interface ArabetyRepository {
    fun session(): SessionState
    suspend fun requestOtp(phone: String)
    suspend fun verifyOtp(phone: String, code: String)
    suspend fun signOut()
    suspend fun profile(): Profile
    suspend fun updateProfile(displayName: String)
    suspend fun specializations(): List<Specialization>
    suspend fun searchWorkshops(lat: Double, lng: Double, radiusMeters: Int, specialtyIds: List<String>): List<WorkshopSearchResult>
    suspend fun workshop(id: String): Workshop
    suspend fun availableSlots(workshopId: String, fromDate: String, toDate: String): List<AvailabilitySlot>
    suspend fun book(workshopId: String, startsAt: String): Appointment
    suspend fun cancel(appointmentId: String, reason: String): Appointment
    suspend fun appointments(): List<Appointment>
    suspend fun complete(appointmentId: String, noShow: Boolean): Appointment
    suspend fun submitReview(appointmentId: String, rating: Int, body: String)
    suspend fun reviewsForWorkshop(workshopId: String): List<Review>
    suspend fun createWorkshop(name: String, address: String, lat: Double, lng: Double, fee: Double): Workshop
    suspend fun addSpecialty(workshopId: String, specialtyId: String)
    suspend fun setAvailability(rule: AvailabilityRuleInput)
    suspend fun closeDate(exception: AvailabilityExceptionInput)
    suspend fun submitWorkshop(workshopId: String): Workshop
    suspend fun pendingWorkshops(): List<Workshop>
    suspend fun workshopSpecialties(workshopId: String): List<WorkshopSpecialty>
    suspend fun adminReview(request: AdminReviewRequest)
    suspend fun registerDeviceToken(token: String)
    fun appointmentEvents(): Flow<Unit>
}
