package com.skyobservatory.camera;

import com.skyobservatory.math.Matrix4;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class SkyCameraTest {

    @Test
    public void portraitNorthViewMapsCameraBasisIntoViewSpace() {
        SkyCamera camera = new SkyCamera();
        camera.buildViewFromVectors(0f, 0f, -1f, 0f, 1f, 0f);
        Matrix4 view = camera.getViewMatrix();

        assertVector(transformDirection(view, 1f, 0f, 0f), 1f, 0f, 0f);
        assertVector(transformDirection(view, 0f, 1f, 0f), 0f, 1f, 0f);
        assertVector(transformDirection(view, 0f, 0f, -1f), 0f, 0f, -1f);
    }

    @Test
    public void eastFacingViewUsesInverseCameraBasis() {
        SkyCamera camera = new SkyCamera();
        camera.buildViewFromVectors(1f, 0f, 0f, 0f, 1f, 0f);
        Matrix4 view = camera.getViewMatrix();

        assertVector(transformDirection(view, 1f, 0f, 0f), 0f, 0f, -1f);
        assertVector(transformDirection(view, 0f, 1f, 0f), 0f, 1f, 0f);
        assertVector(transformDirection(view, 0f, 0f, 1f), 1f, 0f, 0f);
    }

    @Test
    public void rolledCameraMapsForwardUpAndRightToOrthonormalViewAxes() {
        SkyCamera camera = new SkyCamera();
        float[] forward = {0.6f, 0f, -0.8f};
        float[] up = {0.4f, 0.8660254f, 0.3f};
        Matrix4 view = cameraView(camera, forward, up);
        float[] right = {
                forward[1] * up[2] - forward[2] * up[1],
                forward[2] * up[0] - forward[0] * up[2],
                forward[0] * up[1] - forward[1] * up[0]
        };

        assertVector(transformDirection(view, forward), 0f, 0f, -1f);
        assertVector(transformDirection(view, up), 0f, 1f, 0f);
        assertVector(transformDirection(view, right), 1f, 0f, 0f);
    }

    @Test
    public void fixedNorthObjectProjectsLeftWhenCameraFacesNortheast() {
        SkyCamera camera = new SkyCamera();
        float diagonal = (float) Math.sqrt(0.5);
        camera.buildViewFromVectors(diagonal, 0f, -diagonal, 0f, 1f, 0f);

        float[] clip = transform(camera.getVpMatrix(), 0f, 0f, -1f, 1f);
        assertTrue(clip[3] > 0f);
        assertTrue(clip[0] / clip[3] < 0f);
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

    private static Matrix4 cameraView(SkyCamera camera, float[] forward, float[] up) {
        camera.buildViewFromVectors(
                forward[0], forward[1], forward[2],
                up[0], up[1], up[2]);
        return camera.getViewMatrix();
    }

    private static float[] transformDirection(Matrix4 matrix, float x, float y, float z) {
        return transformDirection(matrix, new float[]{x, y, z});
    }

    private static float[] transformDirection(Matrix4 matrix, float[] vector) {
        return new float[]{
                matrix.get(0) * vector[0] + matrix.get(4) * vector[1] + matrix.get(8) * vector[2],
                matrix.get(1) * vector[0] + matrix.get(5) * vector[1] + matrix.get(9) * vector[2],
                matrix.get(2) * vector[0] + matrix.get(6) * vector[1] + matrix.get(10) * vector[2]
        };
    }

    private static float[] transform(Matrix4 matrix, float x, float y, float z, float w) {
        return new float[]{
                matrix.get(0) * x + matrix.get(4) * y + matrix.get(8) * z + matrix.get(12) * w,
                matrix.get(1) * x + matrix.get(5) * y + matrix.get(9) * z + matrix.get(13) * w,
                matrix.get(2) * x + matrix.get(6) * y + matrix.get(10) * z + matrix.get(14) * w,
                matrix.get(3) * x + matrix.get(7) * y + matrix.get(11) * z + matrix.get(15) * w
        };
    }

    private static void assertVector(float[] actual, float x, float y, float z) {
        assertEquals(x, actual[0], 1e-6f);
        assertEquals(y, actual[1], 1e-6f);
        assertEquals(z, actual[2], 1e-6f);
    }
}
