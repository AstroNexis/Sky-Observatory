package com.skyobservatory.camera;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class SensorControllerTest {

    @Test
    public void labelRollSnapsSymmetricallyInShaderCoordinates() {
        float halfQuarterTurn = (float) (Math.PI / 4.0);
        float quarterTurn = (float) (Math.PI / 2.0);

        assertEquals(quarterTurn, SensorController.snapLabelRoll(halfQuarterTurn), 1e-6f);
        assertEquals(-quarterTurn, SensorController.snapLabelRoll(-halfQuarterTurn), 1e-6f);
    }

    @Test
    public void landscapeLabelRollFollowsBothDisplayRotationDirections() {
        float quarterTurn = (float) (Math.PI / 2.0);
        float[] portraitMatrix = {
                1f, 0f, 0f,
                0f, 0f, -1f,
                0f, 1f, 0f
        };
        assertLabelRollForDisplayRotation(
                portraitMatrix, android.view.Surface.ROTATION_0, 0f);

        float[] landscapeSensorMatrix = {
                -1f, 0f, 0f,
                0f, 0f, -1f,
                0f, -1f, 0f
        };
        assertLabelRollForDisplayRotation(
                landscapeSensorMatrix, android.view.Surface.ROTATION_90, quarterTurn);
        assertLabelRollForDisplayRotation(
                landscapeSensorMatrix, android.view.Surface.ROTATION_270, -quarterTurn);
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
    public void portraitSensorPoseMapsRearCameraDirectionToNorth() {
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
    public void displayRotationsPreserveTheSameCameraFrameAfterPhysicalDeviceRoll() {
        float[][] matrices = {
                {
                        1f, 0f, 0f,
                        0f, 0f, -1f,
                        0f, 1f, 0f
                },
                {
                        0f, 1f, 0f,
                        0f, 0f, -1f,
                        -1f, 0f, 0f
                },
                {
                        -1f, 0f, 0f,
                        0f, 0f, -1f,
                        0f, -1f, 0f
                },
                {
                        0f, -1f, 0f,
                        0f, 0f, -1f,
                        1f, 0f, 0f
                }
        };
        int[] rotations = {
                android.view.Surface.ROTATION_0,
                android.view.Surface.ROTATION_90,
                android.view.Surface.ROTATION_180,
                android.view.Surface.ROTATION_270
        };
        float[] expectedPortraitMatrix = {
                1f, 0f, 0f,
                0f, 0f, -1f,
                0f, 1f, 0f
        };

        for (int i = 0; i < rotations.length; i++) {
            float[] displayMatrix = new float[9];
            SensorController.remapMatrixForDisplay(matrices[i], rotations[i], displayMatrix);
            for (int j = 0; j < displayMatrix.length; j++) {
                assertEquals(expectedPortraitMatrix[j], displayMatrix[j], 1e-6f);
            }

            float[] orientation = new float[6];
            SensorController.extractCameraOrientation(displayMatrix, orientation);
            assertEquals(0f, orientation[0], 1e-6f);
            assertEquals(0f, orientation[1], 1e-6f);
            assertEquals(-1f, orientation[2], 1e-6f);
            assertEquals(0f, orientation[3], 1e-6f);
            assertEquals(1f, orientation[4], 1e-6f);
            assertEquals(0f, orientation[5], 1e-6f);
        }
    }

    @Test
    public void positiveDeclinationRotatesMagneticNorthIntoTrueEast() {
        float[] orientation = new float[6];
        orientation[2] = -1f;
        orientation[4] = 1f;
        SensorController.applyMagneticDeclination(orientation, 90f);

        assertEquals(1f, orientation[0], 1e-6f);
        assertEquals(0f, orientation[2], 1e-6f);
        assertEquals(1f, orientation[4], 1e-6f);
    }

    @Test
    public void negativeDeclinationRotatesMagneticNorthIntoTrueWest() {
        float[] orientation = new float[6];
        orientation[2] = -1f;
        orientation[4] = 1f;
        SensorController.applyMagneticDeclination(orientation, -90f);

        assertEquals(-1f, orientation[0], 1e-6f);
        assertEquals(0f, orientation[2], 1e-6f);
        assertEquals(1f, orientation[4], 1e-6f);
    }

    @Test
    public void quarterTurnQuaternionMatrixFixturePreservesAndroidAxisConvention() {
        // q=(0,0,sin(45 deg),cos(45 deg)): a +90 degree rotation about world Z.
        float[] matrix = {
                0f, -1f, 0f,
                1f, 0f, 0f,
                0f, 0f, 1f
        };
        float[] orientation = new float[6];
        SensorController.extractCameraOrientation(matrix, orientation);

        assertEquals(0f, orientation[0], 1e-6f);
        assertEquals(-1f, orientation[1], 1e-6f);
        assertEquals(0f, orientation[2], 1e-6f);
        assertEquals(-1f, orientation[3], 1e-6f);
        assertEquals(0f, orientation[4], 1e-6f);
        assertEquals(0f, orientation[5], 1e-6f);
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
        assertEquals((float) Math.PI, SensorController.calculateLabelRollRadians(
                new float[]{0f, 0f, -1f, 0f, -1f, 0f},
                previousGravityUp, previousForward), 1e-6f);
    }

    @Test
    public void labelRollUsesDeadZoneAtAndAroundPoleThreshold() {
        assertPoleThreshold(0.499f, 0f);
        assertPoleThreshold(0.5f, (float) Math.PI);
        assertPoleThreshold(0.501f, (float) Math.PI);
    }

    @Test
    public void cameraBasisMatchesKnownAltitudesAndStaysContinuousAcrossVertical() {
        float[] previousForward = null;
        float[] previousUp = null;
        for (int degree = -100; degree <= 100; degree++) {
            double altitude = Math.toRadians(degree);
            float[] expectedForward = {
                    0f, (float) Math.sin(altitude), (float) -Math.cos(altitude)
            };
            float[] expectedUp = {
                    0f, (float) Math.cos(altitude), (float) Math.sin(altitude)
            };
            float[] orientation = new float[6];
            SensorController.extractCameraOrientation(
                    sensorMatrixForCamera(expectedForward, expectedUp), orientation);

            assertVector(expectedForward, orientation, 0);
            assertVector(expectedUp, orientation, 3);
            assertEquals(0f, dot(orientation, 0, orientation, 3), 1e-6f);
            assertEquals(1f, dot(orientation, 0, orientation, 0), 1e-6f);
            assertEquals(1f, dot(orientation, 3, orientation, 3), 1e-6f);
            if (previousForward != null) {
                assertTrue(dot(previousForward, 0, orientation, 0) > 0.99f);
                assertTrue(dot(previousUp, 0, orientation, 3) > 0.99f);
            }
            previousForward = new float[]{orientation[0], orientation[1], orientation[2]};
            previousUp = new float[]{orientation[3], orientation[4], orientation[5]};
        }
    }

    @Test
    public void cardinalAzimuthsMapToEastNorthSouthAndWest() {
        float[][] expectedForward = {
                {0f, 0f, -1f},
                {1f, 0f, 0f},
                {0f, 0f, 1f},
                {-1f, 0f, 0f}
        };
        for (int azimuth = 0; azimuth < 360; azimuth += 90) {
            double radians = Math.toRadians(azimuth);
            float[] forward = {
                    (float) Math.sin(radians), 0f, (float) -Math.cos(radians)
            };
            float[] orientation = new float[6];
            SensorController.extractCameraOrientation(
                    sensorMatrixForCamera(forward, new float[]{0f, 1f, 0f}), orientation);

            assertVector(expectedForward[azimuth / 90], orientation, 0);
            assertVector(new float[]{0f, 1f, 0f}, orientation, 3);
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

    private static void assertLabelRollForDisplayRotation(
            float[] sensorMatrix, int displayRotation, float expectedRoll) {
        float[] displayMatrix = new float[9];
        SensorController.remapMatrixForDisplay(sensorMatrix, displayRotation, displayMatrix);
        float[] orientation = new float[6];
        SensorController.extractCameraOrientation(displayMatrix, orientation);

        assertEquals(expectedRoll, SensorController.calculateLabelRollRadians(
                orientation, new float[3], new float[3]), 1e-6f);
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

    private static float[] sensorMatrixForCamera(float[] forward, float[] up) {
        float rx = forward[1] * up[2] - forward[2] * up[1];
        float ry = forward[2] * up[0] - forward[0] * up[2];
        float rz = forward[0] * up[1] - forward[1] * up[0];

        // Android device axes are screen-right, screen-up, and screen-normal.
        // The app camera looks along the opposite of the screen normal.
        float[] appRotation = {
                rx, up[0], -forward[0],
                ry, up[1], -forward[1],
                rz, up[2], -forward[2]
        };
        // Convert app (east, up, south) coordinates back to Android (east, north, up).
        return new float[]{
                appRotation[0], appRotation[1], appRotation[2],
                -appRotation[6], -appRotation[7], -appRotation[8],
                appRotation[3], appRotation[4], appRotation[5]
        };
    }

    private static void assertVector(float[] expected, float[] actual, int offset) {
        assertEquals(expected[0], actual[offset], 1e-6f);
        assertEquals(expected[1], actual[offset + 1], 1e-6f);
        assertEquals(expected[2], actual[offset + 2], 1e-6f);
    }

    private static float dot(float[] a, int aOffset, float[] b, int bOffset) {
        return a[aOffset] * b[bOffset]
                + a[aOffset + 1] * b[bOffset + 1]
                + a[aOffset + 2] * b[bOffset + 2];
    }
}
