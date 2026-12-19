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
import android.content.pm.ApplicationInfo;
import android.graphics.Color;
import android.opengl.GLES30;
import android.opengl.GLSurfaceView;
import android.util.Log;

import com.skyobservatory.api.CelestialObject;
import com.skyobservatory.api.ObservableConstellation;
import com.skyobservatory.api.ObservableObject;
import com.skyobservatory.api.SkySnapshot;
import com.skyobservatory.camera.SensorController;
import com.skyobservatory.camera.SkyCamera;
import com.skyobservatory.engine.AstronomicalFrameTransform;
import com.skyobservatory.touch.TouchController;
import com.skyobservatory.math.Matrix4;
import com.skyobservatory.resources.SkyPalette;
import com.skyobservatory.resources.SkyResources;
import com.skyobservatory.scene.MeshRenderer;
import com.skyobservatory.shaders.ShaderManager;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
    private final boolean labelDiagnosticsEnabled;
    private final SkyCamera camera = new SkyCamera();
    private final TouchController touchController = new TouchController();
    private final float[] sensorOrientation = new float[6];
    private final float[] labelClipCoordinates = new float[4];
    private final int[] labelProgramState = new int[1];
    private SensorController sensorController;

    private ShaderManager shaders;
    private SkyResources resources;
    private CelestialObjectFactory objectFactory;

    // Scalable object list -- populated once per snapshot, iterated per frame.
    private final List<ObservableObjectEntry> objectEntries = new ArrayList<>();

    // Grid and horizon
    private List<CelestialGrid.GridLine> gridLines = new ArrayList<>();
    private Matrix4 gridTransform = Matrix4.identity();
    private boolean gridTransformReady;
    private MeshRenderer horizonRing;
    private MeshRenderer starFieldMesh;
    private MeshRenderer constellationLinesMesh;
    private MeshRenderer[] cardinalMarkers = new MeshRenderer[4];
    private final List<ScreenLabel> extraLabels = new ArrayList<>();
    private final LabelDiagnostics labelDiagnostics = new LabelDiagnostics();
    private final Map<Integer, Boolean> labelTextureAvailability = new HashMap<>();
    private LabelDiagnosticsTracker labelStateTracker;
    private boolean labelBlendEnabled;
    private boolean labelDepthTestEnabled;
    private int labelProgramId;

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

    private static final class ScreenLabel {
        final String id;
        final String kind;
        final String name;
        final String eligibility;
        final MeshRenderer mesh;
        final int textureId;
        final float aspect;
        final float halfHeight;
        final float offsetY;

        ScreenLabel(
                String id,
                String kind,
                String name,
                String eligibility,
                MeshRenderer mesh,
                int textureId,
                float aspect,
                float halfHeight,
                float offsetY) {
            this.id = id;
            this.kind = kind;
            this.name = name;
            this.eligibility = eligibility;
            this.mesh = mesh;
            this.textureId = textureId;
            this.aspect = aspect;
            this.halfHeight = halfHeight;
            this.offsetY = offsetY;
        }
    }

    private static final class LabelDiagnostics {
        int starLabelsAdded;
        int faintStarsWithoutLabels;
        int unnamedStarsWithoutLabels;
    }

    public SkyRenderer(Context context) {
        this.context = context;
        labelDiagnosticsEnabled =
                (context.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
        if (labelDiagnosticsEnabled) {
            labelStateTracker = new LabelDiagnosticsTracker(message -> Log.d(TAG, message));
        }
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
            labelTextureAvailability.clear();
            // Clean up any stale GPU resources from previous context
            for (ObservableObjectEntry entry : objectEntries) {
                entry.bodyMesh.cleanup();
                entry.labelMesh.cleanup();
                if (entry.ringMesh != null) {
                    entry.ringMesh.cleanup();
                }
            }
            objectEntries.clear();
            cleanupSupplementalMeshes();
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
        // Keep the horizon behind all text and scene overlays.
        drawHorizon(vp);
        drawGrid(vp);
        drawCardinals(vp);
        drawConstellations(vp);
        drawCelestialObjects(vp);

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
        gridTransform = toMatrix4(AstronomicalFrameTransform.equatorialJ2000ToLocalSkyMatrix(
                snapshot.getObserver(), snapshot.getTime()));
        gridTransformReady = true;

        // Free GPU resources from previous entries before rebuilding
        for (ObservableObjectEntry entry : objectEntries) {
            entry.bodyMesh.cleanup();
            entry.labelMesh.cleanup();
            if (entry.ringMesh != null) entry.ringMesh.cleanup();
        }
        objectEntries.clear();
        cleanupSupplementalMeshes();

        int starCount = 0;
        for (ObservableObject obj : snapshot.getObjects()) {
            if (obj.getCategory() == ObservableObject.ObjectCategory.STAR) starCount++;
        }
        float[] starVertices = new float[starCount * 36];
        int starOffset = 0;

        // Every object is built, including those below the horizon: the sky is a
        // full sphere and the camera can look below the horizon ring, so dropping
        // them made the Sun, Moon and planets vanish whenever they had set.
        for (ObservableObject obj : snapshot.getObjects()) {
            if (obj.getCategory() == ObservableObject.ObjectCategory.STAR) {
                starOffset = appendStar(starVertices, starOffset, obj);
                CelestialObject star = obj.getTarget();
                if (star.getVisualMagnitude() <= 2.5
                        && !star.getName().startsWith("HIP ")) {
                    if (labelDiagnosticsEnabled) labelDiagnostics.starLabelsAdded++;
                    addExtraLabel(
                            "star:" + star.getCatalogIdentifier(),
                            "star",
                            star.getName(),
                            "named and magnitude <= 2.5",
                            obj.getPosition(),
                            0.022f,
                            -0.035f,
                            SkyPalette.BRIGHT_STAR_LABEL);
                } else if (labelDiagnosticsEnabled) {
                    if (star.getVisualMagnitude() > 2.5) {
                        labelDiagnostics.faintStarsWithoutLabels++;
                    } else {
                        labelDiagnostics.unnamedStarsWithoutLabels++;
                    }
                }
                continue;
            }
            ObservableObjectEntry entry = objectFactory.build(obj);
            placeEntry(entry, obj);
            objectEntries.add(entry);
        }
        if (starOffset > 0) {
            starFieldMesh = new MeshRenderer();
            starFieldMesh.uploadStarTriangles(starVertices);
        }
        buildConstellationGeometry(snapshot.getConstellations());
        if (labelDiagnosticsEnabled) {
            Log.d(TAG, "label eligibility snapshot starEligible="
                    + labelDiagnostics.starLabelsAdded
                    + " starIneligibleMagnitude="
                    + labelDiagnostics.faintStarsWithoutLabels
                    + " starIneligibleUnnamed="
                    + labelDiagnostics.unnamedStarsWithoutLabels);
            labelDiagnostics.starLabelsAdded = 0;
            labelDiagnostics.faintStarsWithoutLabels = 0;
            labelDiagnostics.unnamedStarsWithoutLabels = 0;
        }
        // Sort by draw priority so higher-priority objects (e.g. Moon)
        // are drawn last and appear on top when overlapping.
        objectEntries.sort(Comparator.comparingInt(e -> e.drawPriority));
    }

    private int appendStar(float[] vertices, int offset, ObservableObject object) {
        double azimuth = Math.toRadians(object.getAzimuthDegrees());
        double altitude = Math.toRadians(object.getAltitudeDegrees());
        double cosAltitude = Math.cos(altitude);
        double cx = cosAltitude * Math.sin(azimuth);
        double cy = Math.sin(altitude);
        double cz = -cosAltitude * Math.cos(azimuth);
        double eastX = Math.cos(azimuth);
        double eastZ = Math.sin(azimuth);
        double upX = -Math.sin(altitude) * Math.sin(azimuth);
        double upY = Math.cos(altitude);
        double upZ = Math.sin(altitude) * Math.cos(azimuth);
        double magnitude = object.getTarget().getVisualMagnitude();
        float halfSize = (float) Math.max(0.003,
                Math.min(0.06, 0.012 * Math.pow(10.0, -0.2 * (magnitude - 1.0))));
        offset = appendStarVertex(
                vertices, offset, cx, cy, cz, eastX, upX, eastZ, upY, upZ,
                -halfSize, -halfSize, 0f, 0f, (float) magnitude);
        offset = appendStarVertex(
                vertices, offset, cx, cy, cz, eastX, upX, eastZ, upY, upZ,
                halfSize, -halfSize, 1f, 0f, (float) magnitude);
        offset = appendStarVertex(
                vertices, offset, cx, cy, cz, eastX, upX, eastZ, upY, upZ,
                halfSize, halfSize, 1f, 1f, (float) magnitude);
        offset = appendStarVertex(
                vertices, offset, cx, cy, cz, eastX, upX, eastZ, upY, upZ,
                -halfSize, -halfSize, 0f, 0f, (float) magnitude);
        offset = appendStarVertex(
                vertices, offset, cx, cy, cz, eastX, upX, eastZ, upY, upZ,
                halfSize, halfSize, 1f, 1f, (float) magnitude);
        return appendStarVertex(
                vertices, offset, cx, cy, cz, eastX, upX, eastZ, upY, upZ,
                -halfSize, halfSize, 0f, 1f, (float) magnitude);
    }

    private static int appendStarVertex(
            float[] vertices,
            int offset,
            double cx,
            double cy,
            double cz,
            double eastX,
            double upX,
            double eastZ,
            double upY,
            double upZ,
            double east,
            double up,
            float textureU,
            float textureV,
            float magnitude) {
        vertices[offset++] = (float) ((cx + eastX * east + upX * up) * WORLD_SCALE);
        vertices[offset++] = (float) ((cy + upY * up) * WORLD_SCALE);
        vertices[offset++] = (float) ((cz + eastZ * east + upZ * up) * WORLD_SCALE);
        vertices[offset++] = textureU;
        vertices[offset++] = textureV;
        vertices[offset++] = magnitude;
        return offset;
    }

    private void buildConstellationGeometry(List<ObservableConstellation> constellations) {
        int vertexCount = 0;
        for (ObservableConstellation constellation : constellations) {
            for (List<com.skyobservatory.api.SkyCoordinate> line
                    : constellation.getLineFigures()) {
                vertexCount += (line.size() - 1) * 2;
            }
        }
        if (vertexCount > 0) {
            float[] vertices = new float[vertexCount * 3];
            int offset = 0;
            for (ObservableConstellation constellation : constellations) {
                for (List<com.skyobservatory.api.SkyCoordinate> line
                        : constellation.getLineFigures()) {
                    for (int i = 1; i < line.size(); i++) {
                        offset = appendLineVertex(vertices, offset, line.get(i - 1));
                        offset = appendLineVertex(vertices, offset, line.get(i));
                    }
                }
            }
            constellationLinesMesh = new MeshRenderer();
            constellationLinesMesh.uploadLines(vertices);
        }

        for (ObservableConstellation constellation : constellations) {
            addExtraLabel(
                    "constellation:" + constellation.getDefinition().getAbbreviation(),
                    "constellation",
                    constellation.getDefinition().getLatinName(),
                    "constellation label",
                    constellation.getLabelPosition(),
                    0.026f,
                    -0.045f,
                    SkyPalette.CONSTELLATION_LABEL);
        }
    }

    private static int appendLineVertex(
            float[] vertices, int offset, com.skyobservatory.api.SkyCoordinate coordinate) {
        vertices[offset++] = (float) (coordinate.getX() * WORLD_SCALE * 1.001);
        vertices[offset++] = (float) (coordinate.getY() * WORLD_SCALE * 1.001);
        vertices[offset++] = (float) (coordinate.getZ() * WORLD_SCALE * 1.001);
        return offset;
    }

    private void addExtraLabel(
            String id,
            String kind,
            String name,
            String eligibility,
            com.skyobservatory.api.SkyCoordinate position,
            float halfHeight,
            float offsetY,
            int labelColor) {
        MeshRenderer mesh = objectFactory.buildLabelQuad();
        mesh.modelMatrix = Matrix4.identity();
        mesh.modelMatrix.set(12, (float) (position.getX() * WORLD_SCALE));
        mesh.modelMatrix.set(13, (float) (position.getY() * WORLD_SCALE));
        mesh.modelMatrix.set(14, (float) (position.getZ() * WORLD_SCALE));
        int textureId = resources.getOrCreateLabelTexture(name, labelColor);
        extraLabels.add(new ScreenLabel(
                id,
                kind,
                name,
                eligibility,
                mesh,
                textureId,
                resources.getLabelAspect(name),
                halfHeight,
                offsetY));
    }

    private void cleanupSupplementalMeshes() {
        if (starFieldMesh != null) {
            starFieldMesh.cleanup();
            starFieldMesh = null;
        }
        if (constellationLinesMesh != null) {
            constellationLinesMesh.cleanup();
            constellationLinesMesh = null;
        }
        for (ScreenLabel label : extraLabels) label.mesh.cleanup();
        extraLabels.clear();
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
// Grid lines use the shared subdued blue-gray palette.
    private void drawGrid(Matrix4 vp) {
        if (!gridTransformReady) {
            return;
        }
        GLES30.glDepthMask(false);
        GLES30.glUseProgram(shaders.lineProgram);
        Matrix4 gridVp = vp.multiply(gridTransform);
        GLES30.glUniformMatrix4fv(shaders.lineMvp, 1, false, gridVp.floatArray(), 0);

        for (CelestialGrid.GridLine line : gridLines) {
            switch (line.type) {
                case EQUATOR:
                    setUniformColor(shaders.lineColor, SkyPalette.HORIZON_GRID, 0.62f);
                    break;
                case PRIME_MERIDIAN:
                    setUniformColor(shaders.lineColor, SkyPalette.HORIZON_GRID, 0.48f);
                    break;
                case ECLIPTIC:
                    setUniformColor(shaders.lineColor, SkyPalette.ECLIPTIC, 0.68f);
                    break;
                case DECLINATION:
                    setUniformColor(shaders.lineColor, SkyPalette.HORIZON_GRID, 0.34f);
                    break;
                case RIGHT_ASCENSION:
                default:
                    setUniformColor(shaders.lineColor, SkyPalette.HORIZON_GRID, 0.24f);
                    break;
            }
            line.renderer.draw();
        }
        GLES30.glDepthMask(true);
    }

    // Subdued horizon ring drawn once so it remains visible without competing
    // with stars or adding a redundant glow pass.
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
        setUniformColor(shaders.horizonColor, SkyPalette.HORIZON_GRID, 0.68f);
        horizonRing.draw();
        GLES30.glEnable(GLES30.GL_DEPTH_TEST);
        GLES30.glDepthMask(true);
    }

    private static void setUniformColor(int location, int color, float alpha) {
        GLES30.glUniform4f(
                location,
                Color.red(color) / 255f,
                Color.green(color) / 255f,
                Color.blue(color) / 255f,
                alpha);
    }

    private static void setUniformRgb(int location, int color) {
        GLES30.glUniform3f(
                location,
                Color.red(color) / 255f,
                Color.green(color) / 255f,
                Color.blue(color) / 255f);
    }

    private static Matrix4 toMatrix4(double[] rowMajor) {
        Matrix4 matrix = Matrix4.identity();
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 3; column++) {
                matrix.set(column * 4 + row, (float) rowMajor[row * 3 + column]);
            }
        }
        return matrix;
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

    private void drawConstellations(Matrix4 vp) {
        if (constellationLinesMesh == null) return;
        GLES30.glDepthMask(false);
        GLES30.glDisable(GLES30.GL_DEPTH_TEST);
        GLES30.glUseProgram(shaders.lineProgram);
        GLES30.glUniformMatrix4fv(shaders.lineMvp, 1, false, vp.floatArray(), 0);
        setUniformColor(shaders.lineColor, SkyPalette.CONSTELLATION_LINE, 0.78f);
        constellationLinesMesh.draw();
        GLES30.glEnable(GLES30.GL_DEPTH_TEST);
        GLES30.glDepthMask(true);
    }

    // Generic object draw loop -- O(n), no per-type branching.
// Entries are sorted by drawPriority so that higher-priority objects
// (e.g. Moon) are drawn last and appear on top when overlapping.
// For each entry, the ring (if present) is drawn first, then the body
// sphere, so the ring back half sits behind the planet.
// Pass 1: draw all body spheres and rings (3D, depth-tested).
// Pass 2: draw all labels as 2D screen-space overlay after the 3D pass.
// Labels are not depth-occluded; overlapping labels are culled by priority.
    private void drawCelestialObjects(Matrix4 vp) {
        // Pass 1 -- 3D body spheres and rings, drawn in priority order.
        // Rings are drawn before their body sphere so the back half sits
        // behind the planet.  The body shader writes alpha=1.0 so the
        // planet is fully opaque and correctly occludes the ring behind it.
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0);

        if (starFieldMesh != null) {
            GLES30.glDepthMask(false);
            GLES30.glEnable(GLES30.GL_BLEND);
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA);
            GLES30.glUseProgram(shaders.starProgram);
            GLES30.glUniformMatrix4fv(shaders.starMvp, 1, false, vp.floatArray(), 0);
            setUniformRgb(shaders.starBrightColor, SkyPalette.STAR_CORE);
            setUniformRgb(shaders.starFaintColor, SkyPalette.FAINT_STAR);
            setUniformRgb(shaders.starGlowColor, SkyPalette.BRIGHT_STAR_GLOW);
            starFieldMesh.draw();
            GLES30.glDepthMask(true);
        }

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
        // Labels with screen-space bounds overlapping an already accepted label
        // are skipped, with body labels taking priority over star and constellation labels.
        GLES30.glDepthMask(false);
        GLES30.glDisable(GLES30.GL_DEPTH_TEST);
        GLES30.glUseProgram(shaders.labelProgram);
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
        GLES30.glUniform1i(shaders.labelTex, 0);
        if (labelDiagnosticsEnabled) {
            labelBlendEnabled = GLES30.glIsEnabled(GLES30.GL_BLEND);
            labelDepthTestEnabled = GLES30.glIsEnabled(GLES30.GL_DEPTH_TEST);
            GLES30.glGetIntegerv(GLES30.GL_CURRENT_PROGRAM, labelProgramState, 0);
            labelProgramId = labelProgramState[0];
        }

        // Labels follow the device roll so their text stays upright on screen.
        float labelRoll = (sensorController != null && sensorController.hasOrientation())
                ? sensorController.getLabelRollRadians() : 0f;
        GLES30.glUniform1f(shaders.labelRoll, labelRoll);
        GLES30.glUniform1f(shaders.labelAspect,
                viewportH > 0 ? (float) viewportW / (float) viewportH : 1f);

        if (labelDiagnosticsEnabled) labelStateTracker.beginFrame();

        // Aspect ratio correction: NDC x spans [-1,+1] across the screen width,
        // NDC y spans [-1,+1] across the screen height.  To make the label quad
        // appear at the correct pixel aspect ratio we scale the half-width by
        // (height / width), i.e. the inverse screen aspect.
        float invAspect = (viewportW > 0) ? (float) viewportH / (float) viewportW : 1f;

        for (ObservableObjectEntry entry : objectEntries) {
            float wx = entry.bodyMesh.modelMatrix.get(12);
            float wy = entry.bodyMesh.modelMatrix.get(13);
            float wz = entry.bodyMesh.modelMatrix.get(14);
            drawScreenLabel(
                    entry.labelId,
                    "object",
                    entry.displayName,
                    "object label configured",
                    entry.labelMesh,
                    entry.labelTextureId,
                    entry.labelAspect,
                    LABEL_NDC_HALF_H,
                    LABEL_NDC_OFFSET_Y,
                    wx,
                    wy,
                    wz,
                    vp,
                    invAspect);
        }
        for (ScreenLabel label : extraLabels) {
            float wx = label.mesh.modelMatrix.get(12);
            float wy = label.mesh.modelMatrix.get(13);
            float wz = label.mesh.modelMatrix.get(14);
            drawScreenLabel(
                    label.id,
                    label.kind,
                    label.name,
                    label.eligibility,
                    label.mesh,
                    label.textureId,
                    label.aspect,
                    label.halfHeight,
                    label.offsetY,
                    wx,
                    wy,
                    wz,
                    vp,
                    invAspect);
        }
        if (labelDiagnosticsEnabled) labelStateTracker.endFrame();

        GLES30.glEnable(GLES30.GL_DEPTH_TEST);
        GLES30.glDepthMask(true);
    }

    private void drawScreenLabel(
            String id,
            String kind,
            String name,
            String eligibility,
            MeshRenderer mesh,
            int textureId,
            float labelAspect,
            float halfHeight,
            float offsetY,
            float wx,
            float wy,
            float wz,
            Matrix4 vp,
            float invAspect) {
        LabelProjection.project(vp, wx, wy, wz, labelClipCoordinates);
        float cx = labelClipCoordinates[0];
        float cy = labelClipCoordinates[1];
        float cz = labelClipCoordinates[2];
        float cw = labelClipCoordinates[3];
        float ndcX = cx / cw;
        float ndcY = cy / cw;
        float ndcZ = cz / cw;

        String visibilityRejection =
                LabelProjection.visibilityRejection(cw, ndcX, ndcY);
        if (visibilityRejection != null) {
            if (labelDiagnosticsEnabled) {
                recordLabelState(
                        id, kind, name, eligibility, visibilityRejection,
                        cx, cy, cz, cw, ndcX, ndcY, ndcZ,
                        textureId, mesh, false, false,
                        GLES30.GL_NO_ERROR, GLES30.GL_NO_ERROR);
            }
            return;
        }
        float halfWidth = halfHeight * labelAspect * invAspect;
        GLES30.glUniform2f(shaders.labelNdcCenter, ndcX, ndcY);
        GLES30.glUniform1f(shaders.labelNdcOffsetY, offsetY);
        GLES30.glUniform1f(shaders.labelNdcHalfW, halfWidth);
        GLES30.glUniform1f(shaders.labelNdcHalfH, halfHeight);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textureId);
        boolean meshAvailable = mesh.isInitialized();
        int glErrorBeforeDraw = labelDiagnosticsEnabled
                ? GLES30.glGetError() : GLES30.GL_NO_ERROR;
        mesh.draw();
        int glErrorAfterDraw = labelDiagnosticsEnabled
                ? GLES30.glGetError() : GLES30.GL_NO_ERROR;
        if (labelDiagnosticsEnabled) {
            String outcome = meshAvailable ? "DRAW_SUBMITTED" : "DRAW_NOT_SUBMITTED";
            if (!Float.isFinite(ndcX) || !Float.isFinite(ndcY) || !Float.isFinite(ndcZ)) {
                outcome += "_NON_FINITE";
            }
            recordLabelState(
                    id, kind, name, eligibility, outcome,
                    cx, cy, cz, cw, ndcX, ndcY, ndcZ,
                    textureId,
                    mesh,
                    meshAvailable,
                    meshAvailable
                            && glErrorBeforeDraw == GLES30.GL_NO_ERROR
                            && glErrorAfterDraw == GLES30.GL_NO_ERROR,
                    glErrorBeforeDraw,
                    glErrorAfterDraw);
        }
    }

    private void recordLabelState(
            String id,
            String kind,
            String name,
            String eligibility,
            String outcome,
            float clipX,
            float clipY,
            float clipZ,
            float clipW,
            float ndcX,
            float ndcY,
            float ndcZ,
            int textureId,
            MeshRenderer mesh,
            boolean drawSubmitted,
            boolean drawSubmissionSuccessful,
            int glErrorBeforeDraw,
            int glErrorAfterDraw) {
        if (!labelDiagnosticsEnabled) return;
        labelStateTracker.record(
                id,
                kind,
                name,
                true,
                eligibility,
                outcome,
                clipX,
                clipY,
                clipZ,
                clipW,
                ndcX,
                ndcY,
                ndcZ,
                viewportW,
                viewportH,
                labelBlendEnabled,
                labelDepthTestEnabled,
                labelProgramId,
                isLabelTextureAvailable(textureId),
                mesh.isInitialized(),
                drawSubmitted,
                drawSubmissionSuccessful,
                glErrorBeforeDraw,
                glErrorAfterDraw);
    }

    private boolean isLabelTextureAvailable(int textureId) {
        if (textureId == 0) return false;
        Boolean available = labelTextureAvailability.get(textureId);
        if (available == null) {
            available = GLES30.glIsTexture(textureId);
            labelTextureAvailability.put(textureId, available);
        }
        return available;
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
