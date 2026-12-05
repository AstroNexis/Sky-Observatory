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

import android.content.Context;
import android.graphics.Color;
import android.opengl.GLES30;
import android.opengl.GLSurfaceView;
import android.util.Log;

import com.skyobservatory.api.CelestialObject;
import com.skyobservatory.api.ObservableObject;
import com.skyobservatory.api.SkySnapshot;
import com.skyobservatory.camera.SensorController;
import com.skyobservatory.camera.SkyCamera;
import com.skyobservatory.touch.TouchController;
import com.skyobservatory.math.Matrix4;
import com.skyobservatory.resources.SkyResources;
import com.skyobservatory.scene.MeshRenderer;
import com.skyobservatory.shaders.ShaderManager;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

// Data-driven OpenGL renderer for the celestial sky.
// Architecture contract
// ---------------------
// Input:  {@link SkySnapshot}  (from engine, via {@link #updateSnapshot})
// {@link com.skyobservatory.api.CameraOrientation} (from sensors)
// Output: GPU draw calls -- nothing else.
// The renderer does NOT:
// * know about Sun, Moon, or any specific object type
// * compute or override astronomy data
// * access SuperNOVAS or the engine directly
// Object pipeline
// ---------------
// updateSnapshot(SkySnapshot)
// -> rebuild entry list via CelestialObjectFactory   O(n)
// onDrawFrame()
// -> iterate entries, place each body, draw           O(n)
// All per-type branching lives in {@link CelestialObjectFactory}.
// Batching strategy (GPU instancing -- future)
// ------------------------------------------
// Each ObjectCategory maps to a single SphereMesh prototype in the factory.
// When upgrading to GL_DRAW_ARRAYS_INSTANCED, replace the per-object loop
// with a single instanced draw call per category, uploading a per-instance
// transform buffer (SSBO or instance VBO).  The entry list already groups
// data by prototype, so the grouping step is O(n) without structural change.
public class SkyRenderer implements GLSurfaceView.Renderer {

    private static final String TAG = "SkyRenderer";

    /** World-space scale: radius of the virtual celestial sphere in metres. */
    private static final float WORLD_SCALE = 9.5f;

    private static final int HORIZON_RING_SEGMENTS = 96;
    private static final int HORIZON_TUBE_SEGMENTS = 8;
    private static final float HORIZON_RING_TUBE_RADIUS = 0.01f;

    /** Half-height of a label quad in NDC units (viewport-independent). */
    private static final float LABEL_NDC_HALF_H = 0.035f;

    /**
     * NDC y-shift applied from the body centre to the label centre.
     * Negative = downward on screen.  Tuned so the label sits just below
     * the body disc without overlapping for the largest bodies (Sun/Moon).
     */
    private static final float LABEL_NDC_OFFSET_Y = -0.065f;

    private final Context context;
    private final SkyCamera camera = new SkyCamera();
    private final TouchController touchController = new TouchController();
    private final float[] sensorOrientation = new float[6];
    private SensorController sensorController;

    private ShaderManager shaders;
    private SkyResources resources;
    private CelestialObjectFactory objectFactory;

    // Scalable object list -- populated once per snapshot, iterated per frame.
    private final List<ObservableObjectEntry> objectEntries = new ArrayList<>();

    // Grid and horizon
    private List<CelestialGrid.GridLine> gridLines = new ArrayList<>();
    private MeshRenderer horizonRing;
    private MeshRenderer[] cardinalMarkers = new MeshRenderer[4];

    // Viewport dimensions -- updated in onSurfaceChanged, used by the 2D label pass.
    private int viewportW = 1, viewportH = 1;

    private static final class SnapshotUpdate {
        final SkySnapshot snapshot;
        final Runnable afterDraw;

        SnapshotUpdate(SkySnapshot snapshot, Runnable afterDraw) {
            this.snapshot = snapshot;
            this.afterDraw = afterDraw;
        }
    }

    private final AtomicReference<SnapshotUpdate> pendingSnapshot = new AtomicReference<>();
    private volatile SkySnapshot lastSnapshot;

    private boolean ready;

    public SkyRenderer(Context context) {
        this.context = context;
    }

    public TouchController getTouchController() { return touchController; }
    public void setSensorController(SensorController sc) { this.sensorController = sc; }

    // Public data interface

    // Replaces the current celestial object list with the contents of
// {@code snapshot}.  Safe to call from any thread; the GL thread will
// rebuild geometry on the next frame.
// This is the only method the activity needs to call.  No per-object
// special-casing is required.
// @param snapshot the latest sky snapshot from the engine
    public void updateSnapshot(SkySnapshot snapshot) {
        updateSnapshot(snapshot, null);
    }

    void updateSnapshot(SkySnapshot snapshot, Runnable afterDraw) {
        lastSnapshot = snapshot;
        pendingSnapshot.updateAndGet(pending -> {
            if (snapshot == null) {
                return null;
            }
            Runnable callback = afterDraw != null
                    ? afterDraw
                    : pending == null ? null : pending.afterDraw;
            return new SnapshotUpdate(snapshot, callback);
        });
    }

    // GLSurfaceView.Renderer

    @Override
    public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        try {
            ready = false;
            // Clean up any stale GPU resources from previous context
            for (ObservableObjectEntry entry : objectEntries) {
                entry.bodyMesh.cleanup();
                entry.labelMesh.cleanup();
                if (entry.ringMesh != null) {
                    entry.ringMesh.cleanup();
                }
            }
            objectEntries.clear();
            GLES30.glClearColor(
                    Color.red(SkyResources.SKY_BACKGROUND_COLOR) / 255f,
                    Color.green(SkyResources.SKY_BACKGROUND_COLOR) / 255f,
                    Color.blue(SkyResources.SKY_BACKGROUND_COLOR) / 255f,
                    1f);
            GLES30.glDepthMask(true);
            GLES30.glEnable(GLES30.GL_DEPTH_TEST);
            GLES30.glEnable(GLES30.GL_BLEND);
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA);
            GLES30.glDisable(GLES30.GL_CULL_FACE);

            shaders       = new ShaderManager();
            resources     = new SkyResources();
            resources.setAssetManager(context.getAssets());
            resources.generateAll();
            objectFactory = new CelestialObjectFactory(resources);

            buildHorizonRing();
            buildCardinalMarkers();

            CelestialGrid grid = new CelestialGrid();
            gridLines = grid.build();

            // Wire the camera's live FOV so TouchController can scale drag sensitivity
            // proportionally (narrower FOV = zoomed in = smaller angular step per pixel).
            // This matches MapMover.onDrag: pixelsToRadians = fieldOfView / (height * r2d).
            touchController.setFovDegSupplier(camera::getFovDeg);

            // Restore the last rendered snapshot after context loss when no update is queued.
            if (pendingSnapshot.get() == null && lastSnapshot != null) {
                applySnapshot(lastSnapshot);
            }

            ready = true;
        } catch (Exception e) {
            Log.e(TAG, "init failed", e);
        }
    }

    @Override
    public void onSurfaceChanged(GL10 gl, int w, int h) {
        GLES30.glViewport(0, 0, w, h);
        camera.setAspect((float) w / (float) h);
        viewportW = w;
        viewportH = h;
    }

    @Override
    public void onDrawFrame(GL10 gl) {
        if (!ready) return;
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT | GLES30.GL_DEPTH_BUFFER_BIT);

        SnapshotUpdate update = pendingSnapshot.getAndSet(null);
        if (update != null) {
            applySnapshot(update.snapshot);
        }

        updateCamera();

        Matrix4 vp   = camera.getVpMatrix();

        drawSkyBackground(vp);
        drawGrid(vp);
        drawCardinals(vp);
        drawCelestialObjects(vp);
        drawHorizon(vp);

        if (update != null && update.afterDraw != null) {
            update.afterDraw.run();
        }
    }

    // Snapshot application -- O(n)

    /**
     * Rebuilds the entry list from a new snapshot.
     * Must be called on the GL thread (from queueEvent or onDrawFrame).
     */
    private void applySnapshot(SkySnapshot snapshot) {
        // Free GPU resources from previous entries before rebuilding
        for (ObservableObjectEntry entry : objectEntries) {
            entry.bodyMesh.cleanup();
            entry.labelMesh.cleanup();
            if (entry.ringMesh != null) entry.ringMesh.cleanup();
        }
        objectEntries.clear();
        // Every object is built, including those below the horizon: the sky is a
        // full sphere and the camera can look below the horizon ring, so dropping
        // them made the Sun, Moon and planets vanish whenever they had set.
        for (ObservableObject obj : snapshot.getObjects()) {
            ObservableObjectEntry entry = objectFactory.build(obj);
            placeEntry(entry, obj);
            objectEntries.add(entry);
        }
        // Sort by draw priority so higher-priority objects (e.g. Moon)
        // are drawn last and appear on top when overlapping.
        objectEntries.sort(Comparator.comparingInt(e -> e.drawPriority));
    }

    // Computes the world-space position for {@code obj} and writes it into
// the entry's body and label model matrices.
// ENU world space: X = east, Y = up, Z = south.
// Azimuth 0 = north, 90 = east.
// x =  cos(alt) * sin(az)
// y =  sin(alt)
// z = -cos(alt) * cos(az)
    private void placeEntry(ObservableObjectEntry entry, ObservableObject obj) {
        double azRad  = Math.toRadians(obj.getAzimuthDegrees());
        double altRad = Math.toRadians(obj.getAltitudeDegrees());
        double cosAlt = Math.cos(altRad);

        float wx = (float)( cosAlt * Math.sin(azRad)) * WORLD_SCALE;
        float wy = (float)( Math.sin(altRad))         * WORLD_SCALE;
        float wz = (float)(-cosAlt * Math.cos(azRad)) * WORLD_SCALE;

        entry.bodyMesh.modelMatrix = Matrix4.identity();
        entry.bodyMesh.modelMatrix.set(12, wx);
        entry.bodyMesh.modelMatrix.set(13, wy);
        entry.bodyMesh.modelMatrix.set(14, wz);

        // Label anchor stored as billboard world position; shader applies view offset.
        entry.labelMesh.modelMatrix = Matrix4.identity();
        entry.labelMesh.modelMatrix.set(12, wx);
        entry.labelMesh.modelMatrix.set(13, wy);
        entry.labelMesh.modelMatrix.set(14, wz);

        // Position ring mesh at the same world position as the body.
        if (entry.ringMesh != null) {
            // Tilt ring ~26° around the X axis so it's not edge-on from
            // typical viewing angles (Saturn's axial tilt).
            double tiltRad = Math.toRadians(26.0);
            float ct = (float) Math.cos(tiltRad);
            float st = (float) Math.sin(tiltRad);
            entry.ringMesh.modelMatrix = Matrix4.identity();
            entry.ringMesh.modelMatrix.set(0,  1f);
            entry.ringMesh.modelMatrix.set(5,  ct);
            entry.ringMesh.modelMatrix.set(6,  st);
            entry.ringMesh.modelMatrix.set(9, -st);
            entry.ringMesh.modelMatrix.set(10, ct);
            entry.ringMesh.modelMatrix.set(12, wx);
            entry.ringMesh.modelMatrix.set(13, wy);
            entry.ringMesh.modelMatrix.set(14, wz);
        }
    }

    // Draw passes

    private void drawSkyBackground(Matrix4 vp) {
        GLES30.glDepthMask(false);
        GLES30.glDisable(GLES30.GL_DEPTH_TEST);
        GLES30.glUseProgram(shaders.skyProgram);
        GLES30.glUniformMatrix4fv(shaders.skyMvp, 1, false, vp.floatArray(), 0);
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, resources.skyTextureId);
        GLES30.glUniform1i(shaders.skyTex, 0);
        resources.skySphereMesh.draw();
        GLES30.glEnable(GLES30.GL_DEPTH_TEST);
        GLES30.glDepthMask(true);
    }

    // Full celestial sphere grid.
// Depth writing is disabled for the grid pass -- grid lines are cosmetic
// and must never occlude celestial bodies drawn in the same frame.
// Depth testing is kept enabled so the grid respects the sky-dome depth
// and does not bleed through geometry behind the observer.
// Color coding:
// Equator        -- brighter cyan tint
// Prime meridian -- brighter green tint
// Declination    -- standard dim blue-grey
// RA lines       -- slightly dimmer
    private void drawGrid(Matrix4 vp) {
        GLES30.glDepthMask(false);
        GLES30.glUseProgram(shaders.cardinalProgram);
        GLES30.glUniformMatrix4fv(shaders.cardMvp, 1, false, vp.floatArray(), 0);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0);
        GLES30.glUniform1i(shaders.cardTex, 0);

        for (CelestialGrid.GridLine line : gridLines) {
            switch (line.type) {
                case EQUATOR:
                    GLES30.glUniform4f(shaders.cardColor, 0.10f, 0.35f, 0.45f, 1f);
                    break;
                case PRIME_MERIDIAN:
                    GLES30.glUniform4f(shaders.cardColor, 0.10f, 0.40f, 0.20f, 1f);
                    break;
                case DECLINATION:
                    GLES30.glUniform4f(shaders.cardColor, 0.12f, 0.14f, 0.22f, 1f);
                    break;
                case RIGHT_ASCENSION:
                default:
                    GLES30.glUniform4f(shaders.cardColor, 0.10f, 0.10f, 0.18f, 1f);
                    break;
            }
            line.renderer.draw();
        }
        GLES30.glDepthMask(true);
    }

    // Dark red horizon ring with a slight glow effect achieved by
    // drawing two concentric rings at different Y offsets and blending.
    //
    // The horizon shader pins every vertex to the far clip plane
    // (gl_Position = p.xyww), the same trick used for the sky dome. That
    // means depth testing -- not draw order -- is what should decide
    // whether the ring paints over a pixel: real geometry (bodies,
    // cardinal markers, anything with a genuine depth < 1.0) always wins
    // the GL_LESS test, so the ring only shows through where nothing
    // closer has been drawn yet. Depth *writes* stay off so the ring
    // itself never blocks anything drawn after it.
    //
    // This pass runs last, after all real 3D geometry, so the depth
    // buffer already holds every object's true depth by the time the
    // ring is tested against it -- celestial bodies correctly overlap
    // the horizon line rather than the other way around.
    // The horizon shader forces vertices to the far clip plane (gl_Position = p.xyww,
    // depth = 1.0).  The sky dome uses the same trick but draws with depth *writes* off,
    // leaving the depth buffer at its cleared value of 1.0 everywhere the sky shows.
    // GL_LESS (1.0 < 1.0) therefore always fails for horizon pixels that lie over open
    // sky, making the ring invisible.  Disabling the depth test for this pass lets the
    // ring always composite over the sky background.  Depth writes stay off so the ring
    // never occludes 3D objects (celestial bodies, cardinal markers) that have already
    // written a depth < 1.0 into the buffer earlier in the frame.
    private void drawHorizon(Matrix4 vp) {
        GLES30.glDepthMask(false);
        GLES30.glDisable(GLES30.GL_DEPTH_TEST);   // sky dome + horizon both live at depth 1.0
        GLES30.glUseProgram(shaders.horizonProgram);
        GLES30.glUniformMatrix4fv(shaders.horizonMvp, 1, false, vp.floatArray(), 0);
        // Primary ring -- solid dark red
        GLES30.glUniform4f(shaders.horizonColor, 0.55f, 0.0f, 0.0f, 1.0f);
        horizonRing.draw();
        // Glow layer -- wider, translucent
        GLES30.glUniform4f(shaders.horizonColor, 0.75f, 0.05f, 0.05f, 0.35f);
        horizonRing.draw();
        GLES30.glEnable(GLES30.GL_DEPTH_TEST);
        GLES30.glDepthMask(true);
    }

    private void drawCardinals(Matrix4 vp) {
        GLES30.glUseProgram(shaders.cardinalProgram);
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
        GLES30.glUniform4f(shaders.cardColor, 1f, 1f, 1f, 1f);
        for (int i = 0; i < 4; i++) {
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, resources.cardinalTextureIds[i]);
            GLES30.glUniform1i(shaders.cardTex, 0);
            Matrix4 mvp = vp.multiply(cardinalMarkers[i].modelMatrix);
            GLES30.glUniformMatrix4fv(shaders.cardMvp, 1, false, mvp.floatArray(), 0);
            cardinalMarkers[i].draw();
        }
    }

    // Generic object draw loop -- O(n), no per-type branching.
// Entries are sorted by drawPriority so that higher-priority objects
// (e.g. Moon) are drawn last and appear on top when overlapping.
// For each entry, the ring (if present) is drawn first, then the body
// sphere, so the ring back half sits behind the planet.
// Pass 1: draw all body spheres and rings (3D, depth-tested).
// Pass 2: draw all labels as 2D screen-space overlay after the 3D pass.
// Labels are never occluded, never clipped by projection, and
// are always correctly centered regardless of name length.
    private void drawCelestialObjects(Matrix4 vp) {
        // Pass 1 -- 3D body spheres and rings, drawn in priority order.
        // Rings are drawn before their body sphere so the back half sits
        // behind the planet.  The body shader writes alpha=1.0 so the
        // planet is fully opaque and correctly occludes the ring behind it.
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0);

        for (ObservableObjectEntry entry : objectEntries) {
            // Ring pass (if present)
            if (entry.ringMesh != null) {
                GLES30.glUseProgram(shaders.ringProgram);
                GLES30.glUniform1i(shaders.ringTex, 0);
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, entry.ringTextureId);
                Matrix4 mvp = vp.multiply(entry.ringMesh.modelMatrix);
                GLES30.glUniformMatrix4fv(shaders.ringMvp, 1, false, mvp.floatArray(), 0);
                entry.ringMesh.draw();
            }

            // Body sphere -- use the moon shader for the moon, regular body shader otherwise.
            boolean isMoon = entry.source.getTarget().getNaifId() == CelestialObject.NAIF_MOON;
            float[] sunDir = isMoon ? computeSunDirection(entry) : null;

            if (isMoon && sunDir != null) {
                GLES30.glUseProgram(shaders.moonProgram);
                GLES30.glUniform1i(shaders.moonTex, 0);
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, entry.textureId);
                Matrix4 mvp = vp.multiply(entry.bodyMesh.modelMatrix);
                GLES30.glUniformMatrix4fv(shaders.moonMvp, 1, false, mvp.floatArray(), 0);
                GLES30.glUniformMatrix4fv(shaders.moonModel, 1, false, entry.bodyMesh.modelMatrix.floatArray(), 0);
                GLES30.glUniform3f(shaders.moonSunDir, sunDir[0], sunDir[1], sunDir[2]);
            } else {
                GLES30.glUseProgram(shaders.bodyProgram);
                GLES30.glUniform1i(shaders.bodyTex, 0);
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, entry.textureId);
                Matrix4 mvp = vp.multiply(entry.bodyMesh.modelMatrix);
                GLES30.glUniformMatrix4fv(shaders.bodyMvp, 1, false, mvp.floatArray(), 0);
            }
            entry.bodyMesh.draw();
        }

        // Pass 3 -- 2D screen-space label overlay
        //
        // Depth writes and testing are disabled so labels always paint over
        // the scene.  Each label's NDC centre is computed by projecting the
        // body's world position through the VP matrix; only objects that are
        // in front of the camera (positive clip-space W) receive a label.
        GLES30.glDepthMask(false);
        GLES30.glDisable(GLES30.GL_DEPTH_TEST);
        GLES30.glUseProgram(shaders.labelProgram);
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
        GLES30.glUniform1i(shaders.labelTex, 0);

        // Labels follow the device roll so their text stays upright on screen.
        float labelRoll = (sensorController != null && sensorController.hasOrientation())
                ? sensorController.getLabelRollRadians() : 0f;
        GLES30.glUniform1f(shaders.labelRoll, labelRoll);
        GLES30.glUniform1f(shaders.labelAspect,
                viewportH > 0 ? (float) viewportW / (float) viewportH : 1f);

        // Aspect ratio correction: NDC x spans [-1,+1] across the screen width,
        // NDC y spans [-1,+1] across the screen height.  To make the label quad
        // appear at the correct pixel aspect ratio we scale the half-width by
        // (height / width), i.e. the inverse screen aspect.
        float invAspect = (viewportW > 0) ? (float) viewportH / (float) viewportW : 1f;

        for (ObservableObjectEntry entry : objectEntries) {
            float wx = entry.bodyMesh.modelMatrix.get(12);
            float wy = entry.bodyMesh.modelMatrix.get(13);
            float wz = entry.bodyMesh.modelMatrix.get(14);

            // Project body centre through VP to clip space.
            float[] vpa = vp.floatArray();
            // Column-major: clip = VP * worldPos
            float cx = vpa[0]*wx + vpa[4]*wy + vpa[8]*wz  + vpa[12];
            float cy = vpa[1]*wx + vpa[5]*wy + vpa[9]*wz  + vpa[13];
            float cw = vpa[3]*wx + vpa[7]*wy + vpa[11]*wz + vpa[15];

            // Skip objects behind the camera or exactly at the camera.
            if (cw <= 0f) continue;

            float ndcX = cx / cw;
            float ndcY = cy / cw;

            // Skip objects whose projected centre is well outside the screen.
            if (ndcX < -1.5f || ndcX > 1.5f || ndcY < -1.5f || ndcY > 1.5f) continue;

            // Label half-extents: height is fixed in NDC; width is scaled by
            // the label's bitmap aspect ratio and then corrected for screen aspect.
            float halfH = LABEL_NDC_HALF_H;
            float halfW = halfH * entry.labelAspect * invAspect;

            GLES30.glUniform2f(shaders.labelNdcCenter,  ndcX, ndcY);
            GLES30.glUniform1f(shaders.labelNdcOffsetY, LABEL_NDC_OFFSET_Y);
            GLES30.glUniform1f(shaders.labelNdcHalfW,   halfW);
            GLES30.glUniform1f(shaders.labelNdcHalfH,   halfH);
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, entry.labelTextureId);
            entry.labelMesh.draw();
        }

        GLES30.glEnable(GLES30.GL_DEPTH_TEST);
        GLES30.glDepthMask(true);
    }

    /**
     * Computes the world-space direction from the Moon toward the Sun.
     * Returns null if the Sun is not present or both bodies overlap.
     */
    private float[] computeSunDirection(ObservableObjectEntry moon) {
        float moonX = moon.bodyMesh.modelMatrix.get(12);
        float moonY = moon.bodyMesh.modelMatrix.get(13);
        float moonZ = moon.bodyMesh.modelMatrix.get(14);
        for (ObservableObjectEntry entry : objectEntries) {
            if (entry.source.getTarget().getNaifId() == CelestialObject.NAIF_SUN) {
                float wx = entry.bodyMesh.modelMatrix.get(12) - moonX;
                float wy = entry.bodyMesh.modelMatrix.get(13) - moonY;
                float wz = entry.bodyMesh.modelMatrix.get(14) - moonZ;
                float len = (float) Math.sqrt(wx * wx + wy * wy + wz * wz);
                if (len > 1e-6f) {
                    return new float[]{wx / len, wy / len, wz / len};
                }
            }
        }
        return null;
    }

    // Camera

    private void updateCamera() {
        camera.zoomBy(touchController.consumePinch());
        if (sensorController != null && sensorController.copyOrientationTo(sensorOrientation)) {
            camera.buildViewFromVectors(
                    sensorOrientation[0], sensorOrientation[1], sensorOrientation[2],
                    sensorOrientation[3], sensorOrientation[4], sensorOrientation[5]);
        } else {
            // Negate both axes so the gesture feels like grabbing and moving the sky,
            // not rotating the camera in the drag direction (trackball / orbit model).
            // Drag up    -> sky moves up    -> camera looks down -> pitch decreases (negative delta).
            // Drag down  -> sky moves down  -> camera looks up   -> pitch increases (positive delta).
            // Drag left  -> sky moves left  -> camera turns right -> yaw increases (positive delta).
            // Drag right -> sky moves right -> camera turns left  -> yaw decreases (negative delta).
            // consumeDeltaX/Y already carry the raw screen-space sign from MotionEvent,
            // so a single negation on each axis here is the only change needed.
            // Inverted signs for grab-the-sky navigation (opposite to finger).
            // Drag up -> camera down; drag right -> camera left.
            camera.applyYawDelta(touchController.consumeDeltaX());
            camera.applyPitchDelta(-touchController.consumeDeltaY());
        }
    }

    // Scene construction

    /** Dark red horizon ring at Y = 0 (world-space ground level). */
    private void buildHorizonRing() {
        // Filled tube geometry avoids relying on device-specific GLES line widths.
        int vertexCount = HORIZON_RING_SEGMENTS * HORIZON_TUBE_SEGMENTS * 6;
        float[] verts = new float[vertexCount * 3];
        int idx = 0;
        for (int i = 0; i < HORIZON_RING_SEGMENTS; i++) {
            double a1 = i * 2.0 * Math.PI / HORIZON_RING_SEGMENTS;
            double a2 = (i + 1) * 2.0 * Math.PI / HORIZON_RING_SEGMENTS;
            for (int j = 0; j < HORIZON_TUBE_SEGMENTS; j++) {
                double b1 = j * 2.0 * Math.PI / HORIZON_TUBE_SEGMENTS;
                double b2 = (j + 1) * 2.0 * Math.PI / HORIZON_TUBE_SEGMENTS;
                idx = appendHorizonTubeVertex(verts, idx, a1, b1);
                idx = appendHorizonTubeVertex(verts, idx, a2, b1);
                idx = appendHorizonTubeVertex(verts, idx, a2, b2);
                idx = appendHorizonTubeVertex(verts, idx, a1, b1);
                idx = appendHorizonTubeVertex(verts, idx, a2, b2);
                idx = appendHorizonTubeVertex(verts, idx, a1, b2);
            }
        }
        horizonRing = new MeshRenderer();
        horizonRing.uploadTriangles(verts);
    }

    private static int appendHorizonTubeVertex(
            float[] verts, int offset, double ringAngle, double tubeAngle) {
        double radius = WORLD_SCALE + HORIZON_RING_TUBE_RADIUS * Math.cos(tubeAngle);
        verts[offset++] = (float) (radius * Math.sin(ringAngle));
        verts[offset++] = (float) (HORIZON_RING_TUBE_RADIUS * Math.sin(tubeAngle));
        verts[offset++] = (float) (radius * Math.cos(ringAngle));
        return offset;
    }

    private void buildCardinalMarkers() {
        float r = WORLD_SCALE;
        float[][] worldPos = {
            {0f, 1.5f, -r},    // N
            {r,  1.5f, 0f},    // E
            {0f, 1.5f,  r},    // S
            {-r, 1.5f, 0f},    // W
        };
        float hs = 1.2f;
        float[] verts = {
            -hs, -hs, 0f,  hs, -hs, 0f,  hs,  hs, 0f,
            -hs, -hs, 0f,  hs,  hs, 0f, -hs,  hs, 0f,
        };
        float[] uvs = {
            0f, 0f,  1f, 0f,  1f, 1f,
            0f, 0f,  1f, 1f,  0f, 1f,
        };
        for (int i = 0; i < 4; i++) {
            cardinalMarkers[i] = new MeshRenderer();
            cardinalMarkers[i].uploadBillboard(verts, uvs,
                    worldPos[i][0], worldPos[i][1], worldPos[i][2]);
        }
    }
}
