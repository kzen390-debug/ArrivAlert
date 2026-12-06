package com.example.data.repository

import com.example.data.model.RouteProfile
import com.google.android.gms.maps.model.LatLng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RoutingAndOfflineSearchTest {

    @Test
    fun `coordinate parser extracts valid lat lng offline`() {
        val parsed = CoordinateQueryParser.parse("11.5521, 122.3814")
        assertNotNull(parsed)
        assertEquals(11.5521, parsed!!.latitude, 0.0001)
        assertEquals(122.3814, parsed.longitude, 0.0001)

        assertNull(CoordinateQueryParser.parse("95.0, 122.0"))
        assertNull(CoordinateQueryParser.parse("Central Station"))
    }

    @Test
    fun `distance to polyline detects on-route vs off-route accurately`() {
        val route = listOf(
            LatLng(11.5500, 122.3800),
            LatLng(11.5600, 122.3800)
        )
        val onRoute = LatLng(11.5550, 122.3800)
        val offRoute = LatLng(11.5550, 122.3830) // ~325m east

        assertTrue(RoutingMath.distanceToPolylineMeters(onRoute, route) < 10f)
        assertTrue(RoutingMath.distanceToPolylineMeters(offRoute, route) > 250f)
    }

    @Test
    fun `osrm response parses geometry distance duration and turn steps`() {
        val sampleJson = """
        {
          "code": "Ok",
          "routes": [
            {
              "distance": 1850.5,
              "duration": 240.0,
              "geometry": {
                "type": "LineString",
                "coordinates": [[122.380, 11.550], [122.382, 11.555], [122.385, 11.560]]
              },
              "legs": [
                {
                  "steps": [
                    {
                      "name": "National Highway",
                      "distance": 1200.0,
                      "maneuver": { "type": "depart", "location": [122.380, 11.550] }
                    },
                    {
                      "name": "Rizal Street",
                      "distance": 650.5,
                      "maneuver": { "type": "turn", "modifier": "right", "location": [122.382, 11.555] }
                    }
                  ]
                }
              ]
            }
          ]
        }
        """.trimIndent()

        val route = RoutingMath.parseOsrmResponse(sampleJson, RouteProfile.DRIVING)
        assertNotNull(route)
        assertEquals(3, route!!.points.size)
        assertEquals(1850.5f, route.distanceMeters, 0.5f)
        assertEquals(240L, route.durationSeconds)
        assertEquals(2, route.steps.size)
        assertEquals("Head along National Highway", route.steps[0].instruction)
        assertEquals("Turn right onto Rizal Street", route.steps[1].instruction)
    }

    @Test
    fun `fuzzy matcher resolves typos like sti college lalibo to STI College Kalibo`() {
        val score = FuzzyPlaceMatcher.score(
            query = "sti college lalibo",
            name = "STI College Kalibo",
            address = "Kalibo, Aklan, Philippines"
        )
        assertTrue("Expected positive fuzzy score, got $score", score > 100)
    }

    @Test
    fun `photon geojson parser extracts POI name and address`() {
        val photonJson = """
        {
          "features": [
            {
              "geometry": { "coordinates": [122.3649, 11.7061] },
              "properties": {
                "osm_id": 123456,
                "name": "STI College Kalibo",
                "street": "Roxas Avenue",
                "city": "Kalibo",
                "state": "Aklan",
                "country": "Philippines"
              }
            }
          ]
        }
        """.trimIndent()
        val results = FuzzyPlaceMatcher.parsePhotonResponse(photonJson)
        assertEquals(1, results.size)
        assertEquals("STI College Kalibo", results[0].first.name)
        assertTrue(results[0].first.address.contains("Kalibo"))
    }

    @Test
    fun `arcgis geocoder parser extracts building name and address`() {
        val arcgisJson = """
        {
          "candidates": [
            {
              "address": "STI College Kalibo, Capitol Site, Kalibo, Aklan",
              "location": { "x": 122.3649, "y": 11.7061 },
              "attributes": {
                "PlaceName": "STI College Kalibo",
                "Place_addr": "Capitol Site, Estancia, Kalibo, Aklan, Philippines"
              }
            }
          ]
        }
        """.trimIndent()
        val parsed = FuzzyPlaceMatcher.parseArcGisResponse(arcgisJson)
        assertEquals(1, parsed.size)
        assertEquals("STI College Kalibo", parsed[0].first.name)
        assertTrue(parsed[0].first.address.contains("Kalibo"))
    }
}
