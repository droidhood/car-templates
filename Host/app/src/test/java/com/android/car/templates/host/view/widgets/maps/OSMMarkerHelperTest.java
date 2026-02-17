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

import static com.google.common.truth.Truth.assertThat;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import android.content.Context;
import androidx.car.app.model.CarColor;
import androidx.car.app.model.CarLocation;
import androidx.car.app.model.Place;
import androidx.car.app.model.PlaceMarker;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.osmdroid.util.BoundingBox;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.views.MapView;
import org.osmdroid.views.overlay.Marker;

/**
 * Unit tests for {@link OSMMarkerHelper}.
 */
@RunWith(AndroidJUnit4.class)
public class OSMMarkerHelperTest {

    private Context mContext;
    private MapView mMapView;

    @Before
    public void setUp() {
        mContext = ApplicationProvider.getApplicationContext();
        mMapView = new MapView(mContext);
    }

    @Test
    public void toGeoPoint_validLocation_returnsGeoPoint() {
        CarLocation carLocation = CarLocation.create(37.7749, -122.4194);
        
        GeoPoint geoPoint = OSMMarkerHelper.toGeoPoint(carLocation);
        
        assertNotNull(geoPoint);
        assertThat(geoPoint.getLatitude()).isWithin(0.0001).of(37.7749);
        assertThat(geoPoint.getLongitude()).isWithin(0.0001).of(-122.4194);
    }

    @Test
    public void toGeoPoint_nullLocation_returnsNull() {
        GeoPoint geoPoint = OSMMarkerHelper.toGeoPoint(null);
        
        assertNull(geoPoint);
    }

    @Test
    public void toGeoPoint_invalidLatitude_returnsNull() {
        CarLocation carLocation = CarLocation.create(91.0, -122.4194);
        
        GeoPoint geoPoint = OSMMarkerHelper.toGeoPoint(carLocation);
        
        assertNull(geoPoint);
    }

    @Test
    public void toGeoPoint_invalidLongitude_returnsNull() {
        CarLocation carLocation = CarLocation.create(37.7749, -181.0);
        
        GeoPoint geoPoint = OSMMarkerHelper.toGeoPoint(carLocation);
        
        assertNull(geoPoint);
    }

    @Test
    public void createMarkerFromPlace_validPlace_returnsMarker() {
        Place place = new Place.Builder(CarLocation.create(37.7749, -122.4194))
                .setMarker(new PlaceMarker.Builder().build())
                .build();
        
        Marker marker = OSMMarkerHelper.createMarkerFromPlace(mContext, place, mMapView, false);
        
        assertNotNull(marker);
        assertThat(marker.getPosition().getLatitude()).isWithin(0.0001).of(37.7749);
        assertThat(marker.getPosition().getLongitude()).isWithin(0.0001).of(-122.4194);
    }

    @Test
    public void createMarkerFromPlace_nullLocation_returnsNull() {
        Place place = new Place.Builder(null)
                .setMarker(new PlaceMarker.Builder().build())
                .build();
        
        Marker marker = OSMMarkerHelper.createMarkerFromPlace(mContext, place, mMapView, false);
        
        assertNull(marker);
    }

    @Test
    public void carColorToAndroidColor_default_returnsDefaultColor() {
        int color = OSMMarkerHelper.carColorToAndroidColor(CarColor.DEFAULT, mContext);
        
        assertThat(color).isEqualTo(0xFF2196F3);
    }

    @Test
    public void carColorToAndroidColor_primary_returnsPrimaryColor() {
        int color = OSMMarkerHelper.carColorToAndroidColor(CarColor.PRIMARY, mContext);
        
        assertThat(color).isEqualTo(0xFF2196F3);
    }

    @Test
    public void carColorToAndroidColor_red_returnsRedColor() {
        int color = OSMMarkerHelper.carColorToAndroidColor(CarColor.RED, mContext);
        
        assertThat(color).isEqualTo(0xFFF44336);
    }

    @Test
    public void carColorToAndroidColor_blue_returnsBlueColor() {
        int color = OSMMarkerHelper.carColorToAndroidColor(CarColor.BLUE, mContext);
        
        assertThat(color).isEqualTo(0xFF2196F3);
    }

    @Test
    public void carColorToAndroidColor_green_returnsGreenColor() {
        int color = OSMMarkerHelper.carColorToAndroidColor(CarColor.GREEN, mContext);
        
        assertThat(color).isEqualTo(0xFF4CAF50);
    }

    @Test
    public void carColorToAndroidColor_custom_returnsCustomColor() {
        int customColor = 0xFFAABBCC;
        CarColor carColor = CarColor.createCustom(customColor, customColor);
        
        int color = OSMMarkerHelper.carColorToAndroidColor(carColor, mContext);
        
        assertThat(color).isEqualTo(customColor);
    }

    @Test
    public void calculateBoundingBox_emptyList_returnsNull() {
        BoundingBox bounds = OSMMarkerHelper.calculateBoundingBox(Collections.emptyList(), null);
        
        assertNull(bounds);
    }

    @Test
    public void calculateBoundingBox_singlePlace_returnsSmallBounds() {
        Place place = new Place.Builder(CarLocation.create(37.7749, -122.4194))
                .build();
        List<Place> places = Collections.singletonList(place);
        
        BoundingBox bounds = OSMMarkerHelper.calculateBoundingBox(places, null);
        
        assertNotNull(bounds);
        assertThat(bounds.getCenterLatitude()).isWithin(0.0001).of(37.7749);
        assertThat(bounds.getCenterLongitude()).isWithin(0.0001).of(-122.4194);
    }

    @Test
    public void calculateBoundingBox_multiplePlaces_returnsCorrectBounds() {
        Place place1 = new Place.Builder(CarLocation.create(37.7749, -122.4194))
                .build();
        Place place2 = new Place.Builder(CarLocation.create(37.8049, -122.4494))
                .build();
        List<Place> places = Arrays.asList(place1, place2);
        
        BoundingBox bounds = OSMMarkerHelper.calculateBoundingBox(places, null);
        
        assertNotNull(bounds);
        assertThat(bounds.getLatNorth()).isAtLeast(37.8049);
        assertThat(bounds.getLatSouth()).isAtMost(37.7749);
        assertThat(bounds.getLonWest()).isAtMost(-122.4494);
        assertThat(bounds.getLonEast()).isAtLeast(-122.4194);
    }

    @Test
    public void calculateBoundingBox_withAnchor_includesAnchor() {
        Place place = new Place.Builder(CarLocation.create(37.7749, -122.4194))
                .build();
        Place anchor = new Place.Builder(CarLocation.create(37.8049, -122.4494))
                .build();
        List<Place> places = Collections.singletonList(place);
        
        BoundingBox bounds = OSMMarkerHelper.calculateBoundingBox(places, anchor);
        
        assertNotNull(bounds);
        assertThat(bounds.getLatNorth()).isAtLeast(37.8049);
        assertThat(bounds.getLatSouth()).isAtMost(37.7749);
    }

    @Test
    public void calculateBoundingBox_nullPlaces_onlyAnchor() {
        Place anchor = new Place.Builder(CarLocation.create(37.7749, -122.4194))
                .build();
        
        BoundingBox bounds = OSMMarkerHelper.calculateBoundingBox(null, anchor);
        
        assertNotNull(bounds);
        assertThat(bounds.getCenterLatitude()).isWithin(0.0001).of(37.7749);
    }
}
