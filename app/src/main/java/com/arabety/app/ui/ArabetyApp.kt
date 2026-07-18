package com.arabety.app.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.arabety.app.data.Appointment
import com.arabety.app.data.WorkshopSearchResult
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.location.LocationServices
import androidx.core.content.ContextCompat
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberUpdatedMarkerState
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter

private enum class Destination(val title: String, val icon: ImageVector) {
    Explore("Explore", Icons.Default.Explore),
    Appointments("Bookings", Icons.Default.CalendarMonth),
    Workshop("Workshop", Icons.Default.Build),
    Admin("Admin", Icons.Default.AdminPanelSettings),
    Account("Account", Icons.Default.Person),
}

@Composable
fun ArabetyApp(state: MainUiState, viewModel: MainViewModel) {
    var destination by remember { mutableStateOf(Destination.Explore) }
    val snackbar = remember { SnackbarHostState() }
    val destinations = buildList {
        add(Destination.Explore)
        if (state.session.authenticated) {
            add(Destination.Appointments)
            add(Destination.Workshop)
            if (state.session.isAdmin) add(Destination.Admin)
        }
        add(Destination.Account)
    }
    LaunchedEffect(state.error) {
        state.error?.let { snackbar.showSnackbar(it); viewModel.clearError() }
    }
    if (state.authVisible) {
        AuthDialog(state, viewModel)
    }
    state.selectedWorkshop?.let { WorkshopDialog(it, state, viewModel) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            NavigationBar {
                destinations.forEach { item ->
                    NavigationBarItem(
                        selected = destination == item,
                        onClick = { destination = item },
                        icon = { Icon(item.icon, contentDescription = null) },
                        label = { Text(item.title) },
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (destination) {
                Destination.Explore -> ExploreScreen(state, viewModel)
                Destination.Appointments -> AppointmentsScreen(state, viewModel)
                Destination.Workshop -> WorkshopScreen(state, viewModel)
                Destination.Admin -> AdminScreen(state, viewModel)
                Destination.Account -> AccountScreen(state, viewModel)
            }
            if (state.loading) CircularProgressIndicator(Modifier.align(Alignment.TopCenter).padding(12.dp))
        }
    }
}

@Composable
@SuppressLint("MissingPermission")
private fun ExploreScreen(state: MainUiState, viewModel: MainViewModel) {
    var radiusKm by remember { mutableDoubleStateOf(25.0) }
    var showMap by remember { mutableStateOf(false) }
    var latitude by remember { mutableStateOf("30.0444") }
    var longitude by remember { mutableStateOf("31.2357") }
    val context = LocalContext.current
    val locationClient = remember { LocationServices.getFusedLocationProviderClient(context) }
    fun useCurrentLocation() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            locationClient.lastLocation.addOnSuccessListener { location ->
                if (location != null) {
                    latitude = location.latitude.toString()
                    longitude = location.longitude.toString()
                    viewModel.loadDiscovery(location.latitude, location.longitude, radiusKm.toInt() * 1_000)
                }
            }
        }
    }
    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) useCurrentLocation()
    }
    Column(Modifier.fillMaxSize().padding(top = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Find the right specialist", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text("Exact verified skills near Cairo")
            }
            TextButton(onClick = { showMap = !showMap }) { Text(if (showMap) "List" else "Map") }
        }
        Text("Radius: ${radiusKm.toInt()} km", Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        Slider(
            value = radiusKm.toFloat(),
            onValueChange = { radiusKm = it.toDouble() },
            onValueChangeFinished = { viewModel.loadDiscovery(radius = radiusKm.toInt() * 1_000) },
            valueRange = 5f..100f,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(latitude, { latitude = it }, label = { Text("Latitude") }, modifier = Modifier.weight(1f))
            OutlinedTextField(longitude, { longitude = it }, label = { Text("Longitude") }, modifier = Modifier.weight(1f))
        }
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                viewModel.loadDiscovery(
                    latitude.toDoubleOrNull() ?: 30.0444,
                    longitude.toDoubleOrNull() ?: 31.2357,
                    radiusKm.toInt() * 1_000,
                )
            }) { Text("Search location") }
            OutlinedButton(onClick = {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                    useCurrentLocation()
                } else locationPermission.launch(Manifest.permission.ACCESS_FINE_LOCATION)
            }) { Text("Use current") }
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(state.specializations, key = { it.id }) { specialty ->
                FilterChip(
                    selected = specialty.id in state.selectedSpecialties,
                    onClick = { viewModel.toggleSpecialty(specialty.id) },
                    label = { Text(specialty.name) },
                )
            }
        }
        if (showMap) {
            ResultsMap(state.workshops, Modifier.fillMaxSize())
        } else {
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (state.workshops.isEmpty()) item { Text("No approved workshops match every selected specialty in this radius.") }
                items(state.workshops, key = { it.id }) { workshop ->
                    WorkshopCard(workshop) { viewModel.selectWorkshop(workshop) }
                }
            }
        }
    }
}

@Composable
private fun ResultsMap(workshops: List<WorkshopSearchResult>, modifier: Modifier = Modifier) {
    val camera = rememberCameraPositionState()
    GoogleMap(modifier = modifier, cameraPositionState = camera) {
        workshops.forEach { workshop ->
            Marker(
                state = rememberUpdatedMarkerState(LatLng(workshop.latitude, workshop.longitude)),
                title = workshop.name,
                snippet = workshop.address,
            )
        }
    }
}

@Composable
private fun WorkshopCard(workshop: WorkshopSearchResult, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(workshop.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(workshop.address)
            Spacer(Modifier.height(6.dp))
            Text("${"%.1f".format(workshop.distanceMeters / 1000)} km · ★ ${workshop.averageRating} (${workshop.reviewCount})")
            Text("Diagnostic fee: EGP ${workshop.diagnosticFee}")
        }
    }
}

@Composable
private fun WorkshopDialog(workshop: WorkshopSearchResult, state: MainUiState, viewModel: MainViewModel) {
    AlertDialog(
        onDismissRequest = { viewModel.selectWorkshop(null) },
        title = { Text(workshop.name) },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item { Text(workshop.address) }
                if (state.selectedWorkshopSpecialties.isNotEmpty()) {
                    item { Text("Verified specialties", fontWeight = FontWeight.Bold) }
                    items(state.selectedWorkshopSpecialties, key = { it.specializationId }) { submitted ->
                        val name = state.specializations.firstOrNull { it.id == submitted.specializationId }?.name
                            ?: submitted.specializationId
                        Text("• $name")
                    }
                }
                item { Text("Available appointments") }
                items(state.slots.take(12), key = { it.startsAt }) { slot ->
                    OutlinedButton(onClick = { viewModel.book(slot) }, Modifier.fillMaxWidth()) {
                        Text(formatDate(slot.startsAt))
                    }
                }
                if (state.slots.isEmpty()) item { Text("No available slots in the next 14 days.") }
                if (state.selectedWorkshopReviews.isNotEmpty()) {
                    item { Text("Recent reviews", fontWeight = FontWeight.Bold) }
                    items(state.selectedWorkshopReviews.take(5), key = { it.appointmentId }) { review ->
                        Text("${"★".repeat(review.rating)} ${review.body}")
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { viewModel.selectWorkshop(null) }) { Text("Close") } },
    )
}

@Composable
private fun AppointmentsScreen(state: MainUiState, viewModel: MainViewModel) {
    var reviewing by remember { mutableStateOf<Appointment?>(null) }
    reviewing?.let { appointment -> ReviewDialog(appointment, viewModel) { reviewing = null } }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Appointments", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }
        if (state.appointments.isEmpty()) item { Text("You have no appointments yet.") }
        items(state.appointments, key = { it.id }) { appointment ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(formatDate(appointment.startsAt), fontWeight = FontWeight.Bold)
                    AssistChip(onClick = {}, label = { Text(appointment.status.replace('_', ' ')) })
                    Text("EGP ${appointment.diagnosticFee}")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (appointment.status == "confirmed") {
                            OutlinedButton(onClick = { viewModel.cancel(appointment.id, "Cancelled in app") }) { Text("Cancel") }
                            if (appointment.ownerId != state.session.userId || state.session.isAdmin) {
                                OutlinedButton(onClick = { viewModel.complete(appointment.id, false) }) { Text("Complete") }
                            }
                        }
                        if (appointment.status == "completed") Button(onClick = { reviewing = appointment }) { Text("Review") }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewDialog(appointment: Appointment, viewModel: MainViewModel, close: () -> Unit) {
    var rating by remember { mutableIntStateOf(5) }
    var body by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Review service") },
        text = {
            Column {
                Text("Rating: $rating")
                Slider(rating.toFloat(), { rating = it.toInt() }, valueRange = 1f..5f, steps = 3)
                OutlinedTextField(body, { body = it }, label = { Text("Your experience") })
            }
        },
        confirmButton = { Button(onClick = { viewModel.review(appointment.id, rating, body); close() }) { Text("Submit") } },
        dismissButton = { TextButton(onClick = close) { Text("Cancel") } },
    )
}

@Composable
private fun WorkshopScreen(state: MainUiState, viewModel: MainViewModel) {
    var name by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var fee by remember { mutableStateOf("") }
    var workshopLocation by remember { mutableStateOf(LatLng(30.0444, 31.2357)) }
    var weekday by remember { mutableStateOf("0") }
    var start by remember { mutableStateOf("09:00") }
    var end by remember { mutableStateOf("17:00") }
    var slotMinutes by remember { mutableStateOf("60") }
    var capacity by remember { mutableStateOf("1") }
    var closedDate by remember { mutableStateOf("") }
    var closureReason by remember { mutableStateOf("") }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Workshop onboarding", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }
        if (state.createdWorkshop == null) {
            item { OutlinedTextField(name, { name = it }, label = { Text("Workshop name") }, modifier = Modifier.fillMaxWidth()) }
            item { OutlinedTextField(address, { address = it }, label = { Text("Address") }, modifier = Modifier.fillMaxWidth()) }
            item {
                Text("Tap the map to place the workshop pin.")
                GoogleMap(
                    modifier = Modifier.fillMaxWidth().height(220.dp),
                    onMapClick = { workshopLocation = it },
                ) {
                    Marker(state = rememberUpdatedMarkerState(workshopLocation), title = name.ifBlank { "Workshop" })
                }
            }
            item {
                OutlinedTextField(
                    fee,
                    { fee = it },
                    label = { Text("Diagnostic fee (EGP)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item {
                Button(onClick = {
                    viewModel.createWorkshop(
                        name,
                        address,
                        workshopLocation.latitude,
                        workshopLocation.longitude,
                        fee.toDoubleOrNull() ?: 0.0,
                    )
                }) { Text("Create draft") }
            }
        } else {
            item { Text("${state.createdWorkshop.name} · ${state.createdWorkshop.status}", fontWeight = FontWeight.Bold) }
            item { Text("Choose specialties for admin verification:") }
            items(state.specializations, key = { it.id }) { specialty ->
                OutlinedButton(onClick = { viewModel.addSpecialty(specialty.id) }, Modifier.fillMaxWidth()) { Text(specialty.name) }
            }
            item { Text("Weekly availability", fontWeight = FontWeight.Bold) }
            item { OutlinedTextField(weekday, { weekday = it }, label = { Text("Weekday (0 Sun – 6 Sat)") }) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(start, { start = it }, label = { Text("Start HH:mm") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(end, { end = it }, label = { Text("End HH:mm") }, modifier = Modifier.weight(1f))
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(slotMinutes, { slotMinutes = it }, label = { Text("Slot minutes") }, modifier = Modifier.weight(1f))
                    OutlinedTextField(capacity, { capacity = it }, label = { Text("Capacity") }, modifier = Modifier.weight(1f))
                }
            }
            item {
                OutlinedButton(onClick = {
                    viewModel.saveAvailability(
                        weekday.toIntOrNull() ?: 0,
                        start,
                        end,
                        slotMinutes.toIntOrNull() ?: 60,
                        capacity.toIntOrNull() ?: 1,
                    )
                }) { Text("Add weekly rule") }
            }
            item { OutlinedButton(onClick = viewModel::saveDefaultAvailability) { Text("Quick set Sun–Thu, 9:00–17:00") } }
            item { Text("Date closure", fontWeight = FontWeight.Bold) }
            item { OutlinedTextField(closedDate, { closedDate = it }, label = { Text("Date YYYY-MM-DD") }) }
            item { OutlinedTextField(closureReason, { closureReason = it }, label = { Text("Reason") }) }
            item { OutlinedButton(onClick = { viewModel.closeDate(closedDate, closureReason) }) { Text("Close date") } }
            item { Button(onClick = viewModel::submitWorkshop) { Text("Submit for approval") } }
        }
    }
}

@Composable
private fun AdminScreen(state: MainUiState, viewModel: MainViewModel) {
    LaunchedEffect(Unit) { viewModel.loadPending() }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Admin review", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }
        if (state.pendingWorkshops.isEmpty()) item { Text("No workshops await review.") }
        items(state.pendingWorkshops, key = { it.id }) { workshop ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(workshop.name, fontWeight = FontWeight.Bold)
                    Text(workshop.address)
                    state.submittedSpecialties[workshop.id].orEmpty().forEach { submitted ->
                        val name = state.specializations.firstOrNull { it.id == submitted.specializationId }?.name
                            ?: submitted.specializationId
                        Text("$name · ${submitted.status}")
                        if (submitted.status == "pending") {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { viewModel.verifySpecialty(workshop.id, submitted.specializationId, true) }) {
                                    Text("Verify")
                                }
                                TextButton(onClick = { viewModel.verifySpecialty(workshop.id, submitted.specializationId, false) }) {
                                    Text("Reject skill")
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { viewModel.reviewWorkshop(workshop.id, true) }) { Text("Approve") }
                        OutlinedButton(onClick = { viewModel.reviewWorkshop(workshop.id, false) }) { Text("Reject") }
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountScreen(state: MainUiState, viewModel: MainViewModel) {
    var displayName by remember(state.profile?.displayName) { mutableStateOf(state.profile?.displayName.orEmpty()) }
    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Account", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        if (state.session.authenticated) {
            Text("Signed in${if (state.session.isAdmin) " · Administrator" else ""}")
            OutlinedTextField(displayName, { displayName = it }, label = { Text("Display name") })
            Button(onClick = { viewModel.updateProfile(displayName) }) { Text("Save profile") }
            OutlinedButton(onClick = viewModel::signOut) { Text("Sign out") }
        } else {
            Text("Browse freely. Sign in with your phone to book or manage a workshop.")
            Button(onClick = { viewModel.showAuth(true) }) { Text("Sign in") }
        }
    }
}

@Composable
private fun AuthDialog(state: MainUiState, viewModel: MainViewModel) {
    var phone by remember { mutableStateOf("+20") }
    var code by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { viewModel.showAuth(false) },
        title = { Text(if (state.otpSentTo == null) "Sign in to Arabety" else "Verify your phone") },
        text = {
            if (state.otpSentTo == null) {
                OutlinedTextField(phone, { phone = it }, label = { Text("Phone (+20…)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
            } else {
                OutlinedTextField(code, { code = it }, label = { Text("Six-digit code") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            }
        },
        confirmButton = {
            Button(onClick = { if (state.otpSentTo == null) viewModel.requestOtp(phone) else viewModel.verifyOtp(code) }) {
                Text(if (state.otpSentTo == null) "Send code" else "Verify")
            }
        },
        dismissButton = { TextButton(onClick = { viewModel.showAuth(false) }) { Text("Cancel") } },
    )
}

private fun formatDate(value: String): String = runCatching {
    OffsetDateTime.parse(value).format(DateTimeFormatter.ofPattern("EEE, d MMM · h:mm a"))
}.getOrDefault(value)
