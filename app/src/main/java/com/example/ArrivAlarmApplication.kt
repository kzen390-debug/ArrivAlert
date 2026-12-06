package com.example

import android.app.Application
import android.content.Context
import com.example.alarm.AlarmMediaController
import com.example.data.local.ArrivAlarmDatabase
import com.example.data.local.PreferencesRepository
import com.example.data.repository.DestinationRepository
import com.example.data.repository.PlacesAndGeocodingRepository
import com.example.data.repository.RoutingRepository
import com.example.data.repository.ScheduleRepository
import com.example.data.repository.TripTrackingRepository
import com.example.schedule.TripScheduleManager
import org.osmdroid.config.Configuration
import java.io.File

class ArrivAlarmApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        configureOsmdroidOnce()
        container = AppContainer(this)
    }

    private fun configureOsmdroidOnce() {
        runCatching {
            val prefs = getSharedPreferences("osmdroid_prefs", Context.MODE_PRIVATE)
            val baseDir = File(cacheDir, "osmdroid").apply { mkdirs() }
            val tileCacheDir = File(baseDir, "tiles").apply { mkdirs() }
            Configuration.getInstance().apply {
                load(applicationContext, prefs)
                userAgentValue = "ArrivAlarm/${BuildConfig.VERSION_NAME} ($packageName)"
                osmdroidBasePath = baseDir
                osmdroidTileCache = tileCacheDir
                isDebugMode = false
                isDebugTileProviders = false
                isDebugMapView = false
                isDebugMapTileDownloader = false
            }
        }
    }
}

class AppContainer(application: Application) {
    private val database: ArrivAlarmDatabase by lazy {
        ArrivAlarmDatabase.getInstance(application)
    }

    val preferencesRepository: PreferencesRepository by lazy {
        PreferencesRepository(application)
    }

    val destinationRepository: DestinationRepository by lazy {
        DestinationRepository(
            savedDestinationDao = database.savedDestinationDao(),
            tripAlarmLogDao = database.tripAlarmLogDao()
        )
    }

    val tripScheduleManager: TripScheduleManager by lazy {
        TripScheduleManager(application)
    }

    val scheduleRepository: ScheduleRepository by lazy {
        ScheduleRepository(
            scheduledTripDao = database.scheduledTripDao(),
            scheduleManager = tripScheduleManager
        )
    }

    val placesAndGeocodingRepository: PlacesAndGeocodingRepository by lazy {
        PlacesAndGeocodingRepository(
            context = application,
            savedDestinationDao = database.savedDestinationDao(),
            tripAlarmLogDao = database.tripAlarmLogDao(),
            cachedPlaceDao = database.cachedPlaceDao()
        )
    }

    val routingRepository: RoutingRepository by lazy {
        RoutingRepository(application)
    }

    val alarmMediaController: AlarmMediaController by lazy {
        AlarmMediaController(application)
    }

    val tripTrackingRepository: TripTrackingRepository by lazy {
        TripTrackingRepository(alarmMediaController)
    }
}
