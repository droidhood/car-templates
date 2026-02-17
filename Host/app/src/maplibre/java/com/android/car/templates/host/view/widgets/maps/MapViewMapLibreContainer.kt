/*
 * Copyright (C) 2021 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.android.car.templates.host.view.widgets.maps

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.util.Log
import android.view.ContextThemeWrapper
import android.view.View
import androidx.car.app.model.CarColor
import androidx.car.app.model.Place
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import com.android.car.libraries.apphost.common.CarColorUtils
import com.android.car.libraries.apphost.common.LocationMediator
import com.android.car.libraries.apphost.common.TemplateContext
import com.android.car.libraries.apphost.distraction.constraints.CarColorConstraints
import com.android.car.libraries.apphost.logging.LogTags
import com.android.car.libraries.apphost.view.widget.map.AbstractMapViewContainer
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.plugins.annotation.Symbol
import org.maplibre.android.plugins.annotation.SymbolManager
import org.maplibre.android.plugins.annotation.SymbolOptions

/**
 * A layout that wraps MapLibre Native using Android Views.
 */
class MapViewMapLibreContainer
    @JvmOverloads
    constructor(
        context: Context,
        attrs: AttributeSet? = null,
        defStyleAttr: Int = 0,
        defStyleRes: Int = 0,
    ) : AbstractMapViewContainer(context, attrs, defStyleAttr, defStyleRes) {
        companion object {
            private const val UPDATE_REASON_SET_PLACES = "set_places"
            private const val UPDATE_REASON_SET_ANCHOR = "set_anchor"
            private const val UPDATE_REASON_ON_CREATE = "on_create"
            private const val UPDATE_REASON_ON_START = "on_start"

            // Alternative style URLs you can try:
            // https://demotiles.maplibre.org/style.json - MapLibre demo tiles
            // https://tiles.openfreemap.org/styles/liberty - OpenFreeMap style
            private const val DEFAULT_STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"
            private const val DEFAULT_ZOOM = 15.0

            @JvmStatic
            fun create(
                context: Context,
                theme: Int,
            ): AbstractMapViewContainer =
                View.inflate(
                    ContextThemeWrapper(context, theme),
                    com.android.car.templates.host.R.layout.map_view_maplibre_container_layout,
                    null,
                ) as AbstractMapViewContainer

            @JvmStatic
            fun create(context: Context): MapViewMapLibreContainer =
                View.inflate(
                    context,
                    com.android.car.templates.host.R.layout.map_view_maplibre_container_layout,
                    null,
                ) as MapViewMapLibreContainer
        }

        private val lifecycleRegistry = LifecycleRegistry(this)

        override val lifecycle: Lifecycle
            get() = lifecycleRegistry

        private val mapView: MapView
        private var mapLibreMap: MapLibreMap? = null
        private var mapInitialized = false

        // Marker management
        private var symbolManager: SymbolManager? = null
        private val placeSymbols = mutableListOf<Symbol>()
        private var anchorSymbol: Symbol? = null
        private var markerIconId: String? = null

        private var templateContext: TemplateContext? = null
        private var isStarted = false
        private var currentLocationEnabled = false

        // State for map data
        private var anchorState: Place? = null
        private var placesState: List<Place> = emptyList()
        private var hasUpdated = false

        init {
            // Initialize MapLibre
            MapLibre.getInstance(context)

            // Create MapView
            mapView =
                MapView(context).apply {
                    layoutParams =
                        LayoutParams(
                            LayoutParams.MATCH_PARENT,
                            LayoutParams.MATCH_PARENT,
                        )
                }
            addView(mapView)

            lifecycleRegistry.addObserver(this)
        }

        private fun initializeMap() {
            if (mapInitialized) {
                return
            }
            mapInitialized = true

            // Setup map asynchronously
            mapView.getMapAsync { map ->
                Log.d(LogTags.TEMPLATE, "MapLibre getMapAsync callback")
                mapLibreMap = map

                // Disable gestures (matching stub behavior)
                map.uiSettings.setAllGesturesEnabled(false)

                try {
                    map.setStyle(
                        Style.Builder().fromUri(DEFAULT_STYLE_URL),
                    ) { style ->
                        Log.d(LogTags.TEMPLATE, "MapLibre style loaded successfully")

                        // Initialize SymbolManager for markers
                        symbolManager = SymbolManager(mapView, map, style)
                        symbolManager?.iconAllowOverlap = true
                        symbolManager?.textAllowOverlap = true

                        // Load marker icon into style
                        markerIconId = loadMarkerIcon(style)

                        // Update markers and camera if we have data
                        updateMarkers()
                        updateCamera(false)
                    }
                } catch (e: Exception) {
                    Log.e(LogTags.TEMPLATE, "MapLibre failed to load style", e)
                }
            }
        }

        override fun setTemplateContext(templateContext: TemplateContext) {
            this.templateContext = templateContext
        }

        override fun getLifecycleRegistry(): LifecycleRegistry = lifecycleRegistry

        override fun onCreate(owner: LifecycleOwner) {
            Log.d(LogTags.TEMPLATE, "MapLibre onCreate")
            mapView.onCreate(null)

            // Initialize map after MapView onCreate
            initializeMap()

            update(UPDATE_REASON_ON_CREATE)
        }

        override fun onStart(owner: LifecycleOwner) {
            Log.d(LogTags.TEMPLATE, "MapLibre onStart")
            mapView.onStart()
            isStarted = true
            update(UPDATE_REASON_ON_START)
        }

        override fun onResume(owner: LifecycleOwner) {
            Log.d(LogTags.TEMPLATE, "MapLibre onResume")
            mapView.onResume()
        }

        override fun onPause(owner: LifecycleOwner) {
            Log.d(LogTags.TEMPLATE, "MapLibre onPause")
            mapView.onPause()
        }

        override fun onStop(owner: LifecycleOwner) {
            Log.d(LogTags.TEMPLATE, "MapLibre onStop")
            mapView.onStop()
            isStarted = false
        }

        override fun onDestroy(owner: LifecycleOwner) {
            Log.d(LogTags.TEMPLATE, "MapLibre onDestroy")

            // Clean up markers and symbol manager
            symbolManager?.let { manager ->
                placeSymbols.clear()
                anchorSymbol = null
                manager.onDestroy()
            }
            symbolManager = null
            markerIconId = null

            mapView.onDestroy()
        }

        override fun setCurrentLocationEnabled(enable: Boolean) {
            Log.d(LogTags.TEMPLATE, "MapLibre setCurrentLocationEnabled: $enable")
            currentLocationEnabled = enable
            // Note: MapLibre Native Android SDK location display would need
            // additional setup with LocationComponent
        }

        override fun setAnchor(anchor: Place?) {
            Log.d(LogTags.TEMPLATE, "MapLibre setAnchor: $anchor")
            this.anchorState = anchor
            update(UPDATE_REASON_SET_ANCHOR)
        }

        override fun setPlaces(places: List<Place>) {
            Log.d(LogTags.TEMPLATE, "MapLibre setPlaces: ${places.size} places")
            this.placesState = places
            update(UPDATE_REASON_SET_PLACES)
        }

        private fun update(updateReason: String) {
            if (!isStarted) {
                return
            }

            Log.d(LogTags.TEMPLATE, "Updating MapLibre view, reason: $updateReason")

            // Update markers first, then adjust camera to fit them
            updateMarkers()
            updateCamera(hasUpdated)
            hasUpdated = true
        }

        private fun updateCamera(animate: Boolean) {
            val map = mapLibreMap ?: return
            val style = map.style ?: return

            // Collect all marker locations (anchor + places with markers)
            val markerLocations = mutableListOf<androidx.car.app.model.CarLocation>()

            // Add anchor if it has a marker
            anchorState?.let { anchor ->
                if (anchor.location != null && anchor.marker != null) {
                    markerLocations.add(anchor.location)
                }
            }

            // Add places that have markers
            for (place in placesState) {
                if (place.location != null && place.marker != null) {
                    markerLocations.add(place.location)
                }
            }

            if (markerLocations.isEmpty()) {
                // No markers to show, try to use anchor location (even without marker)
                val location = anchorState?.location

                if (location != null) {
                    templateContext
                        ?.getAppHostService(LocationMediator::class.java)
                        ?.setCameraAnchor(location)

                    val latLng = LatLng(location.latitude, location.longitude)
                    val position =
                        CameraPosition
                            .Builder()
                            .target(latLng)
                            .zoom(DEFAULT_ZOOM)
                            .build()

                    if (animate) {
                        map.animateCamera(
                            org.maplibre.android.camera.CameraUpdateFactory
                                .newCameraPosition(position),
                            1000, // 1 second animation
                        )
                    } else {
                        map.moveCamera(
                            org.maplibre.android.camera.CameraUpdateFactory
                                .newCameraPosition(position),
                        )
                    }
                } else {
                    // Try to maintain the previous camera location if available
                    templateContext?.getAppHostService(LocationMediator::class.java)?.let { mediator ->
                        val previousAnchor = mediator.cameraAnchor
                        if (previousAnchor != null) {
                            val latLng = LatLng(previousAnchor.latitude, previousAnchor.longitude)
                            val position =
                                CameraPosition
                                    .Builder()
                                    .target(latLng)
                                    .zoom(DEFAULT_ZOOM)
                                    .build()

                            map.moveCamera(
                                org.maplibre.android.camera.CameraUpdateFactory
                                    .newCameraPosition(position),
                            )
                        }
                    }
                }
            } else if (markerLocations.size == 1) {
                // Single marker: center on it with default zoom
                val location = markerLocations[0]
                templateContext
                    ?.getAppHostService(LocationMediator::class.java)
                    ?.setCameraAnchor(location)

                val latLng = LatLng(location.latitude, location.longitude)
                val position =
                    CameraPosition
                        .Builder()
                        .target(latLng)
                        .zoom(DEFAULT_ZOOM)
                        .build()

                if (animate) {
                    map.animateCamera(
                        org.maplibre.android.camera.CameraUpdateFactory
                            .newCameraPosition(position),
                        1000,
                    )
                } else {
                    map.moveCamera(
                        org.maplibre.android.camera.CameraUpdateFactory
                            .newCameraPosition(position),
                    )
                }
            } else {
                // Multiple markers: fit bounds to show all
                val boundsBuilder = LatLngBounds.Builder()
                for (location in markerLocations) {
                    boundsBuilder.include(LatLng(location.latitude, location.longitude))
                }
                val bounds = boundsBuilder.build()

                // Add padding around bounds (100dp converted to pixels)
                val padding = (100 * context.resources.displayMetrics.density).toInt()

                if (animate) {
                    map.animateCamera(
                        org.maplibre.android.camera.CameraUpdateFactory
                            .newLatLngBounds(bounds, padding),
                        1000,
                    )
                } else {
                    map.moveCamera(
                        org.maplibre.android.camera.CameraUpdateFactory
                            .newLatLngBounds(bounds, padding),
                    )
                }

                // Set camera anchor to first marker location
                templateContext
                    ?.getAppHostService(LocationMediator::class.java)
                    ?.setCameraAnchor(markerLocations[0])
            }
        }

        /**
         * Loads the marker icon into the map style and returns the icon ID.
         */
        private fun loadMarkerIcon(style: Style): String {
            val iconId = "marker-icon"
            val drawable = ContextCompat.getDrawable(context, com.android.car.templates.host.R.drawable.ic_map_marker)

            if (drawable != null) {
                val bitmap = drawableToBitmap(drawable)
                style.addImage(iconId, bitmap)
                Log.d(LogTags.TEMPLATE, "MapLibre: Loaded marker icon with ID: $iconId")
            } else {
                Log.e(LogTags.TEMPLATE, "MapLibre: Failed to load marker drawable")
            }

            return iconId
        }

        /**
         * Converts a Drawable to a Bitmap for use with MapLibre.
         */
        private fun drawableToBitmap(drawable: Drawable): Bitmap {
            val bitmap =
                Bitmap.createBitmap(
                    drawable.intrinsicWidth,
                    drawable.intrinsicHeight,
                    Bitmap.Config.ARGB_8888,
                )
            val canvas = Canvas(bitmap)
            drawable.setBounds(0, 0, canvas.width, canvas.height)
            drawable.draw(canvas)
            return bitmap
        }

        /**
         * Resolves a CarColor to an Android color integer.
         */
        private fun resolveMarkerColor(carColor: CarColor?): Int {
            val context = templateContext ?: return Color.RED

            return if (carColor != null) {
                CarColorUtils.resolveColor(
                    context,
                    carColor,
                    false, // isDark
                    Color.RED, // defaultColor
                    CarColorConstraints.UNCONSTRAINED,
                )
            } else {
                Color.RED
            }
        }

        /**
         * Converts a color integer to a color string for MapLibre (format: #RRGGBB or #AARRGGBB).
         */
        private fun colorIntToColorString(color: Int): String = String.format("#%06X", 0xFFFFFF and color)

        /**
         * Updates all markers (places and anchor) on the map.
         */
        private fun updateMarkers() {
            val manager = symbolManager ?: return
            val iconId = markerIconId ?: return

            // Clear existing markers
            if (placeSymbols.isNotEmpty()) {
                manager.delete(placeSymbols)
                placeSymbols.clear()
            }
            anchorSymbol?.let { manager.delete(it) }
            anchorSymbol = null

            // Add place markers
            for (place in placesState) {
                val location = place.location ?: continue
                val marker = place.marker ?: continue // Skip if no marker

                val color = resolveMarkerColor(marker.color)
                val symbol = createMarkerSymbol(location, color, iconId)
                placeSymbols.add(symbol)
            }

            // Add anchor marker
            anchorState?.let { anchor ->
                val location = anchor.location ?: return@let
                val marker = anchor.marker ?: return@let // Skip if no marker

                val color = resolveMarkerColor(marker.color)
                anchorSymbol = createMarkerSymbol(location, color, iconId)
            }

            Log.d(
                LogTags.TEMPLATE,
                "MapLibre: Updated markers - ${placeSymbols.size} places, " +
                    "${if (anchorSymbol != null) 1 else 0} anchor",
            )
        }

        /**
         * Creates a marker symbol at the given location with the specified color.
         */
        private fun createMarkerSymbol(
            location: androidx.car.app.model.CarLocation,
            color: Int,
            iconId: String,
        ): Symbol {
            val manager = symbolManager ?: throw IllegalStateException("SymbolManager not initialized")

            val colorString = colorIntToColorString(color)
            val latLng = LatLng(location.latitude, location.longitude)

            return manager.create(
                SymbolOptions()
                    .withLatLng(latLng)
                    .withIconImage(iconId)
                    .withIconColor(colorString)
                    .withIconAnchor("bottom"), // Anchor at bottom of teardrop pin
            )
        }
    }
