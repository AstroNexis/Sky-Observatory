package com.skyobservatory.camera;

import android.hardware.SensorManager;
import android.view.Surface;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class SensorControllerTest {

    @Test
    public void labelRollSnapsSymmetricallyAtHalfQuarterTurns() {
        float halfQuarterTurn = (float) (Math.PI / 4.0);
        float quarterTurn = (float) (Math.PI / 2.0);

        assertEquals(-quarterTurn, SensorController.snapLabelRoll(halfQuarterTurn), 1e-6f);
        assertEquals(quarterTurn, SensorController.snapLabelRoll(-halfQuarterTurn), 1e-6f);
    }

    @Test
    public void labelRollUsesDefaultOrientationNearPoles() {
        float[] previousGravityUp = new float[3];
        float[] previousForward = new float[3];

        assertEquals(0f, SensorController.calculateLabelRollRadians(
                new float[]{0f, 1f, 0f, 0f, 0f, 1f},
                previousGravityUp, previousForward), 1e-6f);
        assertEquals(0f, SensorController.calculateLabelRollRadians(
                new float[]{0f, -1f, 0f, 0f, 0f, -1f},
                previousGravityUp, previousForward), 1e-6f);
        assertEquals(0f, SensorController.calculateLabelRollRadians(
                new float[]{0f, 0.999f, -0.0447f, 0f, 0.0447f, 0.999f},
                previousGravityUp, previousForward), 1e-6f);
        assertEquals(0f, SensorController.calculateLabelRollRadians(
                new float[]{0f, -0.999f, -0.0447f, 0f, 0.0447f, -0.999f},
                previousGravityUp, previousForward), 1e-6f);
    }

    @Test
    public void labelRollStaysHorizontalNearDownwardPoleRegardlessOfDeviceRoll() {
        float roll = SensorController.calculateLabelRollRadians(
                new float[]{0f, -0.98f, -0.198997f, 1f, 0f, 0f},
                new float[3], new float[3]);

        assertEquals(0f, roll, 1e-6f);
    }

    @Test
    public void labelRollStaysContinuousAcrossBothPoles() {
        float[] previousGravityUp = new float[3];
        float[] previousForward = new float[3];
        float before = SensorController.calculateLabelRollRadians(
                new float[]{0f, 0.995f, -0.1f, 0f, 0.1f, 0.995f},
                previousGravityUp, previousForward);
        float after = SensorController.calculateLabelRollRadians(
                new float[]{0f, 0.995f, 0.1f, 0f, 0.1f, 0.995f},
                previousGravityUp, previousForward);
        assertEquals(0f, before, 1e-6f);
        assertEquals(before, after, 1e-6f);

        previousGravityUp = new float[3];
        previousForward = new float[3];
        before = SensorController.calculateLabelRollRadians(
                new float[]{0f, -0.995f, -0.1f, 0f, 0.1f, -0.995f},
                previousGravityUp, previousForward);
        after = SensorController.calculateLabelRollRadians(
                new float[]{0f, -0.995f, 0.1f, 0f, 0.1f, -0.995f},
                previousGravityUp, previousForward);
        assertEquals(0f, before, 1e-6f);
        assertEquals(before, after, 1e-6f);
    }

    @Test
    public void abruptShakeDoesNotKeepStaleGravityReference() {
        float[] previousGravityUp = new float[3];
        float[] previousForward = new float[3];

        SensorController.calculateLabelRollRadians(
                new float[]{0f, 0.995f, -0.1f, 0f, 0.1f, 0.995f},
                previousGravityUp, previousForward);
        float roll = SensorController.calculateLabelRollRadians(
                new float[]{0f, -0.995f, -0.1f, 0f, 0.1f, -0.995f},
                previousGravityUp, previousForward);

        assertEquals(0f, roll, 1e-6f);
    }

    @Test
    public void cameraBasisIsExtractedFromRotationMatrixAxes() {
        float[] orientation = new float[6];
        SensorController.extractCameraOrientation(new float[]{
                1f, 0f, 0f,
                0f, 0f, -1f,
                0f, 1f, 0f
        }, orientation);

        assertEquals(0f, orientation[0], 1e-6f);
        assertEquals(0f, orientation[1], 1e-6f);
        assertEquals(-1f, orientation[2], 1e-6f);
        assertEquals(0f, orientation[3], 1e-6f);
        assertEquals(1f, orientation[4], 1e-6f);
        assertEquals(0f, orientation[5], 1e-6f);
    }

    @Test
    public void pointingDownExtractsCameraAndScreenAxesWithoutSidewaysRoll() {
        float[] orientation = new float[6];
        SensorController.extractCameraOrientation(new float[]{
                1f, 0f, 0f,
                0f, 1f, 0f,
                0f, 0f, 1f
        }, orientation);

        assertEquals(0f, orientation[0], 1e-6f);
        assertEquals(-1f, orientation[1], 1e-6f);
        assertEquals(0f, orientation[2], 1e-6f);
        assertEquals(0f, SensorController.calculateLabelRollRadians(
                orientation, new float[3], new float[3]), 1e-6f);
    }

    @Test
    public void displayAxesFollowAllFourDisplayRotations() {
        assertDisplayAxes(Surface.ROTATION_0, SensorManager.AXIS_X, SensorManager.AXIS_Y);
        assertDisplayAxes(
                Surface.ROTATION_90, SensorManager.AXIS_Y, SensorManager.AXIS_MINUS_X);
        assertDisplayAxes(
                Surface.ROTATION_180, SensorManager.AXIS_MINUS_X, SensorManager.AXIS_MINUS_Y);
        assertDisplayAxes(
                Surface.ROTATION_270, SensorManager.AXIS_MINUS_Y, SensorManager.AXIS_X);
    }

    @Test
    public void labelsStayHorizontalAcrossDownwardSweepAndNadirTransition() {
        float[] previousGravityUp = new float[3];
        float[] previousForward = new float[3];

        for (int degree = 0; degree <= 90; degree++) {
            float pitch = (float) Math.toRadians(degree);
            float[] orientation = orientationAtDownwardPitch(pitch, 0f);

            assertEquals("pitch " + degree, 0f,
                    SensorController.calculateLabelRollRadians(
                            orientation, previousGravityUp, previousForward),
                    1e-6f);
        }
    }

    @Test
    public void labelRollStaysContinuousDownToLevel() {
        float[] previousGravityUp = new float[3];
        float[] previousForward = new float[3];

        SensorController.calculateLabelRollRadians(
                new float[]{0f, -0.995f, -0.1f, 0f, 0.1f, -0.995f},
                previousGravityUp, previousForward);
        SensorController.calculateLabelRollRadians(
                new float[]{0f, -0.995f, 0.1f, 0f, 0.1f, -0.995f},
                previousGravityUp, previousForward);

        assertEquals(0f, SensorController.calculateLabelRollRadians(
                new float[]{0f, -1f, 0f, 0f, 0f, -1f},
                previousGravityUp, previousForward), 1e-6f);
        assertEquals(0f, SensorController.calculateLabelRollRadians(
                new float[]{0f, 0f, -1f, 0f, 1f, 0f},
                previousGravityUp, previousForward), 1e-6f);
    }

    @Test
    public void poleEntryAndExitInvalidatesStaleGravityReference() {
        float[] previousGravityUp = new float[3];
        float[] previousForward = new float[3];

        SensorController.calculateLabelRollRadians(
                new float[]{0f, 0.8f, -0.6f, 0f, 0.6f, 0.8f},
                previousGravityUp, previousForward);

        assertEquals(0f, SensorController.calculateLabelRollRadians(
                new float[]{0f, 1f, 0f, 0f, 0f, 1f},
                previousGravityUp, previousForward), 1e-6f);
        assertEquals(0f, previousGravityUp[0] + previousGravityUp[1]
                + previousGravityUp[2], 1e-6f);

        assertEquals(0f, SensorController.calculateLabelRollRadians(
                new float[]{0f, -0.8f, -0.6f, 0f, 0.6f, -0.8f},
                previousGravityUp, previousForward), 1e-6f);
    }

    @Test
    public void downwardToUprightAndInvertedOrientationsHaveStableRoll() {
        float[] previousGravityUp = new float[3];
        float[] previousForward = new float[3];

        SensorController.calculateLabelRollRadians(
                new float[]{0f, -1f, 0f, 0f, 0f, -1f},
                previousGravityUp, previousForward);
        assertEquals(0f, SensorController.calculateLabelRollRadians(
                new float[]{0f, 0f, -1f, 0f, 1f, 0f},
                previousGravityUp, previousForward), 1e-6f);

        previousGravityUp = new float[3];
        previousForward = new float[3];
        SensorController.calculateLabelRollRadians(
                new float[]{0f, -1f, 0f, 0f, 0f, -1f},
                previousGravityUp, previousForward);
        assertEquals((float) -Math.PI, SensorController.calculateLabelRollRadians(
                new float[]{0f, 0f, -1f, 0f, -1f, 0f},
                previousGravityUp, previousForward), 1e-6f);
    }

    @Test
    public void labelRollUsesDeadZoneAtAndAroundPoleThreshold() {
        assertPoleThreshold(0.499f, 0f);
        assertPoleThreshold(0.5f, (float) -Math.PI);
        assertPoleThreshold(0.501f, (float) -Math.PI);
    }

    @Test
    public void displayRotationMatricesProduceCoherentForwardUpAndLabelRoll() {
        float[][] matrices = {
                {
                        1f, 0f, 0f,
                        0f, 0f, -1f,
                        0f, 1f, 0f
                },
                {
                        0f, 1f, 0f,
                        0f, 0f, -1f,
                        1f, 0f, 0f
                },
                {
                        -1f, 0f, 0f,
                        0f, 0f, -1f,
                        0f, -1f, 0f
                },
                {
                        0f, -1f, 0f,
                        0f, 0f, -1f,
                        -1f, 0f, 0f
                }
        };
        float[] expectedUpX = {0f, 1f, 0f, -1f};
        float[] expectedUpY = {1f, 0f, -1f, 0f};
        float[] expectedRoll = {0f, (float) -Math.PI / 2f,
                (float) -Math.PI, (float) Math.PI / 2f};

        for (int i = 0; i < matrices.length; i++) {
            float[] orientation = new float[6];
            SensorController.extractCameraOrientation(matrices[i], orientation);

            assertEquals(0f, orientation[0], 1e-6f);
            assertEquals(0f, orientation[1], 1e-6f);
            assertEquals(-1f, orientation[2], 1e-6f);
            assertEquals(expectedUpX[i], orientation[3], 1e-6f);
            assertEquals(expectedUpY[i], orientation[4], 1e-6f);
            assertEquals(0f, orientation[5], 1e-6f);

            float roll = SensorController.calculateLabelRollRadians(
                    orientation, new float[3], new float[3]);
            assertEquals(expectedRoll[i], roll, 1e-6f);
        }
    }

    @Test
    public void fullYawRotationsKeepLevelLabelsHorizontal() {
        float[] previousGravityUp = new float[3];
        float[] previousForward = new float[3];

        for (int degree = 0; degree < 360; degree++) {
            double yaw = Math.toRadians(degree);
            float[] orientation = {
                    (float) Math.sin(yaw), 0f, (float) -Math.cos(yaw),
                    0f, 1f, 0f
            };
            assertEquals("yaw " + degree, 0f,
                    SensorController.calculateLabelRollRadians(
                            orientation, previousGravityUp, previousForward),
                    1e-6f);
        }
    }

    @Test
    public void arbitraryDeviceRollSnapsToQuarterTurns() {
        float[] forward = {0f, 0f, -1f};
        for (int degree = 0; degree < 360; degree += 15) {
            double roll = Math.toRadians(degree);
            float[] orientation = {
                    forward[0], forward[1], forward[2],
                    (float) Math.sin(roll), (float) Math.cos(roll), 0f
            };
            float result = SensorController.calculateLabelRollRadians(
                    orientation, new float[3], new float[3]);
            assertEquals(result / (float) (Math.PI / 2.0),
                    Math.rint(result / (float) (Math.PI / 2.0)), 1e-6f);
        }
    }

    @Test
    public void combinedPitchYawAndRollStaysOnQuarterTurns() {
        int[] yawDegrees = {0, 90, 180, 270};
        int[] pitchDegrees = {-45, 45};
        int[] rollDegrees = {0, 90, 180, 270};

        for (int yawDegree : yawDegrees) {
            for (int pitchDegree : pitchDegrees) {
                for (int rollDegree : rollDegrees) {
                    float[] orientation = combinedOrientation(
                            yawDegree, pitchDegree, rollDegree);
                    float result = SensorController.calculateLabelRollRadians(
                            orientation, new float[3], new float[3]);
                    assertEquals(result / (float) (Math.PI / 2.0),
                            Math.rint(result / (float) (Math.PI / 2.0)), 1e-6f);
                }
            }
        }
    }

    private static void assertPoleThreshold(float projectedGravity, float expectedRoll) {
        float fy = (float) Math.sqrt(1f - projectedGravity * projectedGravity);
        float fz = -projectedGravity;
        float[] orientation = {
                0f, fy, fz,
                0f, -projectedGravity, -fy
        };

        assertEquals(expectedRoll, SensorController.calculateLabelRollRadians(
                orientation, new float[3], new float[3]), 1e-6f);
    }

    private static void assertDisplayAxes(int rotation, int expectedX, int expectedY) {
        assertEquals(expectedX, SensorController.displayAxisX(rotation));
        assertEquals(expectedY, SensorController.displayAxisY(rotation));
    }

    private static float[] orientationAtDownwardPitch(float pitch, float roll) {
        float sinPitch = (float) Math.sin(pitch);
        float cosPitch = (float) Math.cos(pitch);
        float sinRoll = (float) Math.sin(roll);
        float cosRoll = (float) Math.cos(roll);

        return new float[]{
                0f, -sinPitch, -cosPitch,
                sinRoll, cosPitch * cosRoll, -sinPitch * cosRoll
        };
    }

    private static float[] combinedOrientation(int yawDegrees, int pitchDegrees,
                                               int rollDegrees) {
        float yaw = (float) Math.toRadians(yawDegrees);
        float pitch = (float) Math.toRadians(pitchDegrees);
        float roll = (float) Math.toRadians(rollDegrees);
        float cosPitch = (float) Math.cos(pitch);

        float[] forward = {
                (float) Math.sin(yaw) * cosPitch,
                (float) Math.sin(pitch),
                (float) -Math.cos(yaw) * cosPitch
        };
        float gx = -forward[0] * forward[1];
        float gy = 1f - forward[1] * forward[1];
        float gz = -forward[2] * forward[1];
        float gravityLength = (float) Math.sqrt(
                gx * gx + gy * gy + gz * gz);
        if (gravityLength > 1e-6f) {
            gx /= gravityLength;
            gy /= gravityLength;
            gz /= gravityLength;
        }

        float rx = forward[1] * gz - forward[2] * gy;
        float ry = forward[2] * gx - forward[0] * gz;
        float rz = forward[0] * gy - forward[1] * gx;
        float rightLength = (float) Math.sqrt(rx * rx + ry * ry + rz * rz);
        rx /= rightLength;
        ry /= rightLength;
        rz /= rightLength;

        float cosRoll = (float) Math.cos(roll);
        float sinRoll = (float) Math.sin(roll);
        float[] up = {
                cosRoll * gx + sinRoll * rx,
                cosRoll * gy + sinRoll * ry,
                cosRoll * gz + sinRoll * rz
        };
        return new float[]{
                forward[0], forward[1], forward[2],
                up[0], up[1], up[2]
        };
    }
}
