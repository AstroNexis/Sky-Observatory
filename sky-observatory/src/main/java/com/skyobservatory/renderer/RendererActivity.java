/*
 * Copyright 2026 Phuc An <phucan@tutamail.com>
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.skyobservatory.renderer;

import android.Manifest;
import android.content.pm.PackageManager;
import android.hardware.GeomagneticField;
import android.hardware.SensorManager;
import android.location.Location;
import android.os.Bundle;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ProgressBar;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.skyobservatory.api.AstroEngine;
import com.skyobservatory.api.AstroSdk;
import com.skyobservatory.api.AstroTime;
import com.skyobservatory.api.CelestialObject;
import com.skyobservatory.api.Constellation;
import com.skyobservatory.api.ConstellationCatalog;
import com.skyobservatory.api.Observer;
import com.skyobservatory.api.SkySnapshot;
import com.skyobservatory.api.StarCatalog;
import com.skyobservatory.api.AstroException;
import com.skyobservatory.engine.EngineInitializer;
import com.skyobservatory.location.LocationRepository;
import com.skyobservatory.camera.SensorController;
import com.skyobservatory.util.CrashHandler;

import android.opengl.GLSurfaceView;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/**
 * Host activity for the sky renderer.
 *
 * The list of tracked bodies comes from {@link CelestialObject#defaultTargets()}.
 * To track a new object, add it to {@link CelestialObject#CATALOG} with
 * {@code enabledByDefault = true}. No changes are needed here.
 */
public class RendererActivity extends AppCompatActivity {

    private static final String TAG = "RendererActivity";

    private GLSurfaceView glSurfaceView;
    private SkyRenderer skyRenderer;
    private SensorController sensorController;
    private LocationRepository locationRepository;
    private ProgressBar loadingIndicator;
    private AlertDialog loadingErrorDialog;

    private AstroEngine engine;
    private volatile CatalogData catalogs;
    private volatile Observer currentObserver;
    private volatile boolean initialLoadComplete;
    private volatile boolean destroyed;

    private final ActivityResultLauncher<String[]> permissionLauncher =
            registerForActivityResult(
                    new ActivityResultContracts.RequestMultiplePermissions(),
                    permissions -> {
                        boolean granted =
                                Boolean.TRUE.equals(permissions.get(Manifest.permission.ACCESS_FINE_LOCATION))
                                || Boolean.TRUE.equals(permissions.get(Manifest.permission.ACCESS_COARSE_LOCATION));
                        if (granted) {
                            fetchLocationAndStart();
                        } else {
                            useFallbackLocation();
                        }
                    });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        CrashHandler.init(RendererActivity.class);

        EngineInitializer.register();
        AstroSdk.initialize();
        engine = AstroSdk.getEngine();
        Log.i(TAG, "SDK initialized");

        locationRepository = new LocationRepository(this);
        sensorController   = new SensorController(
                (SensorManager) getSystemService(SENSOR_SERVICE),
                getWindowManager().getDefaultDisplay());
        updateMagneticDeclination(new Observer(
                FALLBACK_LATITUDE, FALLBACK_LONGITUDE, FALLBACK_ALTITUDE));

        skyRenderer = new SkyRenderer(this);
        skyRenderer.setSensorController(sensorController);

        glSurfaceView = new GLSurfaceView(this);
        glSurfaceView.setEGLContextClientVersion(3);
        glSurfaceView.setPreserveEGLContextOnPause(true);
        glSurfaceView.setRenderer(skyRenderer);
        glSurfaceView.setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);
        glSurfaceView.setOnTouchListener((v, event) -> {
            skyRenderer.getTouchController().onTouchEvent(event);
            return true;
        });

        FrameLayout root = new FrameLayout(this);
        root.addView(glSurfaceView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));

        loadingIndicator = new ProgressBar(this);
        loadingIndicator.setIndeterminate(true);
        loadingIndicator.setVisibility(View.GONE);
        root.addView(loadingIndicator, new FrameLayout.LayoutParams(
                dpToPixels(48), dpToPixels(48), Gravity.CENTER));

        setContentView(root);

        if (hasLocationPermission()) {
            fetchLocationAndStart();
        } else {
            permissionLauncher.launch(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
            });
        }
    }

    private boolean hasLocationPermission() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                        == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
                        == PackageManager.PERMISSION_GRANTED;
    }

    private void fetchLocationAndStart() {
        locationRepository.getCurrentLocation(new LocationRepository.LocationCallback() {
            @Override
            public void onLocation(Location location) {
                Observer observer = new Observer(
                        location.getLatitude(),
                        location.getLongitude(),
                        location.hasAltitude() ? location.getAltitude() : 0.0);
                currentObserver = observer;
                updateMagneticDeclination(observer);
                Log.i(TAG, "Location: " + location.getLatitude() + ", " + location.getLongitude());
                startSdkUpdates();
            }

            @Override
            public void onError(String reason) {
                Log.e(TAG, "Location error: " + reason);
                useFallbackLocation();
            }
        });
    }

    private static final double FALLBACK_LATITUDE = 21.0285;
    private static final double FALLBACK_LONGITUDE = 105.8542;
    private static final double FALLBACK_ALTITUDE = 0.0;

    private void useFallbackLocation() {
        currentObserver = new Observer(FALLBACK_LATITUDE, FALLBACK_LONGITUDE, FALLBACK_ALTITUDE);
        updateMagneticDeclination(currentObserver);
        Log.w(TAG, "Using fallback location (Hanoi)");
        startSdkUpdates();
    }

    private void updateMagneticDeclination(Observer observer) {
        GeomagneticField field = new GeomagneticField(
                (float) observer.getLatitudeDegrees(),
                (float) observer.getLongitudeDegrees(),
                (float) observer.getAltitudeMeters(),
                System.currentTimeMillis());
        sensorController.setMagneticDeclinationDegrees(field.getDeclination());
    }

    private int dpToPixels(int dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }

    private void showLoadingIndicator() {
        loadingIndicator.setVisibility(View.VISIBLE);
    }

    private void hideLoadingIndicator() {
        loadingIndicator.setVisibility(View.GONE);
    }

    private void completeInitialLoad(long workerGeneration) {
        if (isCurrentSdkGeneration(workerGeneration) && !initialLoadComplete) {
            initialLoadComplete = true;
            hideLoadingIndicator();
        }
    }

    private boolean isCurrentSdkGeneration(long workerGeneration) {
        return !destroyed && resumed && workerGeneration == sdkGeneration;
    }

    private void handleSdkUpdateFailure(long workerGeneration, Exception exception) {
        Log.e(TAG, "Sky catalog or snapshot calculation failed", exception);
        running = false;
        runOnUiThread(() -> {
            if (!isCurrentSdkGeneration(workerGeneration)) return;

            hideLoadingIndicator();
            if (loadingErrorDialog != null) loadingErrorDialog.dismiss();
            loadingErrorDialog = new AlertDialog.Builder(this)
                    .setTitle(R.string.sky_data_load_error_title)
                    .setMessage(R.string.sky_data_load_error_message)
                    .setCancelable(false)
                    .setPositiveButton(R.string.retry,
                            (dialog, which) -> retrySdkUpdates(workerGeneration))
                    .setNegativeButton(R.string.close, (dialog, which) -> finish())
                    .create();
            loadingErrorDialog.show();
        });
    }

    private void retrySdkUpdates(long failedGeneration) {
        if (!isCurrentSdkGeneration(failedGeneration)) return;

        loadingErrorDialog = null;
        sdkGeneration++;
        stopSdkUpdates();
        startSdkUpdates();
    }

    private final Object sdkLock = new Object();
    private volatile boolean resumed;
    private volatile boolean running;
    private volatile long sdkGeneration;
    private Thread sdkThread;

    private static final class CatalogData {
        final List<CelestialObject> targets;
        final List<Constellation> constellations;

        CatalogData(List<CelestialObject> targets, List<Constellation> constellations) {
            this.targets = targets;
            this.constellations = constellations;
        }
    }

    private void startSdkUpdates() {
        synchronized (sdkLock) {
            if (destroyed || !resumed || (sdkThread != null && sdkThread.isAlive())) {
                return;
            }
            if (!initialLoadComplete) {
                showLoadingIndicator();
            }
            running = true;
            long workerGeneration = sdkGeneration;
            Thread worker = new Thread(() -> {
                while (running && resumed && !destroyed && workerGeneration == sdkGeneration
                        && Thread.currentThread() == sdkThread) {
                    try {
                        Observer obs = currentObserver;
                        if (obs == null) {
                            Thread.sleep(100);
                            continue;
                        }

                        AstroTime time = AstroTime.now();
                        SkySnapshot snapshot;
                        try {
                            CatalogData catalogData = loadCatalogs();
                            snapshot = engine.createSnapshot(
                                    catalogData.targets, catalogData.constellations, obs, time);
                        } catch (IOException | AstroException | IllegalArgumentException e) {
                            handleSdkUpdateFailure(workerGeneration, e);
                            return;
                        }

                        if (running && resumed
                                && !destroyed
                                && workerGeneration == sdkGeneration
                                && Thread.currentThread() == sdkThread) {
                            glSurfaceView.queueEvent(() -> {
                                if (isCurrentSdkGeneration(workerGeneration)) {
                                    skyRenderer.updateSnapshot(snapshot, () -> {
                                        if (isCurrentSdkGeneration(workerGeneration)) {
                                            runOnUiThread(() -> completeInitialLoad(workerGeneration));
                                        }
                                    });
                                }
                            });
                        }

                        Thread.sleep(1000);
                    } catch (InterruptedException e) {
                        return;
                    }
                }
            });
            sdkThread = worker;
            worker.setDaemon(true);
            worker.start();
        }
    }

    private void stopSdkUpdates() {
        synchronized (sdkLock) {
            running = false;
            Thread worker = sdkThread;
            sdkThread = null;
            if (worker != null) {
                worker.interrupt();
            }
        }
    }

    private synchronized CatalogData loadCatalogs() throws IOException {
        if (catalogs != null) return catalogs;

        List<CelestialObject> targets = CelestialObject.defaultTargets();
        try (InputStream starsInput = getAssets().open("bright-stars.tsv")) {
            targets = new java.util.ArrayList<>(targets);
            targets.addAll(StarCatalog.load(starsInput));
        }
        List<Constellation> constellations;
        try (InputStream metadata = getAssets().open("constellations.tsv");
             InputStream boundaries = getAssets().open("constellation-boundaries.tsv");
             InputStream lines = getAssets().open("constellation-lines.tsv")) {
            constellations = ConstellationCatalog.load(metadata, boundaries, lines);
        }
        catalogs = new CatalogData(
                java.util.Collections.unmodifiableList(targets), constellations);
        return catalogs;
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        glSurfaceView.onResume();
        sensorController.start();
        if (currentObserver != null) {
            startSdkUpdates();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        resumed = false;
        sdkGeneration++;
        hideLoadingIndicator();
        if (loadingErrorDialog != null) {
            loadingErrorDialog.dismiss();
            loadingErrorDialog = null;
        }
        glSurfaceView.onPause();
        sensorController.stop();
        stopSdkUpdates();
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        resumed = false;
        sdkGeneration++;
        stopSdkUpdates();
        if (loadingErrorDialog != null) {
            loadingErrorDialog.dismiss();
            loadingErrorDialog = null;
        }
        super.onDestroy();
    }
}
