package com.skyobservatory.renderer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

public class LabelDiagnosticsTrackerTest {

    @Test
    public void logsFirstStateAndMeaningfulTransitionsOnly() {
        List<String> messages = new ArrayList<>();
        LabelDiagnosticsTracker tracker = new LabelDiagnosticsTracker(messages::add);

        tracker.beginFrame();
        record(tracker, "star:HIP 32349", "DRAW_SUBMITTED", 0.1f, true);
        tracker.endFrame();
        tracker.beginFrame();
        record(tracker, "star:HIP 32349", "DRAW_SUBMITTED", 0.2f, true);
        tracker.endFrame();
        tracker.beginFrame();
        record(tracker, "star:HIP 32349", "DRAW_NOT_SUBMITTED", 0.3f, false);
        tracker.endFrame();

        assertEquals(2, messages.size());
        assertTrue(messages.get(0).contains("id=star:HIP 32349"));
        assertTrue(messages.get(0).contains("drawSubmitted=true"));
        assertTrue(messages.get(1).contains("outcome=DRAW_NOT_SUBMITTED"));
        assertTrue(messages.get(1).contains("clip=(0.3,"));
    }

    @Test
    public void recordsLabelsThatLeaveAndReenterTheSnapshot() {
        List<String> messages = new ArrayList<>();
        LabelDiagnosticsTracker tracker = new LabelDiagnosticsTracker(messages::add);

        tracker.beginFrame();
        record(tracker, "object:naif:599", "DRAW_SUBMITTED", 0.1f, true);
        tracker.endFrame();
        tracker.beginFrame();
        tracker.endFrame();
        tracker.beginFrame();
        record(tracker, "object:naif:599", "DRAW_SUBMITTED", 0.1f, true);
        tracker.endFrame();

        assertEquals(3, messages.size());
        assertTrue(messages.get(1).contains("candidate=false eligible=false"));
        assertTrue(messages.get(1).contains("outcome=NOT_CANDIDATE"));
        assertTrue(messages.get(2).contains("candidate=true eligible=true"));
    }

    private static void record(
            LabelDiagnosticsTracker tracker,
            String id,
            String outcome,
            float clipX,
            boolean drawSubmitted) {
        tracker.record(
                id,
                "star",
                "Sirius",
                true,
                "named and magnitude <= 2.5",
                outcome,
                clipX,
                0.2f,
                0.3f,
                1f,
                clipX,
                0.2f,
                0.3f,
                1080,
                2307,
                true,
                false,
                7,
                true,
                true,
                drawSubmitted,
                drawSubmitted,
                0,
                0);
    }
}
