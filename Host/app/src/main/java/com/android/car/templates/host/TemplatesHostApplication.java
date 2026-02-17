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
package com.android.car.templates.host;

import android.app.Application;
import android.preference.PreferenceManager;
import java.io.File;
import org.osmdroid.config.Configuration;

import dagger.hilt.android.HiltAndroidApp;

/** This application class mark the whole application as Hilt application */
@HiltAndroidApp
public class TemplatesHostApplication extends Application {
  
  @Override
  public void onCreate() {
    super.onCreate();
    
    // Configure osmdroid for OpenStreetMap support
    if (BuildConfig.USE_OSM_MAPS) {
      initializeOsmdroid();
    }
  }
  
  /**
   * Initialize osmdroid configuration for map tile caching and user agent.
   * This ensures proper tile downloads and storage in app-specific cache directory.
   */
  private void initializeOsmdroid() {
    // Load osmdroid configuration
    Configuration.getInstance().load(this, PreferenceManager.getDefaultSharedPreferences(this));
    
    // Set user agent for tile requests (required by OSM usage policy)
    Configuration.getInstance().setUserAgentValue(getPackageName());
    
    // Configure tile cache in app-specific directory (no permission needed on API 29+)
    File osmBaseDir = new File(getCacheDir(), "osmdroid");
    Configuration.getInstance().setOsmdroidBasePath(osmBaseDir);
    
    File osmTileCache = new File(osmBaseDir, "tiles");
    Configuration.getInstance().setOsmdroidTileCache(osmTileCache);
    
    // Limit cache size to 100MB to prevent excessive storage usage
    Configuration.getInstance().setTileFileSystemCacheMaxBytes(100L * 1024 * 1024);
    
    // Enable tile expiration (tiles older than 30 days will be re-downloaded)
    Configuration.getInstance().setExpirationExtendedDuration(30L * 24 * 60 * 60 * 1000);
  }
}
