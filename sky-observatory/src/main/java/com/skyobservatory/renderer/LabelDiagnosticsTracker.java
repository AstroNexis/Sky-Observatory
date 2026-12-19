/*
 * Copyright 2026 Phuc An <phucan@tutamail.com>
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package com.skyobservatory.renderer;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Emits one diagnostic for each label outcome transition, rather than every frame. */
final class LabelDiagnosticsTracker {

    interface LogSink {
        void log(String message);
    }

    private static final class State {
        final String kind;
        final String name;
        final boolean candidate;
        final boolean eligible;
        final String eligibility;
        final String outcome;
        final float clipX;
        final float clipY;
        final float clipZ;
        final float clipW;
        final float ndcX;
        final float ndcY;
        final float ndcZ;
        final int viewportWidth;
        final int viewportHeight;
        final boolean blendEnabled;
        final boolean depthTestEnabled;
        final int programId;
        final boolean textureAvailable;
        final boolean meshAvailable;
        final boolean drawSubmitted;
        final boolean drawSubmissionSuccessful;
        final int glErrorBeforeDraw;
        final int glErrorAfterDraw;
        int lastSeenFrame;

        State(
                String kind,
                String name,
                boolean candidate,
                boolean eligible,
                String eligibility,
                String outcome,
                float clipX,
                float clipY,
                float clipZ,
                float clipW,
                float ndcX,
                float ndcY,
                float ndcZ,
                int viewportWidth,
                int viewportHeight,
                boolean blendEnabled,
                boolean depthTestEnabled,
                int programId,
                boolean textureAvailable,
                boolean meshAvailable,
                boolean drawSubmitted,
                boolean drawSubmissionSuccessful,
                int glErrorBeforeDraw,
                int glErrorAfterDraw) {
            this.kind = kind;
            this.name = name;
            this.candidate = candidate;
            this.eligible = eligible;
            this.eligibility = eligibility;
            this.outcome = outcome;
            this.clipX = clipX;
            this.clipY = clipY;
            this.clipZ = clipZ;
            this.clipW = clipW;
            this.ndcX = ndcX;
            this.ndcY = ndcY;
            this.ndcZ = ndcZ;
            this.viewportWidth = viewportWidth;
            this.viewportHeight = viewportHeight;
            this.blendEnabled = blendEnabled;
            this.depthTestEnabled = depthTestEnabled;
            this.programId = programId;
            this.textureAvailable = textureAvailable;
            this.meshAvailable = meshAvailable;
            this.drawSubmitted = drawSubmitted;
            this.drawSubmissionSuccessful = drawSubmissionSuccessful;
            this.glErrorBeforeDraw = glErrorBeforeDraw;
            this.glErrorAfterDraw = glErrorAfterDraw;
        }

        boolean sameOutcome(State other) {
            return kind.equals(other.kind)
                    && name.equals(other.name)
                    && candidate == other.candidate
                    && eligible == other.eligible
                    && eligibility.equals(other.eligibility)
                    && outcome.equals(other.outcome)
                    && viewportWidth == other.viewportWidth
                    && viewportHeight == other.viewportHeight
                    && blendEnabled == other.blendEnabled
                    && depthTestEnabled == other.depthTestEnabled
                    && programId == other.programId
                    && textureAvailable == other.textureAvailable
                    && meshAvailable == other.meshAvailable
                    && drawSubmitted == other.drawSubmitted
                    && drawSubmissionSuccessful == other.drawSubmissionSuccessful
                    && glErrorBeforeDraw == other.glErrorBeforeDraw
                    && glErrorAfterDraw == other.glErrorAfterDraw;
        }

        String format(String id, int frame) {
            return String.format(
                    Locale.US,
                    "label frame=%d id=%s kind=%s name=\"%s\" candidate=%s eligible=%s"
                            + " eligibility=\"%s\" outcome=%s clip=(%s,%s,%s,%s)"
                            + " ndc=(%s,%s,%s) viewport=%dx%d blend=%s depthTest=%s program=%d"
                            + " textureAvailable=%s meshAvailable=%s drawSubmitted=%s"
                            + " drawSubmissionSuccessful=%s glBefore=0x%s glAfter=0x%s",
                    frame,
                    id,
                    kind,
                    name,
                    candidate,
                    eligible,
                    eligibility,
                    outcome,
                    Float.toString(clipX),
                    Float.toString(clipY),
                    Float.toString(clipZ),
                    Float.toString(clipW),
                    Float.toString(ndcX),
                    Float.toString(ndcY),
                    Float.toString(ndcZ),
                    viewportWidth,
                    viewportHeight,
                    blendEnabled,
                    depthTestEnabled,
                    programId,
                    textureAvailable,
                    meshAvailable,
                    drawSubmitted,
                    drawSubmissionSuccessful,
                    Integer.toHexString(glErrorBeforeDraw),
                    Integer.toHexString(glErrorAfterDraw));
        }
    }

    private final LogSink logSink;
    private final Map<String, State> previousStates = new HashMap<>();
    private final Set<String> seenThisFrame = new HashSet<>();
    private int frame;

    LabelDiagnosticsTracker(LogSink logSink) {
        this.logSink = logSink;
    }

    void beginFrame() {
        frame++;
        seenThisFrame.clear();
    }

    void record(
            String id,
            String kind,
            String name,
            boolean eligible,
            String eligibility,
            String outcome,
            float clipX,
            float clipY,
            float clipZ,
            float clipW,
            float ndcX,
            float ndcY,
            float ndcZ,
            int viewportWidth,
            int viewportHeight,
            boolean blendEnabled,
            boolean depthTestEnabled,
            int programId,
            boolean textureAvailable,
            boolean meshAvailable,
            boolean drawSubmitted,
            boolean drawSubmissionSuccessful,
            int glErrorBeforeDraw,
            int glErrorAfterDraw) {
        State next = new State(
                kind,
                name,
                true,
                eligible,
                eligibility,
                outcome,
                clipX,
                clipY,
                clipZ,
                clipW,
                ndcX,
                ndcY,
                ndcZ,
                viewportWidth,
                viewportHeight,
                blendEnabled,
                depthTestEnabled,
                programId,
                textureAvailable,
                meshAvailable,
                drawSubmitted,
                drawSubmissionSuccessful,
                glErrorBeforeDraw,
                glErrorAfterDraw);
        State previous = previousStates.put(id, next);
        next.lastSeenFrame = frame;
        seenThisFrame.add(id);
        if (previous == null || !previous.sameOutcome(next)) {
            logSink.log(next.format(id, frame));
        }
    }

    void endFrame() {
        for (Map.Entry<String, State> entry : previousStates.entrySet()) {
            State previous = entry.getValue();
            if (previous.lastSeenFrame != frame - 1 || seenThisFrame.contains(entry.getKey())) {
                continue;
            }
            if ("NOT_CANDIDATE".equals(previous.outcome)) {
                previous.lastSeenFrame = frame;
                continue;
            }
            State missing = new State(
                    previous.kind,
                    previous.name,
                    false,
                    false,
                    "not present in current snapshot",
                    "NOT_CANDIDATE",
                    previous.clipX,
                    previous.clipY,
                    previous.clipZ,
                    previous.clipW,
                    previous.ndcX,
                    previous.ndcY,
                    previous.ndcZ,
                    previous.viewportWidth,
                    previous.viewportHeight,
                    previous.blendEnabled,
                    previous.depthTestEnabled,
                    previous.programId,
                    previous.textureAvailable,
                    previous.meshAvailable,
                    false,
                    false,
                    0,
                    0);
            missing.lastSeenFrame = frame;
            entry.setValue(missing);
            logSink.log(missing.format(entry.getKey(), frame));
        }
    }

}
