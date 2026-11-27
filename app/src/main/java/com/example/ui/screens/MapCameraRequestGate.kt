package com.example.ui.screens

/**
 * Queues the latest Google Maps camera request until the map reports that it is loaded.
 *
 * CameraUpdateFactory must not be used before the underlying GoogleMap is initialized.
 * Requests made during that window are coalesced so only the most recent target is replayed.
 */
internal class MapCameraRequestGate<T : Any> {
    private var mapLoaded = false
    private var pendingRequest: T? = null

    fun request(request: T): T? {
        if (!mapLoaded) {
            pendingRequest = request
            return null
        }
        return request
    }

    fun onMapLoaded(): T? {
        mapLoaded = true
        return pendingRequest.also { pendingRequest = null }
    }
}