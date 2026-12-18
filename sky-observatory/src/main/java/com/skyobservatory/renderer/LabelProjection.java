/*
 * Copyright 2026 Phuc An <phucan@tutamail.com>
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package com.skyobservatory.renderer;

import com.skyobservatory.math.Matrix4;

/** Projection and coarse visibility checks shared by both label paths. */
final class LabelProjection {

    private static final float MAX_LABEL_CENTER_NDC = 1.5f;

    private LabelProjection() {}

    static void project(Matrix4 vp, float x, float y, float z, float[] clipPosition) {
        float[] matrix = vp.floatArray();
        clipPosition[0] = matrix[0] * x + matrix[4] * y + matrix[8] * z + matrix[12];
        clipPosition[1] = matrix[1] * x + matrix[5] * y + matrix[9] * z + matrix[13];
        clipPosition[2] = matrix[2] * x + matrix[6] * y + matrix[10] * z + matrix[14];
        clipPosition[3] = matrix[3] * x + matrix[7] * y + matrix[11] * z + matrix[15];
    }

    static boolean isBehindCamera(float clipW) {
        return clipW <= 0f;
    }

    static boolean isOutsideCandidateRange(float ndcX, float ndcY) {
        return ndcX < -MAX_LABEL_CENTER_NDC || ndcX > MAX_LABEL_CENTER_NDC
                || ndcY < -MAX_LABEL_CENTER_NDC || ndcY > MAX_LABEL_CENTER_NDC;
    }

    static String visibilityRejection(float clipW, float ndcX, float ndcY) {
        if (isBehindCamera(clipW)) return "BEHIND_CAMERA";
        if (isOutsideCandidateRange(ndcX, ndcY)) return "OUTSIDE_VIEWPORT_GUARD";
        return null;
    }
}
