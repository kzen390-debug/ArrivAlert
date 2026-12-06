package com.example.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.local.SavedDestinationEntity
import com.example.data.local.ScheduledTripEntity
import com.example.data.local.TripAlarmLogEntity
import com.example.data.model.ActiveTripState
import com.example.data.model.AlarmPreferences
import com.example.data.model.AppThemeMode
import com.example.data.model.DestinationTarget
import com.example.data.model.MapProvider
import com.example.data.model.PlacePredictionItem
import com.example.data.model.VibrationPattern
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(
    application: Application,
    private val container: AppContainer
) : AndroidViewModel(application) {

    val preferences: StateFlow<AlarmPreferences> = container.preferencesRepository.preferences
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = AlarmPreferences()
        )

    val savedDestinations: StateFlow<List<SavedDestinationEntity>> =
        container.destinationRepository.savedDestinations.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val scheduledTrips: StateFlow<List<ScheduledTripEntity>> =
        container.scheduleRepository.scheduledTrips.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val tripLogs: StateFlow<List<TripAlarmLogEntity>> =
        container.destinationRepository.tripLogs.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val tripState: StateFlow<ActiveTripState> = container.tripTrackingRepository.tripState

    val isPreviewPlaying: StateFlow<Boolean> = container.alarmMediaController.isPreviewPlaying

    val isMapsApiKeyConfigured: Boolean
        get() = container.placesAndGeocodingRepository.isApiKeyConfigured

    private val _selectedTarget = MutableStateFlow<DestinationTarget?>(null)
    val selectedTarget: StateFlow<DestinationTarget?> = _selectedTarget.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _predictions = MutableStateFlow<List<PlacePredictionItem>>(emptyList())
    val predictions: StateFlow<List<PlacePredictionItem>> = _predictions.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private val _isResolvingPin = MutableStateFlow(false)
    val isResolvingPin: StateFlow<Boolean> = _isResolvingPin.asStateFlow()

    private val _userLocation = MutableStateFlow<LatLng?>(null)
    val userLocation: StateFlow<LatLng?> = _userLocation.asStateFlow()

    private val _cameraFocusEvent = MutableSharedFlow<LatLng>(extraBufferCapacity = 4)
    val cameraFocusEvent: SharedFlow<LatLng> = _cameraFocusEvent.asSharedFlow()

    private val _snackbarMessage = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarMessage: SharedFlow<String> = _snackbarMessage.asSharedFlow()

    private var searchJob: Job? = null

    init {
        refreshUserLocation(application)
    }

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
        searchJob?.cancel()
        if (query.trim().length < 2) {
            _predictions.value = emptyList()
            _isSearching.value = false
            return
        }

        searchJob = viewModelScope.launch {
            delay(280L)
            _isSearching.value = true
            val result = container.placesAndGeocodingRepository.searchPlaces(
                query = query,
                biasLocation = _userLocation.value,
                mapProvider = preferences.value.mapProvider
            )
            _isSearching.value = false
            result.onSuccess { list ->
                _predictions.value = list
            }.onFailure { error ->
                _predictions.value = emptyList()
                _snackbarMessage.tryEmit(error.localizedMessage ?: "Place search failed")
            }
        }
    }

    fun clearSearch() {
        searchJob?.cancel()
        _searchQuery.value = ""
        _predictions.value = emptyList()
        _isSearching.value = false
    }

    fun selectPrediction(prediction: PlacePredictionItem) {
        viewModelScope.launch {
            _isSearching.value = true
            val radius = preferences.value.defaultRadiusMeters
            val result = container.placesAndGeocodingRepository.fetchPlaceTarget(
                placeId = prediction.placeId,
                defaultRadiusMeters = radius
            )
            _isSearching.value = false
            result.onSuccess { target ->
                _selectedTarget.value = target
                _searchQuery.value = target.name
                _predictions.value = emptyList()
                _cameraFocusEvent.tryEmit(LatLng(target.latitude, target.longitude))
            }.onFailure { error ->
                _snackbarMessage.tryEmit(error.localizedMessage ?: "Could not load place details")
            }
        }
    }

    fun onMapPinSelected(latLng: LatLng) {
        if (tripState.value !is ActiveTripState.Idle) return
        viewModelScope.launch {
            _isResolvingPin.value = true
            val radius = _selectedTarget.value?.radiusMeters ?: preferences.value.defaultRadiusMeters
            val target = container.placesAndGeocodingRepository.reverseGeocode(
                latLng = latLng,
                defaultRadiusMeters = radius
            )
            _selectedTarget.value = target
            _predictions.value = emptyList()
            _isResolvingPin.value = false
        }
    }

    fun updateTargetRadius(radiusMeters: Int) {
        val clamped = radiusMeters.coerceIn(200, 5000)
        _selectedTarget.value = _selectedTarget.value?.copy(radiusMeters = clamped)
    }

    fun clearSelectedTarget() {
        _selectedTarget.value = null
    }

    fun saveCurrentTarget(customName: String) {
        val target = _selectedTarget.value ?: return
        val label = customName.trim().ifBlank { target.name }
        viewModelScope.launch {
            val id = container.destinationRepository.saveDestination(
                name = label,
                address = target.address,
                latitude = target.latitude,
                longitude = target.longitude,
                defaultRadiusMeters = target.radiusMeters
            )
            _selectedTarget.value = target.copy(name = label, savedDestinationId = id)
            _snackbarMessage.tryEmit("Saved \"$label\" to your stops")
        }
    }

    fun loadSavedDestination(entity: SavedDestinationEntity) {
        val target = DestinationTarget(
            name = entity.name,
            address = entity.address,
            latitude = entity.latitude,
            longitude = entity.longitude,
            radiusMeters = entity.defaultRadiusMeters,
            savedDestinationId = entity.id
        )
        _selectedTarget.value = target
        _searchQuery.value = entity.name
        _predictions.value = emptyList()
        _cameraFocusEvent.tryEmit(LatLng(entity.latitude, entity.longitude))
    }

    fun armCurrentTarget(context: Context) {
        val target = _selectedTarget.value ?: return
        armTargetInternal(context, target)
    }

    fun armSavedDestination(context: Context, entity: SavedDestinationEntity) {
        val target = DestinationTarget(
            name = entity.name,
            address = entity.address,
            latitude = entity.latitude,
            longitude = entity.longitude,
            radiusMeters = entity.defaultRadiusMeters,
            savedDestinationId = entity.id
        )
        _selectedTarget.value = target
        _cameraFocusEvent.tryEmit(LatLng(entity.latitude, entity.longitude))
        armTargetInternal(context, target)
    }

    fun armScheduledTrip(context: Context, schedule: ScheduledTripEntity) {
        val target = DestinationTarget(
            name = schedule.destinationName,
            address = schedule.address,
            latitude = schedule.latitude,
            longitude = schedule.longitude,
            radiusMeters = schedule.radiusMeters,
            savedDestinationId = schedule.savedDestinationId
        )
        _selectedTarget.value = target
        _cameraFocusEvent.tryEmit(LatLng(schedule.latitude, schedule.longitude))
        armTargetInternal(context, target)
    }

    fun saveScheduledTrip(entity: ScheduledTripEntity) {
        viewModelScope.launch {
            container.scheduleRepository.saveSchedule(entity)
            val label = entity.label.ifBlank { entity.destinationName }
            _snackbarMessage.tryEmit("Scheduled \"$label\"")
        }
    }

    fun toggleScheduledTrip(id: Long, enabled: Boolean) {
        viewModelScope.launch {
            container.scheduleRepository.setEnabled(id, enabled)
        }
    }

    fun deleteScheduledTrip(id: Long) {
        viewModelScope.launch {
            container.scheduleRepository.deleteSchedule(id)
            _snackbarMessage.tryEmit("Schedule removed")
        }
    }

    private fun armTargetInternal(context: Context, target: DestinationTarget) {
        if (!hasLocationPermission(context)) {
            _snackbarMessage.tryEmit("Location permission is required to arm proximity alarm")
            return
        }
        val startResult = container.tripTrackingRepository.startTracking(context, target)
        if (startResult.isFailure) {
            _snackbarMessage.tryEmit(
                "Unable to start background tracking. Check location and notification permissions."
            )
            return
        }
        viewModelScope.launch {
            target.savedDestinationId?.let { id ->
                container.destinationRepository.touchLastUsed(id, target.radiusMeters)
            }
        }
    }

    fun showMessage(message: String) {
        _snackbarMessage.tryEmit(message)
    }

    fun disarmAlarm(context: Context) {
        container.tripTrackingRepository.stopTracking(context)
    }

    fun snoozeAlarm(context: Context) {
        container.tripTrackingRepository.snoozeAlarm(context)
    }

    fun dismissAlarm(context: Context) {
        container.tripTrackingRepository.dismissAlarm(context)
    }

    fun togglePinDestination(entity: SavedDestinationEntity) {
        viewModelScope.launch {
            container.destinationRepository.setPinned(entity.id, !entity.isPinned)
        }
    }

    fun deleteDestination(id: Long) {
        viewModelScope.launch {
            container.destinationRepository.deleteDestination(id)
            if (_selectedTarget.value?.savedDestinationId == id) {
                _selectedTarget.value = _selectedTarget.value?.copy(savedDestinationId = null)
            }
        }
    }

    fun clearTripHistory() {
        viewModelScope.launch {
            container.destinationRepository.clearHistory()
            _snackbarMessage.tryEmit("Arrival log cleared")
        }
    }

    @SuppressLint("MissingPermission")
    fun refreshUserLocation(context: Context, centerCamera: Boolean = false) {
        if (!hasLocationPermission(context)) return
        val fusedResult = runCatching {
            val client = LocationServices.getFusedLocationProviderClient(context)
            client.lastLocation.addOnSuccessListener { lastLoc ->
                if (lastLoc != null) {
                    applyResolvedUserLocation(lastLoc.latitude, lastLoc.longitude, centerCamera)
                } else {
                    val tokenSource = CancellationTokenSource()
                    client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, tokenSource.token)
                        .addOnSuccessListener { currentLoc ->
                            if (currentLoc != null) {
                                applyResolvedUserLocation(
                                    currentLoc.latitude,
                                    currentLoc.longitude,
                                    centerCamera
                                )
                            } else {
                                fallbackToNativeLastLocation(context, centerCamera)
                            }
                        }
                        .addOnFailureListener {
                            fallbackToNativeLastLocation(context, centerCamera)
                        }
                }
            }.addOnFailureListener {
                fallbackToNativeLastLocation(context, centerCamera)
            }
        }
        if (fusedResult.isFailure) {
            fallbackToNativeLastLocation(context, centerCamera)
        }
    }

    private fun applyResolvedUserLocation(
        latitude: Double,
        longitude: Double,
        centerCamera: Boolean
    ) {
        val latLng = LatLng(latitude, longitude)
        _userLocation.value = latLng
        if (centerCamera) {
            _cameraFocusEvent.tryEmit(latLng)
        }
    }

    @SuppressLint("MissingPermission")
    private fun fallbackToNativeLastLocation(context: Context, centerCamera: Boolean) {
        val resolved: Location? = runCatching {
            val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                ?: return@runCatching null
            listOf(
                LocationManager.GPS_PROVIDER,
                LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER
            ).mapNotNull { provider ->
                runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
            }.maxByOrNull { it.time }
        }.getOrNull()

        if (resolved != null) {
            applyResolvedUserLocation(resolved.latitude, resolved.longitude, centerCamera)
        } else if (centerCamera) {
            _snackbarMessage.tryEmit("Waiting for GPS signal. Check that device location is enabled.")
        }
    }

    fun hasLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun hasBackgroundLocationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_BACKGROUND_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            hasLocationPermission(context)
        }
    }

    fun canScheduleExactAlarms(): Boolean {
        return container.tripScheduleManager.canScheduleExactAlarms()
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun setDefaultRadiusMeters(radius: Int) {
        viewModelScope.launch { container.preferencesRepository.setDefaultRadiusMeters(radius) }
    }

    fun setVibrationPattern(pattern: VibrationPattern) {
        viewModelScope.launch {
            container.preferencesRepository.setVibrationPattern(pattern)
        }
        container.alarmMediaController.playVibrationSample(pattern)
    }

    fun toggleAlarmPreview() {
        container.alarmMediaController.togglePreview(preferences.value)
    }

    fun stopAlarmPreview() {
        container.alarmMediaController.stopPreview()
    }

    fun setGradualVolumeRamp(enabled: Boolean) {
        viewModelScope.launch { container.preferencesRepository.setGradualVolumeRamp(enabled) }
    }

    fun setHeadphoneAware(enabled: Boolean) {
        viewModelScope.launch { container.preferencesRepository.setHeadphoneAware(enabled) }
    }

    fun setAccuracyBufferEnabled(enabled: Boolean) {
        viewModelScope.launch { container.preferencesRepository.setAccuracyBufferEnabled(enabled) }
    }

    fun setBatteryEfficientMode(enabled: Boolean) {
        viewModelScope.launch { container.preferencesRepository.setBatteryEfficientMode(enabled) }
    }

    fun setSnoozeMinutes(minutes: Int) {
        viewModelScope.launch { container.preferencesRepository.setSnoozeMinutes(minutes) }
    }

    fun setRingtone(uri: String?, title: String) {
        viewModelScope.launch { container.preferencesRepository.setRingtone(uri, title) }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { container.preferencesRepository.setThemeMode(mode) }
    }

    fun setMapProvider(provider: MapProvider) {
        viewModelScope.launch { container.preferencesRepository.setMapProvider(provider) }
    }

    class Factory(
        private val application: Application,
        private val container: AppContainer
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(application, container) as T
        }
    }
}
