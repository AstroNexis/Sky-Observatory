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

package com.skyobservatory.camera;

import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.util.Log;
import android.view.Display;
import android.view.Surface;

public class SensorController implements SensorEventListener {

    private static final String TAG = "SensorController";
    private static final float LOW_PASS = 0.55f;
    private static final float LABEL_POLE_THRESHOLD = 0.5f;

    private final SensorManager sensorManager;
    private final Display display;
    private Sensor rotationVectorSensor;
    private Sensor accelerometer;
    private Sensor magneticField;

    private boolean usingRotationVector;
    private final float[] rotationMatrix = new float[9];
    private final float[] displayRotationMatrix = new float[9];
    private volatile float magneticDeclinationDegrees;

    private volatile float[] smoothedOrientation = new float[]{0, 0, -1, 0, 1, 0};
    private volatile boolean hasData;
    private final float[] lastLabelGravityUp = new float[3];
    private final float[] lastLabelForward = new float[3];

    private final float[] lastAccel = new float[3];
    private final float[] lastMag = new float[3];
    private boolean hasAccel, hasMag;

    public SensorController(SensorManager sensorManager, Display display) {
        this.sensorManager = sensorManager;
        this.display = display;
    }

    public void setMagneticDeclinationDegrees(float declinationDegrees) {
        magneticDeclinationDegrees = declinationDegrees;
    }

    public void start() {
        rotationVectorSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        if (rotationVectorSensor != null) {
            Log.d(TAG, "Using rotation vector sensor");
            usingRotationVector = true;
            sensorManager.registerListener(this, rotationVectorSensor, SensorManager.SENSOR_DELAY_GAME);
            return;
        }
        Log.d(TAG, "Rotation sensor not available, falling back to classic sensors");
        usingRotationVector = false;
        accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        magneticField = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
        if (accelerometer != null)
            sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_GAME);
        if (magneticField != null)
            sensorManager.registerListener(this, magneticField, SensorManager.SENSOR_DELAY_GAME);
    }

    public void stop() {
        sensorManager.unregisterListener(this);
    }

    public boolean hasOrientation() { return hasData; }

    public boolean copyOrientationTo(float[] destination) {
        if (!hasData) return false;
        System.arraycopy(smoothedOrientation, 0, destination, 0, 6);
        return true;
    }

    /**
     * Returns the rotation, in radians, to apply to screen-space labels so that
     * their text stays aligned with the device screen when the phone is rolled
     * in its own plane. The result snaps to one of four orientations (0, 90,
     * 180 or 270 degrees), so text is only ever horizontal or vertical. The
     * default orientation is used when looking nearly straight up or down,
     * where roll is undefined.
     */
    public float getLabelRollRadians() {
        float[] orientation = smoothedOrientation;
        return calculateLabelRollRadians(orientation, lastLabelGravityUp, lastLabelForward);
    }

    static float calculateLabelRollRadians(
            float[] orientation, float[] previousGravityUp, float[] previousForward) {
        float fx = orientation[0], fy = orientation[1], fz = orientation[2];
        float ux = orientation[3], uy = orientation[4], uz = orientation[5];

        // Gravity-up (world +Y) projected onto the plane perpendicular to forward.
        float gx = -fx * fy;
        float gy = 1f - fy * fy;
        float gz = -fz * fy;
        float gl = (float) Math.sqrt(gx * gx + gy * gy + gz * gz);
        // Keep labels horizontal within 30 degrees of straight up or down,
        // where the projected gravity reference is too unstable to define roll.
        if (gl < LABEL_POLE_THRESHOLD) {
            previousGravityUp[0] = 0f;
            previousGravityUp[1] = 0f;
            previousGravityUp[2] = 0f;
            previousForward[0] = fx;
            previousForward[1] = fy;
            previousForward[2] = fz;
            return 0f;
        }
        gx /= gl; gy /= gl; gz /= gl;

        float previousLength = (float) Math.sqrt(
                previousGravityUp[0] * previousGravityUp[0]
                        + previousGravityUp[1] * previousGravityUp[1]
                        + previousGravityUp[2] * previousGravityUp[2]);
        float alignment = gx * previousGravityUp[0]
                + gy * previousGravityUp[1]
                + gz * previousGravityUp[2];
        float forwardAlignment = fx * previousForward[0]
                + fy * previousForward[1]
                + fz * previousForward[2];
        if (previousLength > 0f && alignment < 0f && forwardAlignment >= 0f) {
            gx = -gx; gy = -gy; gz = -gz;
        }
        previousGravityUp[0] = gx;
        previousGravityUp[1] = gy;
        previousGravityUp[2] = gz;
        previousForward[0] = fx;
        previousForward[1] = fy;
        previousForward[2] = fz;

        // Screen-right when upright: forward x gravity-up.
        float rx = fy * gz - fz * gy;
        float ry = fz * gx - fx * gz;
        float rz = fx * gy - fy * gx;

        float sinRoll = ux * rx + uy * ry + uz * rz;
        float cosRoll = ux * gx + uy * gy + uz * gz;
        float roll = (float) Math.atan2(sinRoll, cosRoll);

        // Snap to the nearest quarter turn so labels only read horizontally or
        // vertically. Text rotates opposite to the device's roll so it stays upright.
        return snapLabelRoll(roll);
    }

    static float snapLabelRoll(float roll) {
        final float quarterTurn = (float) (Math.PI / 2.0);
        float snapped = Math.copySign(
                Math.round(Math.abs(roll) / quarterTurn) * quarterTurn, roll);
        return -snapped;
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (usingRotationVector) {
            if (event.sensor.getType() == Sensor.TYPE_ROTATION_VECTOR) {
                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values);
                updateFromMatrix(rotationMatrix);
            }
        } else {
            if (event.sensor.getType() == Sensor.TYPE_ACCELEROMETER) {
                System.arraycopy(event.values, 0, lastAccel, 0, 3);
                hasAccel = true;
                tryComputeFromAccelMag();
            } else if (event.sensor.getType() == Sensor.TYPE_MAGNETIC_FIELD) {
                System.arraycopy(event.values, 0, lastMag, 0, 3);
                hasMag = true;
                tryComputeFromAccelMag();
            }
        }
    }

    private void tryComputeFromAccelMag() {
        if (!hasAccel || !hasMag) return;
        float[] R = new float[9];
        if (SensorManager.getRotationMatrix(R, null, lastAccel, lastMag)) {
            updateFromMatrix(R);
        }
    }

    static void extractCameraOrientation(float[] matrix, float[] orientation) {
        // Android R is row-major and maps device axes into East/North/Up.
        // The app frame is East (+X), Up (+Y), and South (+Z).
        // The view direction is device -Z; screen up is device +Y.
        orientation[0] = -matrix[2];
        orientation[1] = -matrix[8];
        orientation[2] = matrix[5];
        orientation[3] = matrix[1];
        orientation[4] = matrix[7];
        orientation[5] = -matrix[4];
    }

    static int displayAxisX(int rotation) {
        switch (rotation) {
            case Surface.ROTATION_90: return SensorManager.AXIS_Y;
            case Surface.ROTATION_180: return SensorManager.AXIS_MINUS_X;
            case Surface.ROTATION_270: return SensorManager.AXIS_MINUS_Y;
            default: return SensorManager.AXIS_X;
        }
    }

    static int displayAxisY(int rotation) {
        switch (rotation) {
            case Surface.ROTATION_90: return SensorManager.AXIS_MINUS_X;
            case Surface.ROTATION_180: return SensorManager.AXIS_MINUS_Y;
            case Surface.ROTATION_270: return SensorManager.AXIS_X;
            default: return SensorManager.AXIS_Y;
        }
    }

    static void remapMatrixForDisplay(float[] matrix, int rotation, float[] output) {
        int axisX = displayAxisX(rotation);
        int axisY = displayAxisY(rotation);
        for (int row = 0; row < 3; row++) {
            output[row * 3] = axisValue(matrix, row, axisX);
            output[row * 3 + 1] = axisValue(matrix, row, axisY);
            // These display rotations preserve the screen-normal (+Z) axis.
            output[row * 3 + 2] = matrix[row * 3 + 2];
        }
    }

    private static float axisValue(float[] matrix, int row, int axis) {
        // SensorManager axis constants encode sign in bit 7 and axis in the low bits.
        int column = (axis & 0x7f) - 1;
        return (axis & 0x80) == 0
                ? matrix[row * 3 + column]
                : -matrix[row * 3 + column];
    }

    static void applyMagneticDeclination(float[] orientation, float declinationDegrees) {
        double radians = Math.toRadians(declinationDegrees);
        float cos = (float) Math.cos(radians);
        float sin = (float) Math.sin(radians);
        applyDeclination(orientation, 0, cos, sin);
        applyDeclination(orientation, 3, cos, sin);
    }

    private static void applyDeclination(float[] orientation, int offset,
                                         float cos, float sin) {
        float x = orientation[offset];
        float z = orientation[offset + 2];
        orientation[offset] = cos * x - sin * z;
        orientation[offset + 2] = sin * x + cos * z;
    }

    private void updateFromMatrix(float[] R) {
        float[] newOrientation = new float[6];
        remapMatrixForDisplay(R, display.getRotation(), displayRotationMatrix);
        extractCameraOrientation(displayRotationMatrix, newOrientation);
        applyMagneticDeclination(newOrientation, magneticDeclinationDegrees);

        if (hasData) {
            float[] orientation = smoothedOrientation;
            for (int i = 0; i < newOrientation.length; i++) {
                newOrientation[i] =
                        orientation[i] + (newOrientation[i] - orientation[i]) * LOW_PASS;
            }
        }

        orthogonalize(newOrientation);
        smoothedOrientation = newOrientation;
        hasData         = true;
    }

    private static void orthogonalize(float[] orientation) {
        renormalize(orientation, 0);
        float dot = orientation[0] * orientation[3]
                + orientation[1] * orientation[4]
                + orientation[2] * orientation[5];
        orientation[3] -= dot * orientation[0];
        orientation[4] -= dot * orientation[1];
        orientation[5] -= dot * orientation[2];
        renormalize(orientation, 3);
    }

    private static void renormalize(float[] v, int offset) {
        float l = (float) Math.sqrt(
                v[offset] * v[offset]
                        + v[offset + 1] * v[offset + 1]
                        + v[offset + 2] * v[offset + 2]);
        if (l > 1e-10f) {
            v[offset] /= l;
            v[offset + 1] /= l;
            v[offset + 2] /= l;
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {}
}
