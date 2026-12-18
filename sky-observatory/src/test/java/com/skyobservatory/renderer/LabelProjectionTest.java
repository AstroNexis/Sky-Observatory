package com.skyobservatory.renderer;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.skyobservatory.camera.SkyCamera;
import org.junit.Test;

public class LabelProjectionTest {

    @Test
    public void visibleForwardPointPassesBothLabelVisibilityChecks() {
        SkyCamera camera = new SkyCamera();
        camera.setAspect(1080f / 2307f);
        float[] clip = new float[4];

        LabelProjection.project(camera.getVpMatrix(), 2f, 1f, -9.5f, clip);

        assertFalse(LabelProjection.isBehindCamera(clip[3]));
        assertFalse(LabelProjection.isOutsideCandidateRange(
                clip[0] / clip[3], clip[1] / clip[3]));
    }

    @Test
    public void pointBehindCameraIsRejected() {
        SkyCamera camera = new SkyCamera();
        float[] clip = new float[4];

        LabelProjection.project(camera.getVpMatrix(), 0f, 0f, 9.5f, clip);

        assertTrue(LabelProjection.isBehindCamera(clip[3]));
    }

    @Test
    public void offscreenCenterIsRejectedButViewportEdgeIsAccepted() {
        assertTrue(LabelProjection.isOutsideCandidateRange(1.51f, 0f));
        assertFalse(LabelProjection.isOutsideCandidateRange(1f, -1f));
    }

    @Test
    public void overlappingLabelsRemainEligibleForSubmission() {
        assertNull(LabelProjection.visibilityRejection(1f, 0.2f, 0.1f));
        assertNull(LabelProjection.visibilityRejection(1f, 0.205f, 0.105f));
    }
}
