package com.example.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MapCameraRequestGateTest {

    @Test
    fun cameraRequestIsQueuedUntilGoogleMapHasLoaded() {
        val gate = MapCameraRequestGate<String>()

        assertNull(gate.request("initial-location"))
        assertEquals("initial-location", gate.onMapLoaded())
    }

    @Test
    fun onlyLatestCameraRequestIsReplayedWhenMapLoads() {
        val gate = MapCameraRequestGate<String>()

        assertNull(gate.request("first-target"))
        assertNull(gate.request("latest-target"))
        assertEquals("latest-target", gate.onMapLoaded())
    }

    @Test
    fun cameraRequestsAfterMapLoadsCanBeAppliedImmediately() {
        val gate = MapCameraRequestGate<String>()
        assertNull(gate.onMapLoaded())

        assertEquals("new-target", gate.request("new-target"))
    }

    @Test
    fun queuedCameraRequestIsDrainedOnlyOnce() {
        val gate = MapCameraRequestGate<String>()
        assertNull(gate.request("target"))

        assertEquals("target", gate.onMapLoaded())
        assertNull(gate.onMapLoaded())
    }
}
