package com.skyobservatory.api;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class StarCatalogTest {

    @Test
    public void loadsNakedEyeHygSubsetAndRepresentativeAstrometry() throws Exception {
        List<CelestialObject> stars;
        try (InputStream input = openAsset("bright-stars.tsv")) {
            stars = StarCatalog.load(input);
        }

        assertEquals(8870, stars.size());
        CelestialObject sirius = findById(stars, "HIP 32349");
        assertNotNull(sirius);
        assertEquals("Sirius", sirius.getName());
        assertEquals(101.2872, sirius.getCatalogCoordinates().getRightAscensionDegrees(), 1e-4);
        assertEquals(-16.7161, sirius.getCatalogCoordinates().getDeclinationDegrees(), 1e-4);
        assertEquals(-1.44, sirius.getVisualMagnitude(), 0.001);
        assertEquals(-546.01, sirius.getProperMotionRaMasPerYear(), 0.01);
        assertEquals(-1223.08, sirius.getProperMotionDecMasPerYear(), 0.01);
        assertFalse(sirius.hasNaifId());
        assertTrue(sirius.isStar());
    }

    @Test
    public void starIdentityIsNotConfusedWithNaifIdentity() {
        CelestialObject first = CelestialObject.star(
                "HIP 1", "Star A", null, 1, 1, 0.0, 0.0, 2000, 5);
        CelestialObject same = CelestialObject.star(
                "HIP 1", "Another label", null, 2, 2, 0.0, 0.0, 2000, 5);
        CelestialObject second = CelestialObject.star(
                "HIP 2", "Star B", null, 1, 1, 0.0, 0.0, 2000, 5);

        assertEquals(first, same);
        assertEquals(first.hashCode(), same.hashCode());
        assertFalse(first.equals(second));
        assertNull(CelestialObject.fromNaifId(0));
    }

    @Test
    public void blankNamesAndProperMotionsRemainExplicitlyUnknown() throws Exception {
        List<CelestialObject> stars = StarCatalog.load(input(
                "hip\tname\tdesignation\tra\tdec\tpmra\tpmdec\tmag\n"
                        + "1\t\t\t0\t0\t\t\t5\n"));

        assertEquals(1, stars.size());
        assertEquals("HIP 1", stars.get(0).getName());
        assertNull(stars.get(0).getProperMotionRaMasPerYear());
        assertNull(stars.get(0).getProperMotionDecMasPerYear());
        assertEquals(2000.0, stars.get(0).getReferenceEpochYear(), 0.0);
    }

    @Test
    public void rejectsMalformedAndDuplicateCatalogRecords() {
        assertThrows(IllegalArgumentException.class, () -> StarCatalog.load(null));
        assertThrows(IOException.class, () -> StarCatalog.load(input("")));
        assertThrows(IOException.class, () -> StarCatalog.load(input(
                "wrong\theader\n1\tStar\tA\t0\t0\t0\t0\t1\n")));
        assertThrows(IOException.class, () -> StarCatalog.load(input(
                "hip\tname\tdesignation\tra\tdec\tpmra\tpmdec\tmag\n")));
        assertThrows(IOException.class, () -> StarCatalog.load(input(
                "hip\tname\tdesignation\tra\tdec\tpmra\tpmdec\tmag\n"
                        + "1\tStar\tA\t0\t0\t0\n")));
        assertThrows(IOException.class, () -> StarCatalog.load(input(
                "hip\tname\tdesignation\tra\tdec\tpmra\tpmdec\tmag\n"
                        + "1\tStar\tA\t0\t0\t0\t0\t1\n"
                        + "1\tStar\tA\t0\t0\t0\t0\t1\n")));
        assertThrows(IOException.class, () -> StarCatalog.load(input(
                "hip\tname\tdesignation\tra\tdec\tpmra\tpmdec\tmag\n"
                        + "1\tStar\tA\tNaN\t0\t0\t0\t1\n")));
    }

    private static CelestialObject findById(List<CelestialObject> stars, String id) {
        for (CelestialObject star : stars) {
            if (id.equals(star.getCatalogIdentifier())) return star;
        }
        return null;
    }

    private static InputStream openAsset(String name) throws Exception {
        File[] candidates = {
            new File("src/main/assets", name),
            new File("api/src/main/assets", name)
        };
        for (File candidate : candidates) {
            if (candidate.isFile()) return new FileInputStream(candidate);
        }
        throw new IllegalStateException("Cannot locate test catalog asset " + name);
    }

    private static InputStream input(String value) {
        return new ByteArrayInputStream(value.getBytes(StandardCharsets.UTF_8));
    }
}
