package com.skyobservatory.camera;

import com.skyobservatory.math.Matrix4;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class SkyCameraTest {

    @Test
    public void portraitNorthViewUsesRightUpForwardRows() {
        SkyCamera camera = new SkyCamera();
        camera.buildViewFromVectors(0f, 0f, -1f, 0f, 1f, 0f);
        Matrix4 view = camera.getViewMatrix();

        assertVector(view, 0, 1f, 0f, 0f);
        assertVector(view, 4, 0f, 1f, 0f);
        assertVector(view, 8, 0f, 0f, 1f);
    }

    @Test
    public void eastFacingViewHasRightHandedScreenAxes() {
        SkyCamera camera = new SkyCamera();
        camera.buildViewFromVectors(1f, 0f, 0f, 0f, 1f, 0f);
        Matrix4 view = camera.getViewMatrix();

        assertVector(view, 0, 0f, 0f, 1f);
        assertVector(view, 4, 0f, 1f, 0f);
        assertVector(view, 8, -1f, 0f, 0f);
    }

    @Test
    public void portraitAndLandscapeProjectionChangeAspectOnly() {
        SkyCamera camera = new SkyCamera();
        camera.buildViewFromVectors(0f, 0f, -1f, 0f, 1f, 0f);

        camera.setAspect(9f / 16f);
        Matrix4 portraitView = camera.getViewMatrix();
        camera.setAspect(16f / 9f);
        Matrix4 landscapeView = camera.getViewMatrix();

        for (int i = 0; i < 16; i++) {
            assertEquals(portraitView.get(i), landscapeView.get(i), 1e-6f);
        }
    }

    private static void assertVector(Matrix4 matrix, int offset,
                                     float x, float y, float z) {
        assertEquals(x, matrix.get(offset), 1e-6f);
        assertEquals(y, matrix.get(offset + 1), 1e-6f);
        assertEquals(z, matrix.get(offset + 2), 1e-6f);
    }
}
