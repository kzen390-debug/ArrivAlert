package com.example.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.ArrivAlarmApplication
import com.example.MainActivity
import com.example.R
import com.example.alarm.AlarmActivity
import com.example.data.model.ActiveTripState
import com.example.data.model.AlarmPreferences
import com.example.data.model.DestinationTarget
import com.example.data.model.GpsTrackingTier
import com.example.data.model.TripOutcome
import com.example.data.model.computeGpsTrackingTier
import com.example.data.model.formatDistance
import com.example.data.model.formatEta
import com.example.data.model.formatRadius
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingClient
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.min

class LocationUpdatesService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var fusedLocationClient: FusedLocationProviderClient
    private lateinit var geofencingClient: GeofencingClient
    private lateinit var notificationManager: NotificationManager
    private var locationManager: LocationManager? = null

    private var currentTarget: DestinationTarget? = null
    private var armedAtMillis: Long = 0L
    private var currentGpsTier: GpsTrackingTier = GpsTrackingTier.HIGH_APPROACH
    private var latestPreferences: AlarmPreferences = AlarmPreferences()
    private var hasLoggedCompletion: Boolean = false
    private var snoozeJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var isForegroundStarted: Boolean = false
    private var isNativeLocationActive: Boolean = false

    private var smoothedSpeedMps: Float? = null
    private var lastDistanceMeters: Float? = null
    private var lastAccuracyMeters: Float? = null
    private var lastLatitude: Double? = null
    private var lastLongitude: Double? = null
    private var lastEtaSeconds: Long? = null

    private val nativeLocationListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            handleLocationUpdate(location)
        }

        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit
        override fun onProviderEnabled(provider: String) = Unit
        override fun onProviderDisabled(provider: String) = Unit
    }

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val location = result.lastLocation ?: return
            handleLocationUpdate(location)
        }
    }

    override fun onCreate() {
        super.onCreate()
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)
        geofencingClient = LocationServices.getGeofencingClient(this)
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        locationManager = getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        ensureNotificationChannels()

        serviceScope.launch {
            appContainer().preferencesRepository.preferences.collect { prefs ->
                latestPreferences = prefs
                val target = currentTarget ?: return@collect
                val state = appContainer().tripTrackingRepository.tripState.value
                if (state is ActiveTripState.Armed) {
                    val desiredTier = computeGpsTrackingTier(
                        distanceMeters = lastDistanceMeters,
                        radiusMeters = target.radiusMeters,
                        batteryEfficientMode = prefs.batteryEfficientMode
                    )
                    if (desiredTier != currentGpsTier) {
                        currentGpsTier = desiredTier
                        requestTieredLocationUpdates(desiredTier)
                        appContainer().tripTrackingRepository.updateState(
                            state.copy(gpsTier = desiredTier)
                        )
                    }
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val lat = intent.getDoubleExtra(EXTRA_LAT, Double.NaN)
                val lng = intent.getDoubleExtra(EXTRA_LNG, Double.NaN)
                if (lat.isNaN() || lng.isNaN()) {
                    ensureForegroundThenStopSelf()
                    return START_NOT_STICKY
                }
                val savedId = if (intent.hasExtra(EXTRA_SAVED_ID)) {
                    intent.getLongExtra(EXTRA_SAVED_ID, -1L).takeIf { it > 0L }
                } else {
                    null
                }
                val target = DestinationTarget(
                    name = intent.getStringExtra(EXTRA_NAME).orEmpty().ifBlank { "Destination" },
                    address = intent.getStringExtra(EXTRA_ADDRESS).orEmpty(),
                    latitude = lat,
                    longitude = lng,
                    radiusMeters = intent.getIntExtra(EXTRA_RADIUS, 500).coerceIn(200, 5000),
                    savedDestinationId = savedId
                )
                startTrackingTrip(target)
            }
            ACTION_GEOFENCE_TRIGGERED -> {
                if (currentTarget == null) {
                    ensureForegroundThenStopSelf()
                } else {
                    handleGeofenceBackupTrigger()
                }
            }
            ACTION_SNOOZE -> {
                if (currentTarget == null) {
                    ensureForegroundThenStopSelf()
                } else {
                    snoozeActiveAlarm()
                }
            }
            ACTION_DISMISS -> dismissActiveAlarm()
            ACTION_STOP -> cancelAndStopService()
            else -> ensureForegroundThenStopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        isForegroundStarted = false
        appContainer().tripTrackingRepository.setServiceRunning(false)
        stopLocationUpdates()
        removeGeofenceBackup()
        snoozeJob?.cancel()
        appContainer().alarmMediaController.stopAlarm()
        releaseWakeLock()
        serviceScope.cancel()
    }

    private fun appContainer() = (application as ArrivAlarmApplication).container

    private fun ensureForegroundThenStopSelf() {
        if (!isForegroundStarted) {
            val fallbackNotification = buildTrackingNotification(
                title = getString(R.string.app_name),
                content = getString(R.string.gps_waiting)
            )
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ServiceCompat.startForeground(
                        this,
                        TRACKING_NOTIFICATION_ID,
                        fallbackNotification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MANIFEST
                    )
                } else {
                    startForeground(TRACKING_NOTIFICATION_ID, fallbackNotification)
                }
                isForegroundStarted = true
            }
        }
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
        isForegroundStarted = false
        appContainer().tripTrackingRepository.setServiceRunning(false)
        appContainer().tripTrackingRepository.updateState(ActiveTripState.Idle)
        stopSelf()
    }

    private fun startTrackingTrip(target: DestinationTarget) {
        if (!hasLocationPermission()) {
            ensureForegroundThenStopSelf()
            return
        }

        snoozeJob?.cancel()
        appContainer().alarmMediaController.stopAlarm()
        notificationManager.cancel(ALARM_NOTIFICATION_ID)

        currentTarget = target
        armedAtMillis = System.currentTimeMillis()
        hasLoggedCompletion = false
        smoothedSpeedMps = null
        lastDistanceMeters = null
        lastAccuracyMeters = null
        lastLatitude = null
        lastLongitude = null
        lastEtaSeconds = null

        val initialTier = computeGpsTrackingTier(
            distanceMeters = null,
            radiusMeters = target.radiusMeters,
            batteryEfficientMode = latestPreferences.batteryEfficientMode
        )
        currentGpsTier = initialTier

        appContainer().tripTrackingRepository.updateState(
            ActiveTripState.Armed(
                target = target,
                gpsTier = initialTier,
                armedAtMillis = armedAtMillis
            )
        )

        val initialNotification = buildTrackingNotification(
            title = getString(R.string.notif_tracking_title, target.name),
            content = getString(R.string.notif_tracking_waiting, formatRadius(target.radiusMeters))
        )

        val startedForeground = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceCompat.startForeground(
                    this,
                    TRACKING_NOTIFICATION_ID,
                    initialNotification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
                )
            } else {
                startForeground(TRACKING_NOTIFICATION_ID, initialNotification)
            }
        }.isSuccess

        if (!startedForeground) {
            appContainer().tripTrackingRepository.setServiceRunning(false)
            appContainer().tripTrackingRepository.updateState(ActiveTripState.Idle)
            stopSelf()
            return
        }

        isForegroundStarted = true
        appContainer().tripTrackingRepository.setServiceRunning(true)
        registerGeofenceBackup(target)
        requestTieredLocationUpdates(initialTier)
    }

    private fun handleLocationUpdate(location: Location) {
        val target = currentTarget ?: return
        val currentState = appContainer().tripTrackingRepository.tripState.value
        if (currentState is ActiveTripState.Ringing) {
            return
        }

        val distanceArray = FloatArray(1)
        Location.distanceBetween(
            location.latitude,
            location.longitude,
            target.latitude,
            target.longitude,
            distanceArray
        )
        val distanceMeters = distanceArray[0]
        val accuracy = if (location.hasAccuracy()) location.accuracy else 0f

        lastDistanceMeters = distanceMeters
        lastAccuracyMeters = accuracy
        lastLatitude = location.latitude
        lastLongitude = location.longitude

        if (location.hasSpeed()) {
            val rawSpeed = location.speed.coerceAtLeast(0f)
            smoothedSpeedMps = smoothedSpeedMps?.let { prev ->
                prev * 0.65f + rawSpeed * 0.35f
            } ?: rawSpeed
        }

        val activeSpeed = smoothedSpeedMps
        val etaSeconds = if (activeSpeed != null && activeSpeed >= 0.8f) {
            (distanceMeters / activeSpeed).toLong().coerceAtLeast(1L)
        } else {
            null
        }
        lastEtaSeconds = etaSeconds

        if (currentState is ActiveTripState.Snoozed) {
            appContainer().tripTrackingRepository.updateState(
                currentState.copy(
                    currentDistanceMeters = distanceMeters,
                    currentLatitude = location.latitude,
                    currentLongitude = location.longitude
                )
            )
            return
        }

        val desiredTier = computeGpsTrackingTier(
            distanceMeters = distanceMeters,
            radiusMeters = target.radiusMeters,
            batteryEfficientMode = latestPreferences.batteryEfficientMode
        )
        if (desiredTier != currentGpsTier) {
            currentGpsTier = desiredTier
            requestTieredLocationUpdates(desiredTier)
        }

        appContainer().tripTrackingRepository.updateState(
            ActiveTripState.Armed(
                target = target,
                currentDistanceMeters = distanceMeters,
                accuracyMeters = accuracy,
                currentLatitude = location.latitude,
                currentLongitude = location.longitude,
                speedMetersPerSecond = activeSpeed,
                etaSeconds = etaSeconds,
                gpsTier = desiredTier,
                armedAtMillis = armedAtMillis
            )
        )

        val etaSuffix = if (etaSeconds != null) " • ${formatEta(etaSeconds)}" else ""
        val updatedNotif = buildTrackingNotification(
            title = getString(R.string.notif_tracking_title, target.name),
            content = "${
                getString(
                    R.string.notif_tracking_distance,
                    formatDistance(distanceMeters),
                    formatRadius(target.radiusMeters)
                )
            }$etaSuffix • ${desiredTier.label}"
        )
        notificationManager.notify(TRACKING_NOTIFICATION_ID, updatedNotif)

        serviceScope.launch {
            val prefs = appContainer().preferencesRepository.preferences.first()
            latestPreferences = prefs
            val buffer = if (prefs.accuracyBufferEnabled) min(accuracy * 0.5f, 75f) else 0f
            val effectiveRadius = target.radiusMeters + buffer
            if (distanceMeters <= effectiveRadius) {
                triggerArrivalAlarm(target, distanceMeters, prefs)
            }
        }
    }

    private fun handleGeofenceBackupTrigger() {
        val target = currentTarget ?: return
        val currentState = appContainer().tripTrackingRepository.tripState.value
        if (currentState !is ActiveTripState.Armed) return

        val estimatedDistance = lastDistanceMeters ?: target.radiusMeters.toFloat()
        serviceScope.launch {
            val prefs = appContainer().preferencesRepository.preferences.first()
            latestPreferences = prefs
            triggerArrivalAlarm(target, estimatedDistance, prefs)
        }
    }

    private fun triggerArrivalAlarm(
        target: DestinationTarget,
        arrivedDistanceMeters: Float,
        prefs: AlarmPreferences
    ) {
        val currentState = appContainer().tripTrackingRepository.tripState.value
        if (currentState is ActiveTripState.Ringing) return

        stopLocationUpdates()
        acquireShortWakeLock()

        appContainer().tripTrackingRepository.updateState(
            ActiveTripState.Ringing(
                target = target,
                arrivedDistanceMeters = arrivedDistanceMeters
            )
        )

        if (!hasLoggedCompletion) {
            hasLoggedCompletion = true
            serviceScope.launch {
                appContainer().destinationRepository.logTripOutcome(
                    target = target,
                    armedAtMillis = armedAtMillis,
                    outcome = TripOutcome.TRIGGERED
                )
            }
        }

        appContainer().alarmMediaController.startAlarm(prefs)
        postFullScreenAlarmNotification(target, arrivedDistanceMeters)
    }

    @SuppressLint("MissingPermission")
    private fun snoozeActiveAlarm() {
        val target = currentTarget ?: run {
            stopSelf()
            return
        }
        appContainer().alarmMediaController.stopAlarm()
        notificationManager.cancel(ALARM_NOTIFICATION_ID)
        releaseWakeLock()

        serviceScope.launch {
            val prefs = appContainer().preferencesRepository.preferences.first()
            latestPreferences = prefs
            val snoozeMillis = prefs.snoozeMinutes * 60_000L
            val snoozeUntil = System.currentTimeMillis() + snoozeMillis

            appContainer().tripTrackingRepository.updateState(
                ActiveTripState.Snoozed(
                    target = target,
                    snoozeUntilMillis = snoozeUntil,
                    currentDistanceMeters = lastDistanceMeters,
                    currentLatitude = lastLatitude,
                    currentLongitude = lastLongitude
                )
            )

            val snoozeText = "${prefs.snoozeMinutes} min"
            notificationManager.notify(
                TRACKING_NOTIFICATION_ID,
                buildTrackingNotification(
                    title = getString(R.string.notif_snoozed_title, snoozeText),
                    content = getString(R.string.notif_snoozed_body)
                )
            )

            // Keep low-power location updates flowing during snooze
            requestTieredLocationUpdates(GpsTrackingTier.BALANCED_MID)

            snoozeJob?.cancel()
            snoozeJob = launch {
                delay(snoozeMillis)
                hasLoggedCompletion = false
                val rearmTier = computeGpsTrackingTier(
                    distanceMeters = lastDistanceMeters,
                    radiusMeters = target.radiusMeters,
                    batteryEfficientMode = latestPreferences.batteryEfficientMode
                )
                currentGpsTier = rearmTier
                appContainer().tripTrackingRepository.updateState(
                    ActiveTripState.Armed(
                        target = target,
                        currentDistanceMeters = lastDistanceMeters,
                        accuracyMeters = lastAccuracyMeters,
                        currentLatitude = lastLatitude,
                        currentLongitude = lastLongitude,
                        speedMetersPerSecond = smoothedSpeedMps,
                        etaSeconds = lastEtaSeconds,
                        gpsTier = rearmTier,
                        armedAtMillis = armedAtMillis
                    )
                )
                requestTieredLocationUpdates(rearmTier)

                if (hasLocationPermission()) {
                    runCatching {
                        fusedLocationClient.lastLocation.addOnSuccessListener { latest ->
                            if (latest != null) {
                                handleLocationUpdate(latest)
                            } else {
                                checkLastKnownDistanceForRearm(target)
                            }
                        }.addOnFailureListener {
                            checkLastKnownDistanceForRearm(target)
                        }
                    }.onFailure {
                        checkLastKnownDistanceForRearm(target)
                    }
                }
            }
        }
    }

    private fun checkLastKnownDistanceForRearm(target: DestinationTarget) {
        val dist = lastDistanceMeters
        if (dist != null && dist <= target.radiusMeters) {
            serviceScope.launch {
                val latestPrefs = appContainer().preferencesRepository.preferences.first()
                triggerArrivalAlarm(target, dist, latestPrefs)
            }
        }
    }

    private fun dismissActiveAlarm() {
        appContainer().alarmMediaController.stopAlarm()
        notificationManager.cancel(ALARM_NOTIFICATION_ID)
        removeGeofenceBackup()
        releaseWakeLock()
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
        isForegroundStarted = false
        appContainer().tripTrackingRepository.setServiceRunning(false)
        appContainer().tripTrackingRepository.updateState(ActiveTripState.Idle)
        stopSelf()
    }

    private fun cancelAndStopService() {
        val target = currentTarget
        if (target != null && !hasLoggedCompletion) {
            hasLoggedCompletion = true
            serviceScope.launch {
                appContainer().destinationRepository.logTripOutcome(
                    target = target,
                    armedAtMillis = armedAtMillis,
                    outcome = TripOutcome.CANCELLED
                )
            }
        }
        appContainer().alarmMediaController.stopAlarm()
        notificationManager.cancel(ALARM_NOTIFICATION_ID)
        removeGeofenceBackup()
        releaseWakeLock()
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
        isForegroundStarted = false
        appContainer().tripTrackingRepository.setServiceRunning(false)
        appContainer().tripTrackingRepository.updateState(ActiveTripState.Idle)
        stopSelf()
    }

    @SuppressLint("MissingPermission")
    private fun registerGeofenceBackup(target: DestinationTarget) {
        if (!hasLocationPermission()) return
        val geofence = Geofence.Builder()
            .setRequestId(GEOFENCE_REQUEST_ID)
            .setCircularRegion(
                target.latitude,
                target.longitude,
                target.radiusMeters.toFloat().coerceAtLeast(100f)
            )
            .setExpirationDuration(Geofence.NEVER_EXPIRE)
            .setTransitionTypes(Geofence.GEOFENCE_TRANSITION_ENTER or Geofence.GEOFENCE_TRANSITION_DWELL)
            .setLoiteringDelay(5_000)
            .setNotificationResponsiveness(5_000)
            .build()

        val request = GeofencingRequest.Builder()
            .setInitialTrigger(GeofencingRequest.INITIAL_TRIGGER_ENTER)
            .addGeofence(geofence)
            .build()

        runCatching {
            geofencingClient.addGeofences(request, getGeofencePendingIntent())
        }
    }

    private fun removeGeofenceBackup() {
        runCatching {
            geofencingClient.removeGeofences(getGeofencePendingIntent())
        }
    }

    private fun getGeofencePendingIntent(): PendingIntent {
        val intent = Intent(this, GeofenceBroadcastReceiver::class.java)
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        return PendingIntent.getBroadcast(this, 301, intent, flags)
    }

    private fun requestTieredLocationUpdates(tier: GpsTrackingTier) {
        if (!hasLocationPermission()) return
        stopLocationUpdates()

        val priority = if (tier.isHighAccuracy) {
            Priority.PRIORITY_HIGH_ACCURACY
        } else {
            Priority.PRIORITY_BALANCED_POWER_ACCURACY
        }

        val request = LocationRequest.Builder(priority, tier.intervalMillis)
            .setMinUpdateIntervalMillis(tier.minUpdateIntervalMillis)
            .setWaitForAccurateLocation(false)
            .build()

        runCatching {
            fusedLocationClient.requestLocationUpdates(
                request,
                locationCallback,
                Looper.getMainLooper()
            ).addOnFailureListener {
                startNativeLocationFallback(tier)
            }
        }.onFailure {
            startNativeLocationFallback(tier)
        }
    }

    @SuppressLint("MissingPermission")
    private fun startNativeLocationFallback(tier: GpsTrackingTier) {
        if (!hasLocationPermission()) return
        val manager = locationManager ?: return
        runCatching {
            val provider = when {
                tier.isHighAccuracy && manager.isProviderEnabled(LocationManager.GPS_PROVIDER) ->
                    LocationManager.GPS_PROVIDER
                manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ->
                    LocationManager.NETWORK_PROVIDER
                manager.isProviderEnabled(LocationManager.GPS_PROVIDER) ->
                    LocationManager.GPS_PROVIDER
                else -> null
            } ?: return
            manager.requestLocationUpdates(
                provider,
                tier.intervalMillis,
                5f,
                nativeLocationListener,
                Looper.getMainLooper()
            )
            isNativeLocationActive = true
        }
    }

    private fun stopLocationUpdates() {
        runCatching {
            fusedLocationClient.removeLocationUpdates(locationCallback)
        }
        if (isNativeLocationActive) {
            runCatching {
                locationManager?.removeUpdates(nativeLocationListener)
            }
            isNativeLocationActive = false
        }
    }

    private fun buildTrackingNotification(title: String, content: String): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            100,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopPendingIntent = PendingIntent.getService(
            this,
            101,
            Intent(this, LocationUpdatesService::class.java).apply {
                action = ACTION_STOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_TRACKING_ID)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle(title)
            .setContentText(content)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(openAppIntent)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                getString(R.string.disarm_alarm),
                stopPendingIntent
            )
            .build()
    }

    private fun postFullScreenAlarmNotification(
        target: DestinationTarget,
        arrivedDistanceMeters: Float
    ) {
        val fullScreenIntent = Intent(this, AlarmActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(AlarmActivity.EXTRA_DEST_NAME, target.name)
            putExtra(AlarmActivity.EXTRA_DEST_ADDRESS, target.address)
        }
        val fullScreenPendingIntent = PendingIntent.getActivity(
            this,
            200,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissPendingIntent = PendingIntent.getService(
            this,
            201,
            Intent(this, LocationUpdatesService::class.java).apply { action = ACTION_DISMISS },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ALARM_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(getString(R.string.alarm_waking_label))
            .setContentText(
                "${target.name} • ${
                    getString(R.string.alarm_arrived_distance, formatDistance(arrivedDistanceMeters))
                }"
            )
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .setContentIntent(fullScreenPendingIntent)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                getString(R.string.alarm_dismiss),
                dismissPendingIntent
            )
            .build()

        notificationManager.notify(ALARM_NOTIFICATION_ID, notification)

        runCatching {
            startActivity(fullScreenIntent)
        }
    }

    private fun ensureNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val trackingChannel = NotificationChannel(
                CHANNEL_TRACKING_ID,
                getString(R.string.notif_tracking_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notif_tracking_channel_desc)
                setShowBadge(false)
            }

            val alarmChannel = NotificationChannel(
                CHANNEL_ALARM_ID,
                getString(R.string.notif_alarm_channel_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = getString(R.string.notif_alarm_channel_desc)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setBypassDnd(true)
                enableVibration(false)
                setSound(null, null)
            }

            notificationManager.createNotificationChannel(trackingChannel)
            notificationManager.createNotificationChannel(alarmChannel)
        }
    }

    private fun hasLocationPermission(): Boolean {
        val fine = ActivityCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ActivityCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    private fun acquireShortWakeLock() {
        releaseWakeLock()
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        wakeLock = pm.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "ArrivAlarm::ArrivalWakeLock"
        ).apply {
            acquire(60_000L)
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        }
        wakeLock = null
    }

    companion object {
        const val ACTION_START = "com.example.action.START_LOCATION_UPDATES"
        const val ACTION_STOP = "com.example.action.STOP_LOCATION_UPDATES"
        const val ACTION_SNOOZE = "com.example.action.SNOOZE_ALARM"
        const val ACTION_DISMISS = "com.example.action.DISMISS_ALARM"
        const val ACTION_GEOFENCE_TRIGGERED = "com.example.action.GEOFENCE_TRIGGERED"

        const val EXTRA_NAME = "extra_name"
        const val EXTRA_ADDRESS = "extra_address"
        const val EXTRA_LAT = "extra_lat"
        const val EXTRA_LNG = "extra_lng"
        const val EXTRA_RADIUS = "extra_radius"
        const val EXTRA_SAVED_ID = "extra_saved_id"

        private const val GEOFENCE_REQUEST_ID = "arrivalarm_active_destination"
        private const val CHANNEL_TRACKING_ID = "proximity_tracking_channel"
        private const val CHANNEL_ALARM_ID = "arrival_alarm_channel"
        private const val TRACKING_NOTIFICATION_ID = 4101
        private const val ALARM_NOTIFICATION_ID = 4102
    }
}
