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
package com.android.car.templates.host.view.widgets.maps;

import android.content.Context;
import android.graphics.Rect;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.ContextThemeWrapper;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import androidx.car.app.model.Place;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleOwner;
import androidx.lifecycle.LifecycleRegistry;
import com.android.car.libraries.apphost.common.TemplateContext;
import com.android.car.libraries.apphost.view.widget.map.AbstractMapViewContainer;
import com.google.common.collect.ImmutableList;
import java.util.ArrayList;
import java.util.List;
import org.osmdroid.api.IMapController;
import org.osmdroid.tileprovider.tilesource.TileSourceFactory;
import org.osmdroid.util.BoundingBox;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.mylocation.GpsMyLocationProvider;
import org.osmdroid.views.overlay.mylocation.MyLocationNewOverlay;

/**
 * A layout that wraps an OpenStreetMap MapView and implements the Car App API for displaying
 * places and markers on a map.
 * 
 * <p>This container manages the lifecycle of the osmdroid MapView and handles:
 * <ul>
 *   <li>Place marker display and styling</li>
 *   <li>Anchor marker display</li>
 *   <li>Camera positioning and animation</li>
 *   <li>Current location overlay</li>
 *   <li>Map configuration for automotive safety</li>
 * </ul>
 */
public class OSMMapViewContainer extends AbstractMapViewContainer {
    
    // Default camera position (San Francisco)
    private static final double DEFAULT_LATITUDE = 37.7749;
    private static final double DEFAULT_LONGITUDE = -122.4194;
    private static final int CAMERA_ANIMATION_DURATION_MS = 500;

    @SuppressWarnings("nullness")
    private final LifecycleRegistry mLifecycleRegistry = new LifecycleRegistry(this);

    private MapView mMapView;
    private IMapController mMapController;
    private MyLocationNewOverlay mLocationOverlay;
    private TemplateContext mTemplateContext;
    private ViewTreeObserver.OnGlobalLayoutListener mLayoutListener;

    /** Track previous dimensions to detect actual size changes */
    private int mLastWidth = -1;
    private int mLastHeight = -1;
    
    /** Current map padding for visible area */
    private int mMapPaddingLeft = 0;
    private int mMapPaddingTop = 0;
    private int mMapPaddingRight = 0;
    private int mMapPaddingBottom = 0;

    /** The min, max, and default zoom levels */
    private double mMinZoomLevel;
    private double mMaxZoomLevel;
    private double mDefaultZoomLevel;
    
    /** Padding for camera bounds calculations */
    private int mCameraPadding;

    /** Lifecycle and update state flags */
    private boolean mIsCreated = false;
    private boolean mIsStarted = false;
    private boolean mIsMapReady = false;
    
    /** Dirty flags for deferred updates */
    private boolean mIsAnchorDirty = false;
    private boolean mArePlacesDirty = false;
    
    /** Current data */
    private final List<Marker> mPlaceMarkers = new ArrayList<>();
    @Nullable private Marker mAnchorMarker;
    @Nullable private Place mAnchor;
    private List<Place> mPlaces = ImmutableList.of();
    private boolean mCurrentLocationEnabled = false;

    /** Whether the view has ever completed a successful update */
    private boolean mHasUpdated = false;

    /**
     * Instantiates a new OSM map view container.
     */
    public OSMMapViewContainer(
            Context context, @Nullable AttributeSet attrs, int defStyleAttr, int defStyleRes) {
        super(context, attrs, defStyleAttr, defStyleRes);
        loadDimensions();
        
        // Create and add MapView immediately in constructor (like MapViewStubContainer does)
        initializeMapView();
        
        // Add layout listener to handle size changes
        setupLayoutListener();
        
        mLifecycleRegistry.addObserver(this);
    }

    /** Instantiates a new OSM map view container. */
    public OSMMapViewContainer(Context context) {
        this(context, null, 0, 0);
    }

    /** Instantiates a new OSM map view container. */
    public OSMMapViewContainer(Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0, 0);
    }

    /** Instantiates a new OSM map view container. */
    public OSMMapViewContainer(Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        this(context, attrs, defStyleAttr, 0);
    }

    /** Returns an OSMMapViewContainer instance */
    public static AbstractMapViewContainer create(Context context, int theme) {
        return (AbstractMapViewContainer)
                View.inflate(
                        new ContextThemeWrapper(context, theme), 
                        com.android.car.templates.host.R.layout.osm_map_view_container_layout, 
                        null);
    }

    /** Returns an OSMMapViewContainer instance */
    public static OSMMapViewContainer create(Context context) {
        return (OSMMapViewContainer)
                View.inflate(
                        context, 
                        com.android.car.templates.host.R.layout.osm_map_view_container_layout, 
                        null);
    }

    @Override
    public void setTemplateContext(TemplateContext templateContext) {
        mTemplateContext = templateContext;
        // Update map insets when template context is set/changed
        updateMapInsets();
    }

    @NonNull
    @Override
    public Lifecycle getLifecycle() {
        return mLifecycleRegistry;
    }

    @NonNull
    @Override
    public LifecycleRegistry getLifecycleRegistry() {
        return mLifecycleRegistry;
    }

    @Override
    public void onCreate(LifecycleOwner owner) {
        mIsCreated = true;
        // MapView already created in constructor, mark as ready
        if (mMapView != null) {
            mIsMapReady = true;
            updateMapInsets();
            updateCurrentLocation();
            update("on_create");
        }
    }

    @Override
    public void onStart(LifecycleOwner owner) {
        mIsStarted = true;
        if (mMapView != null) {
            mMapView.onResume();
        }
        updateMapInsets();
        update("on_start");
    }

    @Override
    public void onResume(LifecycleOwner owner) {
        if (mMapView != null) {
            mMapView.onResume();
        }
    }

    @Override
    public void onPause(LifecycleOwner owner) {
        if (mMapView != null) {
            mMapView.onPause();
        }
    }

    @Override
    public void onStop(LifecycleOwner owner) {
        mIsStarted = false;
        if (mMapView != null) {
            mMapView.onPause();
        }
    }

    @Override
    public void onDestroy(LifecycleOwner owner) {
        mIsCreated = false;
        mIsMapReady = false;
        
        // Remove layout listener
        if (mLayoutListener != null && getViewTreeObserver().isAlive()) {
            getViewTreeObserver().removeOnGlobalLayoutListener(mLayoutListener);
            mLayoutListener = null;
        }
        
        if (mMapView != null) {
            mMapView.onDetach();
            removeView(mMapView);
            mMapView = null;
        }
        mMapController = null;
        mLocationOverlay = null;
    }

    @Override
    public void setCurrentLocationEnabled(boolean enable) {
        mCurrentLocationEnabled = enable;
        updateCurrentLocation();
    }

    @Override
    public void setAnchor(@Nullable Place anchor) {
        mIsAnchorDirty = true;
        mAnchor = anchor;
        update("set_anchor");
    }

    @Override
    public void setPlaces(List<Place> places) {
        if (places == null) {
            places = ImmutableList.of();
        }
        
        // Check if places actually changed
        if (mPlaces.containsAll(places) && places.containsAll(mPlaces)) {
            return;
        }
        
        mArePlacesDirty = true;
        mPlaces = places;
        update("set_places");
    }

    @VisibleForTesting(otherwise = VisibleForTesting.NONE)
    public List<Place> getPlaces() {
        return mPlaces;
    }

    /**
     * Initializes the osmdroid MapView and configures it for automotive use.
     * Called from constructor to match MapViewStubContainer pattern.
     */
    private void initializeMapView() {
        Context context = getContext();
        
        // Create MapView programmatically
        mMapView = new MapView(context);
        FrameLayout.LayoutParams layoutParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT);
        mMapView.setLayoutParams(layoutParams);
        addView(mMapView, 0);

        // Configure tile source
        mMapView.setTileSource(TileSourceFactory.MAPNIK);

        // Disable gestures for automotive safety
        mMapView.setMultiTouchControls(false);
        mMapView.setBuiltInZoomControls(false);
        mMapView.setVerticalMapRepetitionEnabled(false);
        mMapView.setHorizontalMapRepetitionEnabled(false);

        // Set zoom limits
        mMapView.setMaxZoomLevel(mMaxZoomLevel);
        mMapView.setMinZoomLevel(mMinZoomLevel);

        // Get map controller
        mMapController = mMapView.getController();
        mMapController.setZoom(mDefaultZoomLevel);
        mMapController.setCenter(new GeoPoint(DEFAULT_LATITUDE, DEFAULT_LONGITUDE));

        // Initialize location overlay (but don't enable it yet)
        mLocationOverlay = new MyLocationNewOverlay(new GpsMyLocationProvider(context), mMapView);
        mMapView.getOverlays().add(mLocationOverlay);
        
        // CRITICAL: Disable any clipping that might restrict tile rendering
        mMapView.setClipToOutline(false);
        mMapView.setClipToPadding(false);
        mMapView.setClipChildren(false);
        
        // Enable hardware acceleration for better rendering
        mMapView.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        
        // Ensure MapView is not scaled or translated
        mMapView.setScaleX(1.0f);
        mMapView.setScaleY(1.0f);
        mMapView.setTranslationX(0f);
        mMapView.setTranslationY(0f);
        mMapView.setPivotX(0f);
        mMapView.setPivotY(0f);
        
        // CRITICAL: Set tilesScaleFactor to 1.0 to prevent osmdroid from scaling tiles incorrectly
        // This is a known issue where osmdroid can render tiles at wrong scales on high-DPI displays
        mMapView.setTilesScaleFactor(1.0f);
        mMapView.setTilesScaledToDpi(true);
        
        // Force initial invalidation to trigger tile loading
        post(() -> {
            if (mMapView != null) {
                mMapView.invalidate();
                android.util.Log.d("OSMMapViewContainer", "MapView initialized: width=" + mMapView.getWidth() 
                    + ", height=" + mMapView.getHeight()
                    + ", scaleX=" + mMapView.getScaleX() + ", scaleY=" + mMapView.getScaleY()
                    + ", translationX=" + mMapView.getTranslationX() + ", translationY=" + mMapView.getTranslationY()
                    + ", tilesScaleFactor=" + mMapView.getTilesScaleFactor());
            }
        });
        
        // Note: mIsMapReady will be set to true in onCreate() or onLayout()
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        // Force full-screen measurement - always use exact parent dimensions
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int height = MeasureSpec.getSize(heightMeasureSpec);
        
        android.util.Log.d("OSMMapViewContainer", "onMeasure: width=" + width + ", height=" + height 
            + ", widthMode=" + MeasureSpec.getMode(widthMeasureSpec) 
            + ", heightMode=" + MeasureSpec.getMode(heightMeasureSpec));
        
        // Always measure as exactly the size the parent wants
        setMeasuredDimension(width, height);
        
        // Ensure inner MapView also gets measured at full size
        if (mMapView != null) {
            int childWidthSpec = MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY);
            int childHeightSpec = MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY);
            mMapView.measure(childWidthSpec, childHeightSpec);
        }
    }
    
    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        int width = right - left;
        int height = bottom - top;
        
        android.util.Log.d("OSMMapViewContainer", "onLayout: changed=" + changed 
            + ", width=" + width + ", height=" + height
            + ", left=" + left + ", top=" + top + ", right=" + right + ", bottom=" + bottom);
        
        // Layout inner MapView to fill the entire container
        if (mMapView != null) {
            mMapView.layout(0, 0, width, height);
            
            // CRITICAL: Clear any clip bounds that Android might have set
            // This is likely the root cause - the View system may be setting clip bounds
            // based on the visible area, which restricts tile rendering
            mMapView.setClipBounds(null);
            setClipBounds(null);
            
            // Force MapView to use full bounds for drawing
            android.graphics.Rect drawingRect = new android.graphics.Rect(0, 0, width, height);
            mMapView.getDrawingRect(drawingRect);
            
            // Log actual MapView dimensions after layout
            android.util.Log.d("OSMMapViewContainer", "MapView after layout: width=" + mMapView.getWidth() 
                + ", height=" + mMapView.getHeight()
                + ", measuredWidth=" + mMapView.getMeasuredWidth()
                + ", measuredHeight=" + mMapView.getMeasuredHeight()
                + ", clipBounds=" + mMapView.getClipBounds());
        }
        
        // Track dimension changes
        if (width != mLastWidth || height != mLastHeight) {
            mLastWidth = width;
            mLastHeight = height;
            
            android.util.Log.d("OSMMapViewContainer", "Dimensions changed to: " + width + "x" + height);
            
            // Update map insets for the new dimensions
            updateMapInsets();
            
            // Trigger update if conditions are met
            if (mMapView != null && mIsMapReady && mIsStarted) {
                update("on_dimension_change");
            }
        }
    }

    /**
     * Sets up a global layout listener to detect dimension changes.
     * Filters events to only respond to actual dimension changes, not padding/inset updates.
     */
    private void setupLayoutListener() {
        mLayoutListener = () -> {
            if (mMapView != null && mMapView.isLaidOut()) {
                int currentWidth = getWidth();
                int currentHeight = getHeight();
                
                android.util.Log.d("OSMMapViewContainer", "Layout listener: width=" + currentWidth + ", height=" + currentHeight);
                
                // Only process if we have valid dimensions
                if (currentWidth > 0 && currentHeight > 0) {
                    // Defensive check - ensure our own layout params are correct
                    ViewGroup.LayoutParams ourParams = getLayoutParams();
                    if (ourParams != null) {
                        android.util.Log.d("OSMMapViewContainer", "Layout params: width=" + ourParams.width + ", height=" + ourParams.height);
                        
                        // If we're supposed to be full-screen but dimensions don't match parent
                        if (ourParams.width != currentWidth || ourParams.height != currentHeight) {
                            // Our parent set explicit dimensions - trust those
                            // Just ensure MapView matches our size
                            ViewGroup.LayoutParams mapParams = mMapView.getLayoutParams();
                            if (mapParams.width != LayoutParams.MATCH_PARENT || 
                                mapParams.height != LayoutParams.MATCH_PARENT) {
                                mapParams.width = LayoutParams.MATCH_PARENT;
                                mapParams.height = LayoutParams.MATCH_PARENT;
                                mMapView.setLayoutParams(mapParams);
                            }
                        }
                    }
                    
                    // Update insets on any layout change
                    updateMapInsets();
                }
            }
        };
        
        getViewTreeObserver().addOnGlobalLayoutListener(mLayoutListener);
    }

    /**
     * Updates the current location overlay visibility.
     */
    private void updateCurrentLocation() {
        if (mLocationOverlay == null) {
            return;
        }

        if (mCurrentLocationEnabled) {
            mLocationOverlay.enableMyLocation();
            mLocationOverlay.enableFollowLocation();
        } else {
            mLocationOverlay.disableMyLocation();
            mLocationOverlay.disableFollowLocation();
        }
    }

    /**
     * Updates the map insets based on the visible area from the template context.
     * This keeps the map full-screen but adjusts camera calculations to focus on the visible area.
     * Follows the same pattern as MapViewStubContainer.
     */
    private void updateMapInsets() {
        if (mTemplateContext == null || mMapView == null) {
            return;
        }
        
        // WORKAROUND: Do NOT use stable area for map padding
        // Using the stable area was causing the map tiles to only render in the visible portion
        // Instead, always use zero padding so the map renders full-screen
        // The card overlay will naturally obscure part of the map, but tiles will render everywhere
        mMapPaddingLeft = 0;
        mMapPaddingTop = 0;
        mMapPaddingRight = 0;
        mMapPaddingBottom = 0;
        
        android.util.Log.d("OSMMapViewContainer", "Map padding set to zero - map will render full-screen");
        
        // CRITICAL FIX: Force osmdroid to reset its internal viewport and redraw all tiles
        // osmdroid appears to cache viewport calculations, so we need to explicitly invalidate
        if (mMapView != null) {
            // CRITICAL: Explicitly clear any clip bounds that may have been set
            mMapView.setClipBounds(null);
            setClipBounds(null);
            
            // Ensure view is not clipped at all
            mMapView.setClipToOutline(false);
            mMapView.setClipToPadding(false);
            mMapView.setClipChildren(false);
            
            // Force redraw of all tiles by invalidating the entire view
            mMapView.invalidate();
            
            // Reset MapView's internal overlay manager to ensure it redraws
            mMapView.postInvalidate();
            
            android.util.Log.d("OSMMapViewContainer", "Forced MapView full invalidation and cleared clip bounds");
        }
        
        // Note: osmdroid doesn't have a setPadding() method like Google Maps
        // The padding values are used in updateCamera() to adjust the camera bounds
    }

    /**
     * Main update method called whenever map data changes.
     * 
     * @param updateReason a string indicating the reason for the update (for logging)
     */
    private void update(String updateReason) {
        // Three conditions must be met before updating (matching MapViewStubContainer logic):
        // 1. MapView must be initialized and ready
        // 2. View must have gone through a layout pass  
        // 3. View must be in STARTED state
        if (!mIsMapReady || mMapView == null || !mMapView.isLaidOut() || !mIsStarted) {
            return;
        }

        // Animate camera on subsequent updates, but not the first time
        updatePlaceMarkers();
        updateAnchorMarker();
        updateCamera(mHasUpdated);
        mHasUpdated = true;
    }

    /**
     * Updates the place markers on the map.
     */
    private void updatePlaceMarkers() {
        if (!mArePlacesDirty || mMapView == null) {
            return;
        }

        // Remove existing place markers
        for (Marker marker : mPlaceMarkers) {
            mMapView.getOverlays().remove(marker);
        }
        mPlaceMarkers.clear();

        // Add new place markers
        Context context = getContext();
        for (Place place : mPlaces) {
            if (place.getLocation() == null) {
                continue;
            }

            // Skip null (invisible) markers
            if (place.getMarker() != null) {
                Marker marker = OSMMarkerHelper.createMarkerFromPlace(
                        context, place, mMapView, false);
                if (marker != null) {
                    mPlaceMarkers.add(marker);
                    mMapView.getOverlays().add(marker);
                }
            }
        }

        mArePlacesDirty = false;
        mMapView.invalidate();
    }

    /**
     * Updates the anchor marker on the map.
     */
    private void updateAnchorMarker() {
        if (!mIsAnchorDirty || mMapView == null) {
            return;
        }

        // Remove existing anchor marker
        if (mAnchorMarker != null) {
            mMapView.getOverlays().remove(mAnchorMarker);
            mAnchorMarker = null;
        }

        // Add new anchor marker if present
        if (mAnchor != null && mAnchor.getLocation() != null) {
            Context context = getContext();
            mAnchorMarker = OSMMarkerHelper.createMarkerFromPlace(
                    context, mAnchor, mMapView, true);
            if (mAnchorMarker != null) {
                mMapView.getOverlays().add(mAnchorMarker);
            }
        }

        mIsAnchorDirty = false;
        mMapView.invalidate();
    }

    /**
     * Updates the camera position to show all places and anchor.
     * Accounts for map padding to ensure markers are visible in the unobstructed area.
     * 
     * @param animate whether to animate the camera movement
     */
    private void updateCamera(boolean animate) {
        if (mMapView == null || mMapController == null) {
            return;
        }

        // Calculate bounding box for all places and anchor
        BoundingBox bounds = OSMMarkerHelper.calculateBoundingBox(mPlaces, mAnchor);
        
        if (bounds == null) {
            // No valid points, center on default location
            if (!mHasUpdated) {
                mMapController.setCenter(new GeoPoint(DEFAULT_LATITUDE, DEFAULT_LONGITUDE));
            }
            return;
        }

        // Calculate effective padding considering both the base camera padding and the map insets
        // Use the maximum of camera padding and map padding for each side to ensure visibility
        int effectivePaddingLeft = Math.max(mCameraPadding, mMapPaddingLeft);
        int effectivePaddingTop = Math.max(mCameraPadding, mMapPaddingTop);
        int effectivePaddingRight = Math.max(mCameraPadding, mMapPaddingRight);
        int effectivePaddingBottom = Math.max(mCameraPadding, mMapPaddingBottom);
        
        // osmdroid's zoomToBoundingBox uses a single padding value for all sides
        // Use the maximum padding to ensure all markers are visible
        int maxPadding = Math.max(
            Math.max(effectivePaddingLeft, effectivePaddingRight),
            Math.max(effectivePaddingTop, effectivePaddingBottom)
        );
        
        // Zoom to show all markers with effective padding
        if (animate) {
            mMapView.zoomToBoundingBox(bounds, true, maxPadding, 
                    (long) CAMERA_ANIMATION_DURATION_MS, (long) mMaxZoomLevel);
        } else {
            mMapView.zoomToBoundingBox(bounds, false, maxPadding);
        }
    }

    /**
     * Loads dimension resources for zoom levels and padding.
     */
    private void loadDimensions() {
        TypedValue outValue = new TypedValue();
        
        getResources().getValue(
                com.android.car.templates.host.R.dimen.osm_min_zoom_level, outValue, true);
        mMinZoomLevel = (double) outValue.getFloat();
        
        getResources().getValue(
                com.android.car.templates.host.R.dimen.osm_default_zoom_level, outValue, true);
        mDefaultZoomLevel = (double) outValue.getFloat();
        
        getResources().getValue(
                com.android.car.templates.host.R.dimen.osm_max_zoom_level, outValue, true);
        mMaxZoomLevel = (double) outValue.getFloat();
        
        mCameraPadding = (int) getResources().getDimension(
                com.android.car.templates.host.R.dimen.osm_camera_padding);
    }
}
