package com.arabety.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.arabety.app.data.AdminReviewRequest
import com.arabety.app.data.Appointment
import com.arabety.app.data.ArabetyRepository
import com.arabety.app.data.AvailabilityRuleInput
import com.arabety.app.data.AvailabilityExceptionInput
import com.arabety.app.data.AvailabilitySlot
import com.arabety.app.data.SessionState
import com.arabety.app.data.Profile
import com.arabety.app.data.Review
import com.arabety.app.data.Specialization
import com.arabety.app.data.Workshop
import com.arabety.app.data.WorkshopSearchResult
import com.arabety.app.data.WorkshopSpecialty
import dagger.hilt.android.lifecycle.HiltViewModel
import com.google.firebase.messaging.FirebaseMessaging
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import javax.inject.Inject

data class MainUiState(
    val session: SessionState = SessionState(false),
    val authVisible: Boolean = false,
    val loading: Boolean = false,
    val error: String? = null,
    val otpSentTo: String? = null,
    val profile: Profile? = null,
    val specializations: List<Specialization> = emptyList(),
    val selectedSpecialties: Set<String> = emptySet(),
    val workshops: List<WorkshopSearchResult> = emptyList(),
    val appointments: List<Appointment> = emptyList(),
    val slots: List<AvailabilitySlot> = emptyList(),
    val selectedWorkshop: WorkshopSearchResult? = null,
    val selectedWorkshopSpecialties: List<WorkshopSpecialty> = emptyList(),
    val selectedWorkshopReviews: List<Review> = emptyList(),
    val pendingWorkshops: List<Workshop> = emptyList(),
    val submittedSpecialties: Map<String, List<WorkshopSpecialty>> = emptyMap(),
    val createdWorkshop: Workshop? = null,
)

@HiltViewModel
class MainViewModel @Inject constructor(
    private val repository: ArabetyRepository,
) : ViewModel() {
    private var realtimeJob: Job? = null
    private val _state = MutableStateFlow(MainUiState(session = repository.session()))
    val state: StateFlow<MainUiState> = _state.asStateFlow()

    init {
        loadDiscovery()
        if (_state.value.session.authenticated) {
            loadAppointments()
            observeAppointments()
            registerPushToken()
            loadProfile()
        }
    }

    fun showAuth(show: Boolean) = _state.update { it.copy(authVisible = show, error = null) }
    fun clearError() = _state.update { it.copy(error = null) }

    fun requestOtp(phone: String) = runAction {
        repository.requestOtp(phone)
        _state.update { it.copy(otpSentTo = phone) }
    }

    fun verifyOtp(code: String) = runAction {
        repository.verifyOtp(requireNotNull(_state.value.otpSentTo), code)
        _state.update { it.copy(session = repository.session(), authVisible = false, otpSentTo = null) }
        loadAppointments()
        observeAppointments()
        registerPushToken()
        loadProfile()
    }

    fun signOut() = runAction {
        repository.signOut()
        realtimeJob?.cancel()
        realtimeJob = null
        _state.update { it.copy(session = repository.session(), appointments = emptyList()) }
    }

    private fun observeAppointments() {
        if (realtimeJob?.isActive == true) return
        realtimeJob = viewModelScope.launch {
            repository.appointmentEvents().collect { loadAppointments() }
        }
    }

    private fun registerPushToken() {
        runCatching {
            FirebaseMessaging.getInstance().token.addOnSuccessListener { token ->
                viewModelScope.launch { runCatching { repository.registerDeviceToken(token) } }
            }
        }
    }

    fun loadDiscovery(lat: Double = 30.0444, lng: Double = 31.2357, radius: Int = 25_000) = runAction {
        val specialties = repository.specializations()
        val results = repository.searchWorkshops(lat, lng, radius, _state.value.selectedSpecialties.toList())
        _state.update { it.copy(specializations = specialties, workshops = results) }
    }

    fun toggleSpecialty(id: String) {
        _state.update { current ->
            current.copy(selectedSpecialties = current.selectedSpecialties.toMutableSet().apply {
                if (!add(id)) remove(id)
            })
        }
        loadDiscovery()
    }

    fun selectWorkshop(workshop: WorkshopSearchResult?) {
        _state.update {
            it.copy(
                selectedWorkshop = workshop,
                slots = emptyList(),
                selectedWorkshopSpecialties = emptyList(),
                selectedWorkshopReviews = emptyList(),
            )
        }
        if (workshop != null) loadWorkshopDetails(workshop.id)
    }

    private fun loadWorkshopDetails(workshopId: String) = runAction {
        val today = LocalDate.now()
        _state.update {
            it.copy(
                slots = repository.availableSlots(workshopId, today.toString(), today.plusDays(14).toString()),
                selectedWorkshopSpecialties = repository.workshopSpecialties(workshopId),
                selectedWorkshopReviews = repository.reviewsForWorkshop(workshopId),
            )
        }
    }

    fun loadSlots(workshopId: String) = runAction {
        val today = LocalDate.now()
        val slots = repository.availableSlots(workshopId, today.toString(), today.plusDays(14).toString())
        _state.update { it.copy(slots = slots) }
    }

    fun book(slot: AvailabilitySlot) {
        if (!_state.value.session.authenticated) return showAuth(true)
        runAction {
            repository.book(requireNotNull(_state.value.selectedWorkshop).id, slot.startsAt)
            _state.update { it.copy(selectedWorkshop = null, slots = emptyList()) }
            loadAppointments()
        }
    }

    fun loadAppointments() = runAction {
        if (_state.value.session.authenticated) {
            _state.update { it.copy(appointments = repository.appointments()) }
        }
    }

    fun loadProfile() = runAction {
        if (_state.value.session.authenticated) _state.update { it.copy(profile = repository.profile()) }
    }

    fun updateProfile(displayName: String) = runAction {
        repository.updateProfile(displayName)
        _state.update { it.copy(profile = repository.profile()) }
    }

    fun cancel(appointmentId: String, reason: String) = runAction {
        repository.cancel(appointmentId, reason)
        loadAppointments()
    }

    fun complete(appointmentId: String, noShow: Boolean) = runAction {
        repository.complete(appointmentId, noShow)
        loadAppointments()
    }

    fun review(appointmentId: String, rating: Int, body: String) = runAction {
        repository.submitReview(appointmentId, rating, body)
    }

    fun createWorkshop(name: String, address: String, lat: Double, lng: Double, fee: Double) = runAction {
        val workshop = repository.createWorkshop(name, address, lat, lng, fee)
        _state.update { it.copy(createdWorkshop = workshop) }
    }

    fun addSpecialty(id: String) = runAction {
        repository.addSpecialty(requireNotNull(_state.value.createdWorkshop).id, id)
    }

    fun saveDefaultAvailability() = runAction {
        val workshopId = requireNotNull(_state.value.createdWorkshop).id
        (0..4).forEach { weekday ->
            repository.setAvailability(AvailabilityRuleInput(workshopId, weekday, "09:00:00", "17:00:00", 60, 1))
        }
    }

    fun saveAvailability(weekday: Int, start: String, end: String, slotMinutes: Int, capacity: Int) = runAction {
        repository.setAvailability(
            AvailabilityRuleInput(
                workshopId = requireNotNull(_state.value.createdWorkshop).id,
                weekday = weekday,
                startLocal = "$start:00",
                endLocal = "$end:00",
                slotMinutes = slotMinutes,
                capacity = capacity,
            ),
        )
    }

    fun closeDate(localDate: String, reason: String) = runAction {
        repository.closeDate(
            AvailabilityExceptionInput(requireNotNull(_state.value.createdWorkshop).id, localDate, reason = reason),
        )
    }

    fun submitWorkshop() = runAction {
        val workshop = repository.submitWorkshop(requireNotNull(_state.value.createdWorkshop).id)
        _state.update { it.copy(createdWorkshop = workshop) }
    }

    fun loadPending() = runAction {
        if (_state.value.session.isAdmin) {
            val workshops = repository.pendingWorkshops()
            val specialties = workshops.associate { it.id to repository.workshopSpecialties(it.id) }
            _state.update { it.copy(pendingWorkshops = workshops, submittedSpecialties = specialties) }
        }
    }

    fun reviewWorkshop(id: String, approve: Boolean) = runAction {
        repository.adminReview(AdminReviewRequest(id, if (approve) "approved" else "rejected"))
        loadPending()
    }

    fun verifySpecialty(workshopId: String, specialtyId: String, approve: Boolean) = runAction {
        repository.adminReview(
            AdminReviewRequest(
                workshopId = workshopId,
                specializationId = specialtyId,
                status = if (approve) "verified" else "rejected",
            ),
        )
        loadPending()
    }

    private fun runAction(block: suspend () -> Unit) {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            runCatching { block() }
                .onFailure { error -> _state.update { it.copy(error = error.message ?: "Something went wrong") } }
            _state.update { it.copy(loading = false) }
        }
    }
}
