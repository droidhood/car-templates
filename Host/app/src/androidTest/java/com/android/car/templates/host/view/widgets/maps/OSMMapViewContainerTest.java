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

import android.content.Context;
import androidx.car.app.model.CarLocation;
import androidx.car.app.model.Place;
import androidx.car.app.model.PlaceMarker;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleOwner;
import androidx.lifecycle.LifecycleRegistry;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.android.car.libraries.apphost.common.TemplateContext;
import java.util.Arrays;
import java.util.List;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

/**
 * Integration tests for {@link OSMMapViewContainer}.
 */
@RunWith(AndroidJUnit4.class)
public class OSMMapViewContainerTest {

    private Context mContext;
    private OSMMapViewContainer mMapContainer;
    private TestLifecycleOwner mLifecycleOwner;

    @Mock
    private TemplateContext mTemplateContext;

    @Before
    public void setUp() {
        MockitoAnnotations.openMocks(this);
        mContext = ApplicationProvider.getApplicationContext();
        mMapContainer = new OSMMapViewContainer(mContext);
        mLifecycleOwner = new TestLifecycleOwner();
        mMapContainer.setTemplateContext(mTemplateContext);
    }

    @Test
    public void create_returnsNonNullInstance() {
        OSMMapViewContainer container = OSMMapViewContainer.create(mContext);
        
        assertNotNull(container);
    }

    @Test
    public void getLifecycleRegistry_returnsNonNull() {
        LifecycleRegistry registry = mMapContainer.getLifecycleRegistry();
        
        assertNotNull(registry);
    }

    @Test
    public void setPlaces_storesPlaces() {
        Place place1 = new Place.Builder(CarLocation.create(37.7749, -122.4194))
                .setMarker(new PlaceMarker.Builder().build())
                .build();
        Place place2 = new Place.Builder(CarLocation.create(37.8049, -122.4494))
                .setMarker(new PlaceMarker.Builder().build())
                .build();
        List<Place> places = Arrays.asList(place1, place2);
        
        mMapContainer.setPlaces(places);
        
        assertThat(mMapContainer.getPlaces()).containsExactlyElementsIn(places);
    }

    @Test
    public void setPlaces_nullList_storesEmptyList() {
        mMapContainer.setPlaces(null);
        
        assertThat(mMapContainer.getPlaces()).isEmpty();
    }

    @Test
    public void setPlaces_samePlaces_doesNotTriggerUpdate() {
        Place place = new Place.Builder(CarLocation.create(37.7749, -122.4194))
                .setMarker(new PlaceMarker.Builder().build())
                .build();
        List<Place> places = Arrays.asList(place);
        
        mMapContainer.setPlaces(places);
        List<Place> firstPlaces = mMapContainer.getPlaces();
        
        mMapContainer.setPlaces(places);
        List<Place> secondPlaces = mMapContainer.getPlaces();
        
        assertThat(firstPlaces).isSameInstanceAs(secondPlaces);
    }

    @Test
    public void setAnchor_acceptsNull() {
        // Should not throw exception
        mMapContainer.setAnchor(null);
    }

    @Test
    public void setAnchor_acceptsValidPlace() {
        Place anchor = new Place.Builder(CarLocation.create(37.7749, -122.4194))
                .setMarker(new PlaceMarker.Builder().build())
                .build();
        
        // Should not throw exception
        mMapContainer.setAnchor(anchor);
    }

    @Test
    public void setCurrentLocationEnabled_acceptsTrue() {
        // Should not throw exception
        mMapContainer.setCurrentLocationEnabled(true);
    }

    @Test
    public void setCurrentLocationEnabled_acceptsFalse() {
        // Should not throw exception
        mMapContainer.setCurrentLocationEnabled(false);
    }

    @Test
    public void lifecycle_onCreate_initializesMap() {
        mMapContainer.onCreate(mLifecycleOwner);
        
        // Map should be initialized - verifying no exceptions thrown
    }

    @Test
    public void lifecycle_onStart_startsMap() {
        mMapContainer.onCreate(mLifecycleOwner);
        mMapContainer.onStart(mLifecycleOwner);
        
        // Map should be started - verifying no exceptions thrown
    }

    @Test
    public void lifecycle_onStop_stopsMap() {
        mMapContainer.onCreate(mLifecycleOwner);
        mMapContainer.onStart(mLifecycleOwner);
        mMapContainer.onStop(mLifecycleOwner);
        
        // Map should be stopped - verifying no exceptions thrown
    }

    @Test
    public void lifecycle_onDestroy_cleansUp() {
        mMapContainer.onCreate(mLifecycleOwner);
        mMapContainer.onStart(mLifecycleOwner);
        mMapContainer.onStop(mLifecycleOwner);
        mMapContainer.onDestroy(mLifecycleOwner);
        
        // Map should be destroyed - verifying no exceptions thrown
    }

    @Test
    public void lifecycle_fullCycle_completesSuccessfully() {
        mMapContainer.onCreate(mLifecycleOwner);
        mMapContainer.onStart(mLifecycleOwner);
        mMapContainer.onResume(mLifecycleOwner);
        
        Place place = new Place.Builder(CarLocation.create(37.7749, -122.4194))
                .setMarker(new PlaceMarker.Builder().build())
                .build();
        mMapContainer.setPlaces(Arrays.asList(place));
        mMapContainer.setAnchor(place);
        mMapContainer.setCurrentLocationEnabled(true);
        
        mMapContainer.onPause(mLifecycleOwner);
        mMapContainer.onStop(mLifecycleOwner);
        mMapContainer.onDestroy(mLifecycleOwner);
        
        // Full lifecycle completed without exceptions
    }

    /**
     * Test implementation of LifecycleOwner for testing purposes.
     */
    private static class TestLifecycleOwner implements LifecycleOwner {
        private final LifecycleRegistry mLifecycleRegistry = new LifecycleRegistry(this);

        @Override
        public Lifecycle getLifecycle() {
            return mLifecycleRegistry;
        }
    }
}
