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

import static androidx.car.app.model.CarColor.TYPE_BLUE;
import static androidx.car.app.model.CarColor.TYPE_CUSTOM;
import static androidx.car.app.model.CarColor.TYPE_DEFAULT;
import static androidx.car.app.model.CarColor.TYPE_GREEN;
import static androidx.car.app.model.CarColor.TYPE_PRIMARY;
import static androidx.car.app.model.CarColor.TYPE_RED;
import static androidx.car.app.model.CarColor.TYPE_SECONDARY;
import static androidx.car.app.model.CarColor.TYPE_YELLOW;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.drawable.Drawable;
import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.car.app.model.CarColor;
import androidx.car.app.model.CarLocation;
import androidx.car.app.model.Place;
import androidx.car.app.model.PlaceMarker;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.drawable.DrawableCompat;

import com.android.car.templates.host.R;

import java.util.ArrayList;
import java.util.List;
import org.osmdroid.util.BoundingBox;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;

/**
 * Helper class for converting Car App API models to osmdroid API objects.
 * 
 * <p>This class provides utilities for:
 * <ul>
 *   <li>Converting CarLocation to GeoPoint</li>
 *   <li>Creating osmdroid Markers from Place objects</li>
 *   <li>Applying PlaceMarker styling to osmdroid markers</li>
 *   <li>Converting CarColor to Android ColorInt</li>
 *   <li>Calculating bounding boxes for camera positioning</li>
 * </ul>
 */
public class OSMMarkerHelper {

    // Default colors for standard CarColor types
    private static final int DEFAULT_BLUE_COLOR = 0xFF2196F3;
    private static final int DEFAULT_RED_COLOR = 0xFFF44336;
    private static final int DEFAULT_GREEN_COLOR = 0xFF4CAF50;
    private static final int DEFAULT_YELLOW_COLOR = 0xFFFFEB3B;
    private static final int DEFAULT_PRIMARY_COLOR = 0xFF2196F3;
    private static final int DEFAULT_SECONDARY_COLOR = 0xFF03DAC5;
    private static final int DEFAULT_MARKER_COLOR = 0xFF2196F3;

    // Padding factor for single-point bounding boxes (degrees)
    private static final double SINGLE_POINT_PADDING = 0.01;

    private OSMMarkerHelper() {
        // Utility class - prevent instantiation
    }

    /**
     * Converts a CarLocation to an osmdroid GeoPoint.
     *
     * @param carLocation the CarLocation to convert
     * @return the corresponding GeoPoint, or null if carLocation is null or has invalid coordinates
     */
    @Nullable
    public static GeoPoint toGeoPoint(@Nullable CarLocation carLocation) {
        if (carLocation == null) {
            return null;
        }

        double latitude = carLocation.getLatitude();
        double longitude = carLocation.getLongitude();

        // Validate coordinates
        if (!isValidLatitude(latitude) || !isValidLongitude(longitude)) {
            return null;
        }

        return new GeoPoint(latitude, longitude);
    }

    /**
     * Creates an osmdroid Marker from a Place object.
     *
     * @param context the context
     * @param place the Place to create a marker for
     * @param mapView the MapView that will contain the marker
     * @param isAnchor whether this is an anchor marker (uses different styling)
     * @return the created Marker, or null if the place location is invalid
     */
    @Nullable
    public static Marker createMarkerFromPlace(
            @NonNull Context context,
            @NonNull Place place,
            @NonNull MapView mapView,
            boolean isAnchor) {
        GeoPoint geoPoint = toGeoPoint(place.getLocation());
        if (geoPoint == null) {
            return null;
        }

        Marker marker = new Marker(mapView);
        marker.setPosition(geoPoint);
        marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);

        // Apply marker styling
        PlaceMarker placeMarker = place.getMarker();
        applyMarkerStyle(context, marker, placeMarker, isAnchor);

        return marker;
    }

    /**
     * Applies PlaceMarker styling to an osmdroid Marker.
     *
     * @param context the context
     * @param marker the osmdroid marker to style
     * @param placeMarker the PlaceMarker containing style information (can be null)
     * @param isAnchor whether this is an anchor marker
     */
    public static void applyMarkerStyle(
            @NonNull Context context,
            @NonNull Marker marker,
            @Nullable PlaceMarker placeMarker,
            boolean isAnchor) {
        
        // Choose the base drawable
        int drawableRes = isAnchor 
                ? R.drawable.ic_map_marker_anchor
                : R.drawable.ic_map_marker_default;

        Drawable drawable = ContextCompat.getDrawable(context, drawableRes);
        if (drawable == null) {
            return;
        }

        // Apply color tinting if PlaceMarker has a color
        if (placeMarker != null && placeMarker.getColor() != null && !isAnchor) {
            CarColor carColor = placeMarker.getColor();
            int androidColor = carColorToAndroidColor(carColor, context);
            
            // Wrap drawable to allow tinting
            drawable = DrawableCompat.wrap(drawable.mutate());
            DrawableCompat.setTint(drawable, androidColor);
        }

        marker.setIcon(drawable);
    }

    /**
     * Converts a CarColor to an Android ColorInt.
     *
     * @param carColor the CarColor to convert
     * @param context the context (unused in this simple implementation, but kept for future use)
     * @return the corresponding Android color integer
     */
    @ColorInt
    public static int carColorToAndroidColor(@NonNull CarColor carColor, @NonNull Context context) {
        int type = carColor.getType();
        
        switch (type) {
            case TYPE_DEFAULT:
                return DEFAULT_MARKER_COLOR;
            case TYPE_PRIMARY:
                return DEFAULT_PRIMARY_COLOR;
            case TYPE_SECONDARY:
                return DEFAULT_SECONDARY_COLOR;
            case TYPE_RED:
                return DEFAULT_RED_COLOR;
            case TYPE_GREEN:
                return DEFAULT_GREEN_COLOR;
            case TYPE_BLUE:
                return DEFAULT_BLUE_COLOR;
            case TYPE_YELLOW:
                return DEFAULT_YELLOW_COLOR;
            case TYPE_CUSTOM:
                // For custom colors, use the color directly
                return carColor.getColor();
            default:
                return DEFAULT_MARKER_COLOR;
        }
    }

    /**
     * Calculates a BoundingBox that contains all the given places and anchor.
     *
     * @param places the list of places to include
     * @param anchor the anchor place (can be null)
     * @return the BoundingBox containing all points, or null if no valid points exist
     */
    @Nullable
    public static BoundingBox calculateBoundingBox(
            @Nullable List<Place> places,
            @Nullable Place anchor) {
        
        List<GeoPoint> geoPoints = new ArrayList<>();

        // Add all place locations
        if (places != null) {
            for (Place place : places) {
                GeoPoint geoPoint = toGeoPoint(place.getLocation());
                if (geoPoint != null) {
                    geoPoints.add(geoPoint);
                }
            }
        }

        // Add anchor location
        if (anchor != null) {
            GeoPoint anchorPoint = toGeoPoint(anchor.getLocation());
            if (anchorPoint != null) {
                geoPoints.add(anchorPoint);
            }
        }

        if (geoPoints.isEmpty()) {
            return null;
        }

        // If only one point, create a small bounding box around it
        if (geoPoints.size() == 1) {
            GeoPoint point = geoPoints.get(0);
            return new BoundingBox(
                    point.getLatitude() + SINGLE_POINT_PADDING,
                    point.getLongitude() + SINGLE_POINT_PADDING,
                    point.getLatitude() - SINGLE_POINT_PADDING,
                    point.getLongitude() - SINGLE_POINT_PADDING);
        }

        // Multiple points - calculate actual bounds
        return BoundingBox.fromGeoPoints(geoPoints);
    }

    /**
     * Validates that a latitude value is within valid range.
     *
     * @param latitude the latitude to validate
     * @return true if valid, false otherwise
     */
    private static boolean isValidLatitude(double latitude) {
        return latitude >= -90.0 && latitude <= 90.0;
    }

    /**
     * Validates that a longitude value is within valid range.
     *
     * @param longitude the longitude to validate
     * @return true if valid, false otherwise
     */
    private static boolean isValidLongitude(double longitude) {
        return longitude >= -180.0 && longitude <= 180.0;
    }
}
