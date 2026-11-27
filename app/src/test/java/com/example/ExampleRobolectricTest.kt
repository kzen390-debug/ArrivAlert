package com.example

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.ActiveTripState
import com.example.data.model.GpsTrackingTier
import com.example.data.model.VibrationPattern
import com.example.data.model.computeGpsTrackingTier
import com.example.data.model.formatDistance
import com.example.data.model.formatEta
import com.example.data.model.formatRadius
import com.example.data.model.formatSpeed
import com.example.service.LocationUpdatesService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read app name string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("ArrivAlarm", appName)
    }

    @Test
    fun `main activity cold launch completes without crash`() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        assertNotNull(activity)
        controller.pause().stop().destroy()
    }

    @Test
    fun `location service handles invalid start and geofence without target safely`() {
        val app = ApplicationProvider.getApplicationContext<ArrivAlarmApplication>()
        val serviceController = Robolectric.buildService(
            LocationUpdatesService::class.java,
            Intent(app, LocationUpdatesService::class.java).apply {
                action = LocationUpdatesService.ACTION_START
            }
        )
        serviceController.create().startCommand(0, 1)
        assertEquals(ActiveTripState.Idle, app.container.tripTrackingRepository.tripState.value)

        serviceController.withIntent(
            Intent(app, LocationUpdatesService::class.java).apply {
                action = LocationUpdatesService.ACTION_GEOFENCE_TRIGGERED
            }
        ).startCommand(0, 2)
        assertEquals(ActiveTripState.Idle, app.container.tripTrackingRepository.tripState.value)
        serviceController.destroy()
    }

    @Test
    fun `tracking repository safely resets when service is not running`() {
        val app = ApplicationProvider.getApplicationContext<ArrivAlarmApplication>()
        val repo = app.container.tripTrackingRepository
        repo.setServiceRunning(false)

        repo.stopTracking(app)
        assertEquals(ActiveTripState.Idle, repo.tripState.value)

        repo.snoozeAlarm(app)
        assertEquals(ActiveTripState.Idle, repo.tripState.value)

        repo.dismissAlarm(app)
        assertEquals(ActiveTripState.Idle, repo.tripState.value)
    }

    @Test
    fun `distance radius eta and speed formatting output expected units`() {
        assertEquals("450 m", formatDistance(450f))
        assertEquals("1.5 km", formatDistance(1500f))
        assertEquals("500 m", formatRadius(500))
        assertEquals("2.0 km", formatRadius(2000))
        assertEquals("Stationary", formatEta(null))
        assertEquals("~5 min", formatEta(300L))
        assertEquals("~1h 15m", formatEta(4500L))
        assertEquals("0 km/h", formatSpeed(0.2f))
        assertEquals("36 km/h", formatSpeed(10f))
    }

    @Test
    fun `battery efficient mode scales gps tiers by distance`() {
        assertEquals(
            GpsTrackingTier.ECO_FAR,
            computeGpsTrackingTier(distanceMeters = 8_000f, radiusMeters = 500, batteryEfficientMode = true)
        )
        assertEquals(
            GpsTrackingTier.BALANCED_MID,
            computeGpsTrackingTier(distanceMeters = 3_000f, radiusMeters = 500, batteryEfficientMode = true)
        )
        assertEquals(
            GpsTrackingTier.HIGH_APPROACH,
            computeGpsTrackingTier(distanceMeters = 900f, radiusMeters = 500, batteryEfficientMode = true)
        )
        assertEquals(
            GpsTrackingTier.PRECISION,
            computeGpsTrackingTier(distanceMeters = 12_000f, radiusMeters = 500, batteryEfficientMode = false)
        )
    }

    @Test
    fun `vibration patterns have valid timing and amplitude alignment`() {
        VibrationPattern.entries.forEach { pattern ->
            assertEquals(pattern.timings.size, pattern.amplitudes.size)
            if (pattern != VibrationPattern.OFF) {
                assertTrue(pattern.timings.isNotEmpty())
            }
        }
    }
}
