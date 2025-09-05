package com.example.gpsmapper

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.View
import android.widget.Button
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import com.google.android.gms.location.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.ScaleBarOverlay
import org.osmdroid.views.overlay.gestures.RotationGestureOverlay
import org.osmdroid.views.overlay.mylocation.IMyLocationProvider
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import org.osmdroid.views.overlay.compass.CompassOverlay
import org.osmdroid.views.overlay.compass.InternalCompassOrientationProvider
import android.bluetooth.BluetoothDevice
import android.content.Context
import androidx.appcompat.app.AlertDialog
import android.content.DialogInterface
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothAdapter
import android.os.Build
import android.bluetooth.le.ScanResult

class MainActivity : AppCompatActivity(), SensorEventListener {

    private lateinit var mapView: MapView
    private lateinit var fusedLocationClient: FusedLocationProviderClient

    // BLE components
    private lateinit var bleManager: BLEManager
    private val foundBleDevices = mutableMapOf<String, ScanResult>() // Store the whole ScanResult
    private var selectedBleDevice: BluetoothDevice? = null
    private var isBleGpsActive = false

    // UI elements
    private lateinit var currentLocationText: TextView
    private lateinit var searchAddressButton: Button
    private lateinit var startButton: Button
    private lateinit var repositionButton: ImageButton
    private lateinit var mapOrientationButton: ImageButton
    private lateinit var gpsSourceButton: Button
    private lateinit var testBleButton: Button
    private lateinit var routeInfoContainer: LinearLayout
    private lateinit var routeInfoText: TextView

    // Location and route data
    private var currentLocation: GeoPoint? = null
    private var destinationLocation: GeoPoint? = null
    private var routePolyline: Polyline? = null

    private var isGpsTracking = false
    private var locationCallback: LocationCallback? = null
    private var hasRouteBeenPlotted = false
    private var isProgrammaticZoom = false
    private var isMapRotationActive = false
    
    // ESP32 GPS system variables
    private var esp32GpsAvailable = false
    private var lastEsp32GpsTime = 0L

    // Sensor and Compass
    private var sensorManager: SensorManager? = null
    private var accelerometer: Sensor? = null
    private var magnetometer: Sensor? = null
    private var lastAccelerometer = FloatArray(3)
    private var lastMagnetometer = FloatArray(3)
    private var lastAccelerometerSet = false
    private var lastMagnetometerSet = false
    private var rotationMatrix = FloatArray(9)
    private var orientation = FloatArray(3)
    private var currentBearing: Float = 0.0f
    private var targetBearing: Float = 0.0f

    // Navigation Steps
    private var navigationSteps = listOf<NavigationStep>()
    private var currentStepIndex = 0

    // Map Overlays
    private var compassOverlay: CompassOverlay? = null
    private var scaleBarOverlay: ScaleBarOverlay? = null
    private var rotationGestureOverlay: RotationGestureOverlay? = null
    private var currentLocationMarker: Marker? = null
    private var destinationMarker: Marker? = null

    companion object {
        private const val TAG = "GPSMapper"
        private const val LOCATION_PERMISSION_REQUEST_CODE = 1001
        private const val DEFAULT_ZOOM = 15.0
        private const val MAX_ZOOM = 22.0
        private const val MIN_ZOOM = 3.0
        private const val GPS_UPDATE_INTERVAL = 2000L // 2 seconds
        private const val GPS_FASTEST_INTERVAL = 1000L // 1 second
    }

    private val searchActivityLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        handleSearchResult(result.resultCode, result.data)
    }

    // Fallback method for handling search results
    private fun handleSearchResult(resultCode: Int, data: Intent?) {
        try {
            Log.d(TAG, "Search activity result received: resultCode=$resultCode, data=$data")
            Log.d(TAG, "Result data class: ${data?.javaClass?.simpleName}")

            if (resultCode == RESULT_OK) {
                Log.d(TAG, "Result code is OK")
                if (data != null) {
                    Log.d(TAG, "Result data is not null, extracting extras...")

                    // Log all available extras
                    data.extras?.let { bundle ->
                        for (key in bundle.keySet()) {
                            Log.d(TAG, "Extra: key=$key, value=${bundle.get(key)}")
                        }
                    }

                    // Try to extract extras using different methods for better compatibility
                    var latitude: Double = Double.NaN
                    var longitude: Double = Double.NaN
                    var displayName: String = ""

                    // Method 1: Try getDoubleExtra with default value
                    try {
                        latitude = data.getDoubleExtra("latitude", Double.NaN)
                        longitude = data.getDoubleExtra("longitude", Double.NaN)
                        displayName = data.getStringExtra("displayName") ?: ""
                        Log.d(TAG, "Method 1 successful: lat=$latitude, lon=$longitude, name=$displayName")
                    } catch (e: Exception) {
                        Log.w(TAG, "Method 1 failed, trying Method 2", e)

                        // Method 2: Try getDouble with explicit type checking
                        try {
                            val latObj = data.extras?.get("latitude")
                            val lonObj = data.extras?.get("longitude")
                            val nameObj = data.extras?.get("displayName")

                            Log.d(TAG, "Raw extras: lat=$latObj (${latObj?.javaClass?.simpleName}), lon=$lonObj (${lonObj?.javaClass?.simpleName}), name=$nameObj")

                            latitude = when (latObj) {
                                is Double -> latObj
                                is String -> latObj.toDoubleOrNull() ?: Double.NaN
                                else -> Double.NaN
                            }

                            longitude = when (lonObj) {
                                is Double -> lonObj
                                is String -> lonObj.toDoubleOrNull() ?: Double.NaN
                                else -> Double.NaN
                            }

                            displayName = when (nameObj) {
                                is String -> nameObj
                                else -> nameObj?.toString() ?: ""
                            }

                            Log.d(TAG, "Method 2 successful: lat=$latitude, lon=$longitude, name=$displayName")
                        } catch (e2: Exception) {
                            Log.e(TAG, "Method 2 failed", e2)
                        }
                    }

                    Log.d(TAG, "Final extracted values: lat=$latitude, lon=$longitude, name=$displayName")
                    Log.d(TAG, "Latitude type: ${latitude.javaClass.simpleName}, isNaN: ${latitude.isNaN()}")
                    Log.d(TAG, "Longitude type: ${longitude.javaClass.simpleName}, isNaN: ${longitude.isNaN()}")

                    // Check if coordinates are valid
                    if (!latitude.isNaN() && !longitude.isNaN() && latitude != 0.0 && longitude != 0.0) {
                        Log.d(TAG, "Valid coordinates received, setting destination")

                        try {
                            // Additional coordinate validation
                            if (latitude < -90 || latitude > 90) {
                                Log.e(TAG, "Latitude out of range: $latitude")
                                Toast.makeText(this, "Invalid latitude: $latitude", Toast.LENGTH_LONG).show()
                                return
                            }

                            if (longitude < -180 || longitude > 180) {
                                Log.e(TAG, "Longitude out of range: $longitude")
                                Toast.makeText(this, "Invalid longitude: $longitude", Toast.LENGTH_LONG).show()
                                return
                            }

                            Log.d(TAG, "Coordinates validated: lat=$latitude, lon=$longitude")

                            // Create GeoPoint with validation
                            val geoPoint = try {
                                GeoPoint(latitude, longitude)
                            } catch (e: Exception) {
                                Log.e(TAG, "Error creating GeoPoint", e)
                                Toast.makeText(this, "Error creating GeoPoint: ${e.message}", Toast.LENGTH_LONG).show()
                                return
                            }

                            Log.d(TAG, "GeoPoint created successfully: $geoPoint")

                            // Set destination location
                            destinationLocation = geoPoint
                            hasRouteBeenPlotted = false // Reset flag when new destination is set
                            Log.d(TAG, "Destination location set: $destinationLocation")

                            // Add destination marker
                            addDestinationMarker(destinationLocation!!)

                            // Verify marker was added successfully
                            var markerAdded = false
                            for (overlay in mapView.overlays) {
                                if (overlay is Marker && overlay.position == destinationLocation) {
                                    markerAdded = true
                                    break
                                }
                            }
                            if (!markerAdded) {
                                Log.w(TAG, "Destination marker not found after adding, re-adding...")
                                addDestinationMarker(destinationLocation!!)
                            }

                            Log.d(TAG, "Destination marker added successfully")

                            // Check if we have a current location before plotting route
                            if (currentLocation != null) {
                                Log.d(TAG, "Current location is available, plotting route")
                                 plotRoute()
                            } else {
                                // No current location, show message to wait for GPS
                                Toast.makeText(this, "Waiting for GPS location. Route will be plotted automatically when GPS becomes available.", Toast.LENGTH_LONG).show()

                                // Center map on destination
                                try {
                                    mapView.controller.setCenter(destinationLocation)
                                    mapView.controller.setZoom(18.0)
                                } catch (e: Exception) {
                                    Log.e(TAG, "Error centering map on destination", e)
                                }
                            }
                        } catch (e: Exception) {
                            Log.e(TAG, "Error processing coordinates", e)
                            Toast.makeText(this, "Error processing coordinates: ${e.message}", Toast.LENGTH_LONG).show()
                        }
                    } else {
                        Log.w(TAG, "Invalid coordinates received from search")
                        Toast.makeText(this, "Invalid coordinates from search", Toast.LENGTH_LONG).show()
                    }
                } else {
                    Log.w(TAG, "Result data is null")
                    Toast.makeText(this, "Search result is empty", Toast.LENGTH_SHORT).show()
                }
            } else {
                Log.w(TAG, "Search was cancelled or failed: resultCode=$resultCode")
                Toast.makeText(this, "Search cancelled or failed", Toast.LENGTH_SHORT).show()
             }
        } catch (e: Exception) {
            Log.e(TAG, "Error handling search result", e)
            Toast.makeText(this, "Error handling search result: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // Initialize UI elements
        initializeViews()

        // Initialize OpenStreetMap configuration
        Configuration.getInstance().load(this, getSharedPreferences("osmdroid", MODE_PRIVATE))

        // Initialize location services
        fusedLocationClient = LocationServices.getFusedLocationProviderClient(this)

        // Initialize BLEManager without the onDeviceFound callback here
        bleManager = BLEManager(
            context = this,
            onDeviceFound = { /* This will be overridden in the dialog */ },
            onConnectionStateChanged = { isConnected ->
                isBleGpsActive = isConnected
                runOnUiThread {
                    gpsSourceButton.text = if (isConnected) "Source: ESP32 GPS ✓" else "Source: ESP32 GPS (No data)"
                    val message = if (isConnected) "Connected to ESP32" else "Disconnected from ESP32"
                    Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
                }
            },
            onGpsDataReceived = { gpsData ->
                Log.d("MainActivity", "📨 Processing received data: $gpsData")
                
                // Check if it's GPS data (lat,lon format)
                val parts = gpsData.split(",")
                if (parts.size == 2) {
                    val latRaw = parts[0].toDoubleOrNull()
                    val lonRaw = parts[1].toDoubleOrNull()
                    if (latRaw != null && lonRaw != null) {
                        runOnUiThread { 
                            // Only plot coordinates if they're not 0.0,0.0
                            if (latRaw != 0.0 || lonRaw != 0.0) {
                                // Convert from degrees+decimal minutes to decimal degrees
                                val latDecimal = convertToDecimalDegrees(latRaw)
                                val lonDecimal = convertToDecimalDegrees(lonRaw)
                                
                                val location = Location("esp32_gps").apply {
                                    latitude = latDecimal
                                    longitude = lonDecimal
                                }
                                
                                // Update ESP32 GPS system - ESP32 GPS is now available
                                esp32GpsAvailable = true
                                lastEsp32GpsTime = System.currentTimeMillis()
                                
                                // Update map with ESP32 GPS coordinates
                                updateCurrentLocation(location, "ESP32")
                                
                                // Show success toast with converted coordinates
                                Toast.makeText(this, "🎯 ESP32 GPS: $latDecimal,$lonDecimal", Toast.LENGTH_SHORT).show()
                                Log.d("MainActivity", "🎯 Plotted ESP32 GPS coordinates: $latDecimal,$lonDecimal (Raw: $latRaw,$lonRaw)")
                                
                                // Update GPS source button text
                                gpsSourceButton.text = "Source: ESP32 GPS ✓"
                                
                            } else {
                                // Show no fix message
                                Toast.makeText(this, "📡 ESP32 GPS: No fix (0.0,0.0)", Toast.LENGTH_SHORT).show()
                                Log.d("MainActivity", "📡 ESP32 GPS: No fix yet")
                                
                                // Update GPS source button text
                                gpsSourceButton.text = "Source: ESP32 GPS (No Fix)"
                            }
                        }
                    }
                } else {
                    // Handle non-GPS messages (like test data from ESP32)
                    runOnUiThread {
                        Toast.makeText(this, "📨 ESP32: $gpsData", Toast.LENGTH_SHORT).show()
                        Log.d("MainActivity", "📨 Non-GPS message from ESP32: $gpsData")
                    }
                }
            },
            onError = { error ->
                runOnUiThread { Toast.makeText(this, "BLE Error: $error", Toast.LENGTH_LONG).show() }
            }
        )

        // Setup map
        setupMap()

        // Setup UI listeners
        setupListeners()

        // Check and request permissions on startup, but don't block the UI thread.
        // The app can start, and permissions can be granted when features are accessed.
        checkAndRequestPermissions()

        // Start location updates automatically if permission is already granted
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            startLocationUpdates()
        }

        // Update start button initial state
        updateStartButtonState()
        
        // Set initial GPS source button text
        gpsSourceButton.text = "Source: ESP32 GPS ✓"
    }

    private fun initializeViews() {
        mapView = findViewById(R.id.mapView)
        currentLocationText = findViewById(R.id.currentLocationText)
        searchAddressButton = findViewById(R.id.searchAddressButton)
        startButton = findViewById(R.id.startButton)
        repositionButton = findViewById(R.id.repositionButton)
        mapOrientationButton = findViewById(R.id.mapOrientationButton)
        gpsSourceButton = findViewById(R.id.gpsSourceButton)
        testBleButton = findViewById(R.id.testBleButton)
        routeInfoContainer = findViewById(R.id.routeInfoContainer)
        routeInfoText = findViewById(R.id.routeInfoText)
    }

    private fun setupMap() {
        // Set tile source to OpenStreetMap
        mapView.setTileSource(TileSourceFactory.MAPNIK)

        // Enable multi-touch gestures
        mapView.setMultiTouchControls(true)

        // Set zoom limits for better control
        mapView.maxZoomLevel = MAX_ZOOM
        mapView.minZoomLevel = MIN_ZOOM

        // Enable rotation gestures
        rotationGestureOverlay = RotationGestureOverlay(mapView)
        mapView.overlays.add(rotationGestureOverlay)

        // Add compass overlay
        compassOverlay = CompassOverlay(this, InternalCompassOrientationProvider(this), mapView)
        compassOverlay?.enableCompass()
        mapView.overlays.add(compassOverlay)

        // Add scale bar overlay
        scaleBarOverlay = ScaleBarOverlay(mapView)
        scaleBarOverlay?.setCentred(true)
        scaleBarOverlay?.setScaleBarOffset(50, 50)
        mapView.overlays.add(scaleBarOverlay)

        // Set initial view to a default location (Chennai, India)
        val defaultLocation = GeoPoint(12.9122, 77.5417)
        mapView.controller.setCenter(defaultLocation)
        mapView.controller.setZoom(DEFAULT_ZOOM)

        // Add map tap listener for setting destination
        mapView.setOnClickListener {
            val centerPoint = mapView.mapCenter as GeoPoint
            setDestinationFromMap(GeoPoint(centerPoint.latitude, centerPoint.longitude))
        }

        // Add listener to disable map rotation on manual scroll/zoom
        mapView.addMapListener(object : MapListener {
            override fun onScroll(event: ScrollEvent?): Boolean {
                if (isMapRotationActive) {
                    isMapRotationActive = false
                    updateMapOrientationButtonState()
                }
                return false
            }

            override fun onZoom(event: ZoomEvent?): Boolean {
                if (isMapRotationActive) {
                    isMapRotationActive = false
                    updateMapOrientationButtonState()
                }
                return false
            }
        })
    }

    private fun setupListeners() {
        searchAddressButton.setOnClickListener {
            val intent = Intent(this, SearchActivity::class.java)
            searchActivityLauncher.launch(intent)
        }

        startButton.setOnClickListener {
            if (isGpsTracking) {
                stopGpsTracking()
            } else {
                startGpsTracking()
            }
        }

        repositionButton.setOnClickListener {
            reCenterToCurrentLocation()
        }

        mapOrientationButton.setOnClickListener {
            isMapRotationActive = !isMapRotationActive
            updateMapOrientationButtonState()
            if (!isMapRotationActive) {
                // Reset map orientation to North-up
                mapView.mapOrientation = 0f
            } else {
                // Immediately orient map to current bearing
                mapView.setMapOrientation(-currentBearing)
            }
        }

        gpsSourceButton.setOnClickListener {
            showGpsSourceDialog()
        }

        testBleButton.setOnClickListener {
            testBleConnection()
        }

        // Initially hide start button until route is plotted
        startButton.visibility = View.GONE
        routeInfoContainer.visibility = View.GONE

        // Initialize compass
        initializeCompass()
    }

    private fun checkAndPlotRouteIfReady() {
        if (currentLocation != null && destinationLocation != null && !hasRouteBeenPlotted) {
            plotRoute()
            hasRouteBeenPlotted = true
        }
    }

    private fun setDestinationFromMap(point: GeoPoint) {
        destinationLocation = point
        addDestinationMarker(point)
        hasRouteBeenPlotted = false
        checkAndPlotRouteIfReady()
    }

    private fun addDestinationMarker(point: GeoPoint) {
        try {
            destinationMarker?.let { mapView.overlays.remove(it) }
            destinationMarker = Marker(mapView).apply {
                position = point
                title = "Destination"
                icon = resources.getDrawable(android.R.drawable.ic_menu_compass, null) // Compass icon
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            }
            mapView.overlays.add(destinationMarker)
            mapView.invalidate()
        } catch (e: Exception) {
            Log.e(TAG, "Error adding destination marker", e)
        }
    }

    private fun plotRoute() {
        if (currentLocation == null || destinationLocation == null) {
            Toast.makeText(this, "Current location or destination not set.", Toast.LENGTH_SHORT).show()
            return
        }

        Log.d(TAG, "Plotting route from $currentLocation to $destinationLocation")
        currentLocationText.text = "Calculating route..."

        CoroutineScope(Dispatchers.IO).launch {
            val result = getRouteFromOSRM(currentLocation!!, destinationLocation!!)
            withContext(Dispatchers.Main) {
                when (result) {
                    is RouteResult.Success -> {
                        navigationSteps = result.navigationSteps
                        currentStepIndex = 0

                        routePolyline?.let { mapView.overlays.remove(it) }
                        routePolyline = Polyline().apply {
                            setPoints(result.coordinates)
                            color = Color.BLUE
                            width = 8f
                        }
                        mapView.overlays.add(routePolyline)
                        mapView.invalidate()

                        val routeInfo = "Route: ${String.format("%.1f", result.distance)} km • ${String.format("%.0f", result.duration)} min"
                        routeInfoText.text = routeInfo
                        routeInfoContainer.visibility = View.VISIBLE
                        updateStartButtonState()

                        mapView.zoomToBoundingBox(routePolyline!!.bounds, true, 100)
                        Toast.makeText(this@MainActivity, "Route plotted successfully!", Toast.LENGTH_SHORT).show()
                    }
                    is RouteResult.Error -> {
                        Toast.makeText(this@MainActivity, "Route error: ${result.message}", Toast.LENGTH_LONG).show()
                        drawStraightLineRoute()
                    }
                }
            }
        }
    }

    private suspend fun getRouteFromOSRM(start: GeoPoint, end: GeoPoint): RouteResult {
        val urlString = "https://router.project-osrm.org/route/v1/driving/${start.longitude},${start.latitude};${end.longitude},${end.latitude}?overview=full&geometries=geojson&steps=true"
        return try {
            val url = URL(urlString)
            val connection = url.openConnection() as HttpURLConnection
            val response = StringBuilder()
            BufferedReader(InputStreamReader(connection.inputStream)).use {
                var line: String?
                while (it.readLine().also { line = it } != null) {
                    response.append(line)
                }
            }

            val jsonResponse = JSONObject(response.toString())
            val routes = jsonResponse.getJSONArray("routes")
            if (routes.length() > 0) {
                val route = routes.getJSONObject(0)
                val geometry = route.getJSONObject("geometry")
                val coordinates = geometry.getJSONArray("coordinates")
                val routePoints = mutableListOf<GeoPoint>()
                for (i in 0 until coordinates.length()) {
                    val coord = coordinates.getJSONArray(i)
                    routePoints.add(GeoPoint(coord.getDouble(1), coord.getDouble(0)))
                }
                val distance = route.getDouble("distance") / 1000.0
                val duration = route.getDouble("duration") / 60.0
                val navSteps = parseNavigationSteps(route)
                RouteResult.Success(routePoints, distance, duration, navSteps)
            } else {
                RouteResult.Error("No routes found")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error getting route from OSRM", e)
            RouteResult.Error(e.message ?: "Unknown error")
        }
    }

    private fun parseNavigationSteps(route: JSONObject): List<NavigationStep> {
        val steps = mutableListOf<NavigationStep>()
        try {
            val legs = route.getJSONArray("legs")
            if (legs.length() > 0) {
                val leg = legs.getJSONObject(0)
                val legSteps = leg.getJSONArray("steps")
                for (i in 0 until legSteps.length()) {
                    val step = legSteps.getJSONObject(i)
                    val maneuver = step.getJSONObject("maneuver")
                    val locationArray = maneuver.getJSONArray("location")
                    steps.add(NavigationStep(
                        instruction = step.getString("name"),
                        distance = step.getDouble("distance"),
                        duration = step.getDouble("duration"),
                        maneuverType = maneuver.getString("type"),
                        bearing = maneuver.optInt("bearing_after", 0),
                        location = GeoPoint(locationArray.getDouble(1), locationArray.getDouble(0))
                    ))
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing navigation steps", e)
        }
        return steps
    }

    private fun drawStraightLineRoute() {
        if (currentLocation != null && destinationLocation != null) {
            routePolyline?.let { mapView.overlays.remove(it) }
            routePolyline = Polyline().apply {
                addPoint(currentLocation)
                addPoint(destinationLocation)
                color = Color.RED
                width = 5f
            }
            mapView.overlays.add(routePolyline)
            mapView.invalidate()
        }
    }

    private fun clearRoute() {
        routePolyline?.let { mapView.overlays.remove(it) }
        routePolyline = null
        routeInfoContainer.visibility = View.GONE
        updateStartButtonState()
        mapView.invalidate()
    }

    private fun checkAndRequestPermissions(): Boolean {
        val requiredPermissions = mutableListOf<String>()
        requiredPermissions.add(Manifest.permission.ACCESS_FINE_LOCATION)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            requiredPermissions.add(Manifest.permission.BLUETOOTH_SCAN)
            requiredPermissions.add(Manifest.permission.BLUETOOTH_CONNECT)
        }

        val permissionsToRequest = requiredPermissions.filter {
            ActivityCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }

        if (permissionsToRequest.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, permissionsToRequest.toTypedArray(), LOCATION_PERMISSION_REQUEST_CODE)
            return false
        }
        return true
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == LOCATION_PERMISSION_REQUEST_CODE) {
            // Create a map of permissions to their grant results
            val permissionsMap = permissions.zip(grantResults.toTypedArray()).toMap()

            // Check if all necessary permissions were granted
            val fineLocationGranted = permissionsMap[Manifest.permission.ACCESS_FINE_LOCATION] == PackageManager.PERMISSION_GRANTED
            var blePermissionsGranted = true
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                blePermissionsGranted = permissionsMap[Manifest.permission.BLUETOOTH_SCAN] == PackageManager.PERMISSION_GRANTED &&
                                      permissionsMap[Manifest.permission.BLUETOOTH_CONNECT] == PackageManager.PERMISSION_GRANTED
            }

            if (fineLocationGranted && blePermissionsGranted) {
                Log.d(TAG, "All required permissions granted.")
                // It's safer to just let the user re-initiate actions that need permissions.
                // For example, if they clicked the GPS source button, they can click it again.
                // We will start location updates if we have that permission.
                startLocationUpdates()
            } else {
                Toast.makeText(this, "Some permissions were denied. Certain features may not work.", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun showGpsSourceDialog() {
        // We just do a final check before proceeding.
        if (!checkAndRequestPermissions()) {
            Toast.makeText(this, "Permissions are required to scan for devices.", Toast.LENGTH_SHORT).show()
            return // The user will be prompted for permissions. They can click the button again after granting them.
        }

        if (!isBluetoothEnabled() || !isLocationEnabled()) {
            return
        }

        val builder = AlertDialog.Builder(this)
        builder.setTitle("Select GPS Source")

        if (isBleGpsActive) {
            builder.setMessage("Disconnect from ${selectedBleDevice?.name ?: "ESP32"}?")
            builder.setPositiveButton("Disconnect") { _, _ ->
                bleManager.disconnect()
            }
            builder.setNegativeButton("Cancel", null)
            builder.show()
            return
        }

        // Create an adapter for the list of devices
        val deviceListAdapter = android.widget.ArrayAdapter<String>(this, android.R.layout.simple_list_item_1)
        foundBleDevices.clear() // Clear previous scan results
        
        builder.setAdapter(deviceListAdapter) { _, which ->
            bleManager.stopScan()
            val selectedItem = deviceListAdapter.getItem(which)
            Log.d("MainActivity", "Selected device item: $selectedItem")
            val addressWithEmoji = selectedItem?.split("\n")?.get(1)
            val address = addressWithEmoji?.replace("📍 ", "") // Remove the emoji and space
            Log.d("MainActivity", "Extracted address: $address")
            selectedBleDevice = foundBleDevices[address]?.device
            Log.d("MainActivity", "Selected BLE device: $selectedBleDevice")
            selectedBleDevice?.let { 
                Log.d("MainActivity", "Attempting to connect to: ${it.name} (${it.address})")
                bleManager.connect(it) 
            } ?: Log.e("MainActivity", "No device found for address: $address")
        }

        builder.setOnDismissListener {
            bleManager.stopScan()
        }

        val dialog = builder.create()
        dialog.show()

        // Set the onDeviceFound callback here, where it has access to the adapter
        bleManager.onDeviceFound = { result ->
            runOnUiThread {
                val device = result.device
                val address = device.address

                // Get device names
                val nameFromRecord = result.scanRecord?.deviceName
                val nameFromDevice = try { device.name } catch (e: SecurityException) { "Permission Missing" }
                
                // Filter for ESP32 devices only
                val isESP32Device = (nameFromRecord?.contains("ESP32", ignoreCase = true) == true) ||
                                   (nameFromDevice?.contains("ESP32", ignoreCase = true) == true) ||
                                   (nameFromRecord?.contains("GPS", ignoreCase = true) == true) ||
                                   (nameFromDevice?.contains("GPS", ignoreCase = true) == true)
                
                if (isESP32Device) {
                    val oldResult = foundBleDevices[address]

                    // Update if the device is new, or if we got a more complete name
                    val hasNewName = nameFromRecord != null && oldResult?.scanRecord?.deviceName == null
                    if (oldResult == null || hasNewName) {
                        foundBleDevices[address] = result
                        
                        // Rebuild the adapter's list from the map to ensure it's up-to-date
                        deviceListAdapter.clear()
                        foundBleDevices.values.sortedBy { it.device.address }.forEach { res ->
                            val recordName = res.scanRecord?.deviceName ?: "Unknown"
                            val deviceName = try { res.device.name } catch (e: SecurityException) { "N/A" } ?: "Unknown"
                            
                            // Clean display format for ESP32 devices
                            val displayName = when {
                                recordName != "Unknown" && recordName.contains("ESP32", ignoreCase = true) -> recordName
                                deviceName != "Unknown" && deviceName.contains("ESP32", ignoreCase = true) -> deviceName
                                recordName != "Unknown" -> recordName
                                deviceName != "Unknown" -> deviceName
                                else -> "ESP32 GPS Device"
                            }
                            
                            val displayText = "📱 $displayName\n📍 ${res.device.address}"
                            deviceListAdapter.add(displayText)
                        }
                        deviceListAdapter.notifyDataSetChanged()
                    }
                }
            }
        }
        
        bleManager.startScan()
    }

    private fun isBluetoothEnabled(): Boolean {
        val bluetoothManager = getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        val bluetoothAdapter = bluetoothManager.adapter
        if (bluetoothAdapter == null || !bluetoothAdapter.isEnabled) {
            Toast.makeText(this, "Please enable Bluetooth", Toast.LENGTH_LONG).show()
            val enableBtIntent = Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
            startActivity(enableBtIntent)
            return false
        }
        return true
    }

    private fun isLocationEnabled(): Boolean {
        val locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        if (!locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            AlertDialog.Builder(this)
                .setMessage("GPS is required for BLE scanning. Please enable it.")
                .setPositiveButton("Enable GPS") { _, _ ->
                    startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                }
                .setNegativeButton("Cancel", null)
                .show()
            return false
        }
        return true
    }

    private fun startLocationUpdates() {
        if (isBleGpsActive) {
            // Don't use FusedLocationClient if BLE is active
            return
        }
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            fusedLocationClient.lastLocation.addOnSuccessListener { location: Location? ->
                location?.let {
                    updateCurrentLocation(it, "Phone")
                }
            }
        }
    }

    /**
     * Convert coordinates from degrees+decimal minutes format to decimal degrees
     * ESP32 GPS sends coordinates like: 1254.741089 (12 degrees, 54.741089 minutes)
     * We need to convert to: 12.912351 (12 + 54.741089/60)
     */
    private fun convertToDecimalDegrees(coordinate: Double): Double {
        // Extract degrees (integer part of coordinate/100)
        val degrees = (coordinate / 100).toInt()
        // Extract minutes (remainder after removing degrees)
        val minutes = coordinate - (degrees * 100)
        // Convert to decimal degrees
        return degrees + (minutes / 60.0)
    }
    

    private fun updateCurrentLocation(location: Location, source: String = "Unknown") {
        currentLocation = GeoPoint(location.latitude, location.longitude)
        currentLocationMarker?.let { mapView.overlays.remove(it) }
        
        // Create marker with different title and icon based on GPS source
        val isESP32GPS = source == "ESP32"
        currentLocationMarker = Marker(mapView).apply {
            position = currentLocation!!
            title = if (isESP32GPS) "🛰️ ESP32 GPS Location" else "📍 Phone GPS Location"
            icon = resources.getDrawable(android.R.drawable.ic_menu_mylocation, null)
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
        }
        mapView.overlays.add(currentLocationMarker)

        // Log the location update
        Log.d("MainActivity", "📍 Updated location: ${location.latitude}, ${location.longitude} (Source: $source)")

        if (!isProgrammaticZoom) {
            // Only check and plot if not currently in a programmatic zoom
            checkAndPlotRouteIfReady()
        }

        if (isGpsTracking) {
            checkRouteProgress(location)
        }

        // Auto-zoom to ESP32 GPS location when first received
        if (isESP32GPS) {
            zoomToCurrentLocationSafely(location)
        }

        mapView.invalidate()
    }

    override fun onResume() {
        super.onResume()
        mapView.onResume()
        startCompass()
        if (isGpsTracking) {
            startLocationUpdates()
        }
    }

    override fun onPause() {
        super.onPause()
        mapView.onPause()
        stopCompass()
    }

    override fun onDestroy() {
        super.onDestroy()
        stopGpsTracking()
    }

    private fun startGpsTracking() {
        if (isBleGpsActive) {
            Toast.makeText(this, "Now using ESP32 for GPS tracking.", Toast.LENGTH_SHORT).show()
            isGpsTracking = true
            startButton.text = "Stop GPS"
            startButton.backgroundTintList = ColorStateList.valueOf(Color.RED)
            startCompass()
            return
        }

        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Location permission required.", Toast.LENGTH_SHORT).show()
            return
        }
        if (isGpsTracking) return

        val locationRequest = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, GPS_UPDATE_INTERVAL)
            .setMinUpdateIntervalMillis(GPS_FASTEST_INTERVAL).build()

        locationCallback = object : LocationCallback() {
            override fun onLocationResult(locationResult: LocationResult) {
                locationResult.lastLocation?.let { location ->
                    // Only use phone GPS if ESP32 GPS is not available
                    if (!esp32GpsAvailable) {
                        updateCurrentLocation(location, "Phone")
                        Log.d("MainActivity", "📱 Using Phone GPS (ESP32 GPS not available)")
                    } else {
                        Log.d("MainActivity", "🎯 ESP32 GPS is active, ignoring phone GPS")
                    }
                }
            }
        }
        fusedLocationClient.requestLocationUpdates(locationRequest, locationCallback!!, Looper.getMainLooper())
        isGpsTracking = true
        startButton.text = "Stop GPS"
        startButton.backgroundTintList = ColorStateList.valueOf(Color.RED)
        startCompass()
        fusedLocationClient.lastLocation.addOnSuccessListener { location ->
            location?.let { zoomToCurrentLocationSafely(it) }
        }
        Toast.makeText(this, "GPS tracking started!", Toast.LENGTH_SHORT).show()
    }

    private fun stopGpsTracking() {
        if (!isGpsTracking) return
        locationCallback?.let { fusedLocationClient.removeLocationUpdates(it) }
        isGpsTracking = false
        startButton.text = "Start GPS"
        startButton.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#FF6200EE")) // Primary color
        stopCompass()
    }

    private fun zoomToCurrentLocationSafely(location: Location) {
        isProgrammaticZoom = true
        val currentPoint = GeoPoint(location.latitude, location.longitude)
        Handler(Looper.getMainLooper()).postDelayed({
            // Animate to the location with a smooth zoom
            mapView.controller.animateTo(currentPoint, 20.0, 1000L) // 20.0 zoom, 1 sec speed
            Handler(Looper.getMainLooper()).postDelayed({ isProgrammaticZoom = false }, 1200) // Allow animation to finish
        }, 500)
    }

    private fun reCenterToCurrentLocation() {
        currentLocation?.let {
            isProgrammaticZoom = true
            Handler(Looper.getMainLooper()).postDelayed({
                mapView.controller.animateTo(it)
                mapView.controller.setZoom(20.0)
                Handler(Looper.getMainLooper()).postDelayed({ isProgrammaticZoom = false }, 1000)
            }, 100)
            Toast.makeText(this, "📍 Map centered on your location", Toast.LENGTH_SHORT).show()
        } ?: Toast.makeText(this, "❌ Current location not available", Toast.LENGTH_SHORT).show()
    }

    private fun updateNavigationDisplay(location: Location) {
        if (navigationSteps.isNotEmpty() && currentStepIndex < navigationSteps.size) {
            val currentStep = navigationSteps[currentStepIndex]
            val distanceToStep = Location("").apply {
                latitude = location.latitude
                longitude = location.longitude
            }.distanceTo(Location("").apply {
                latitude = currentStep.location.latitude
                longitude = currentStep.location.longitude
            })

            // Check if user is close to the current step's maneuver point
            if (distanceToStep < 50) { // 50 meters threshold
                currentStepIndex++
                if (currentStepIndex >= navigationSteps.size) {
                    currentLocationText.text = "You have arrived at your destination!"
                    return
                }
            }
            updateNavigationDisplayWithCompass()
        }
    }

    private fun updateNavigationDisplayWithCompass() {
        if (navigationSteps.isNotEmpty() && currentStepIndex < navigationSteps.size) {
            val nextStep = navigationSteps[currentStepIndex]
            val distance = nextStep.distance
            val instruction = nextStep.instruction
            val turnDirection = getTurnDirection()

            currentLocationText.text = "Next: $instruction (${String.format("%.0f", distance)}m) - Turn: $turnDirection"
        }
    }

    private fun checkRouteProgress(location: Location) {
        if (routePolyline == null || destinationLocation == null) return
        val currentPoint = GeoPoint(location.latitude, location.longitude)
        val distanceToDestination = calculateDistance(currentPoint, destinationLocation!!)
        Log.d(TAG, "Distance to destination: ${String.format("%.2f", distanceToDestination)} km")
        updateNavigationDisplay(location)
        if (distanceToDestination < 0.05) { // 50 meters
            Toast.makeText(this, "🎉 You have arrived at your destination!", Toast.LENGTH_LONG).show()
            stopGpsTracking()
        }
    }

    private fun initializeCompass() {
        sensorManager = getSystemService(SENSOR_SERVICE) as SensorManager
        accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        magnetometer = sensorManager?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
    }

    private fun startCompass() {
        sensorManager?.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_UI)
        sensorManager?.registerListener(this, magnetometer, SensorManager.SENSOR_DELAY_UI)
    }

    private fun stopCompass() {
        sensorManager?.unregisterListener(this, accelerometer)
        sensorManager?.unregisterListener(this, magnetometer)
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null) return
        if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
            System.arraycopy(event.values, 0, lastAccelerometer, 0, event.values.size)
            lastAccelerometerSet = true
        } else if (event.sensor.type == Sensor.TYPE_MAGNETIC_FIELD) {
            System.arraycopy(event.values, 0, lastMagnetometer, 0, event.values.size)
            lastMagnetometerSet = true
        }

        if (lastAccelerometerSet && lastMagnetometerSet) {
            SensorManager.getRotationMatrix(rotationMatrix, null, lastAccelerometer, lastMagnetometer)
            SensorManager.getOrientation(rotationMatrix, orientation)
            updateCompass()
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
        // Not used
    }

    private fun updateCompass() {
        currentBearing = (Math.toDegrees(orientation[0].toDouble()) + 360).toFloat() % 360
        if (isMapRotationActive) {
            mapView.setMapOrientation(-currentBearing)
        }
        updateNavigationDisplayWithCompass()
    }

    private fun updateMapOrientationButtonState() {
        if (isMapRotationActive) {
            mapOrientationButton.backgroundTintList = ColorStateList.valueOf(Color.CYAN)
        } else {
            mapOrientationButton.backgroundTintList = ColorStateList.valueOf(Color.WHITE)
        }
    }

    private fun calculateBearingToTarget(start: GeoPoint, end: GeoPoint): Float {
        val startLat = Math.toRadians(start.latitude)
        val startLon = Math.toRadians(start.longitude)
        val endLat = Math.toRadians(end.latitude)
        val endLon = Math.toRadians(end.longitude)

        val dLon = endLon - startLon
        val y = sin(dLon) * cos(endLat)
        val x = cos(startLat) * sin(endLat) - sin(startLat) * cos(endLat) * cos(dLon)
        var brng = Math.toDegrees(atan2(y, x))
        brng = (brng + 360) % 360
        return brng.toFloat()
    }

    private fun getTurnDirection(): String {
        if (destinationLocation == null || currentLocation == null) return "N/A"
        targetBearing = calculateBearingToTarget(currentLocation!!, destinationLocation!!)
        var bearingDiff = targetBearing - currentBearing
        if (bearingDiff > 180) bearingDiff -= 360
        if (bearingDiff < -180) bearingDiff += 360

        return when {
            bearingDiff in -22.5..22.5 -> "Straight"
            bearingDiff > 22.5 && bearingDiff <= 67.5 -> "Slight Right"
            bearingDiff > 67.5 && bearingDiff <= 112.5 -> "Right"
            bearingDiff > 112.5 && bearingDiff <= 157.5 -> "Sharp Right"
            bearingDiff < -22.5 && bearingDiff >= -67.5 -> "Slight Left"
            bearingDiff < -67.5 && bearingDiff >= -112.5 -> "Left"
            bearingDiff < -112.5 && bearingDiff >= -157.5 -> "Sharp Left"
            else -> "U-Turn"
        }
    }

    private fun updateStartButtonState() {
        if (routePolyline != null) {
            startButton.visibility = View.VISIBLE
        } else {
            startButton.visibility = View.GONE
        }
    }

    private fun calculateDistance(start: GeoPoint, end: GeoPoint): Double {
        val results = FloatArray(1)
        Location.distanceBetween(start.latitude, start.longitude, end.latitude, end.longitude, results)
        return results[0] / 1000.0 // to km
    }
    private fun testBleConnection() {
        if (bleManager.isConnected()) {
            val testMessage = "Hello ESP32! Test message from Android at ${System.currentTimeMillis()}"
            bleManager.sendMessage(testMessage)
            Toast.makeText(this, "📤 Sent test message to ESP32", Toast.LENGTH_SHORT).show()
            Log.d("MainActivity", "Sent test message: $testMessage")
        } else {
            Toast.makeText(this, "❌ Not connected to ESP32. Please connect first.", Toast.LENGTH_LONG).show()
        }
    }
}

sealed class RouteResult {
    data class Success(val coordinates: List<GeoPoint>, val distance: Double, val duration: Double, val navigationSteps: List<NavigationStep>) : RouteResult()
    data class Error(val message: String) : RouteResult()
}

data class NavigationStep(
    val instruction: String,
    val distance: Double,
    val duration: Double,
    val maneuverType: String,
    val bearing: Int,
    val location: GeoPoint
)

