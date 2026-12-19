package com.skyobservatory.api;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class ConstellationCatalogTest {

    @Test
    public void loadsAllIauConstellationsAndSeparateLineFigures() throws Exception {
        List<Constellation> constellations = loadCatalog();

        assertEquals(ConstellationCatalog.IAU_CONSTELLATION_COUNT, constellations.size());
        Set<String> abbreviations = new HashSet<>();
        for (Constellation constellation : constellations) {
            assertTrue(abbreviations.add(constellation.getAbbreviation()));
            assertTrue(constellation.getBoundaryPolygons().size() > 0);
            assertTrue(constellation.getLineFigures().size() > 0);
        }
        assertTrue(abbreviations.contains("Ser"));
        assertEquals("Lyr", ConstellationCatalog.identify(
                constellations, 279.2347, 38.7837).getAbbreviation());
        assertEquals("CMa", ConstellationCatalog.identify(
                constellations, 101.2872, -16.7161).getAbbreviation());
        assertNull(ConstellationCatalog.identify(Collections.emptyList(), 0.0, 0.0));
        assertThrows(UnsupportedOperationException.class,
                () -> constellations.add(constellations.get(0)));
    }

    @Test
    public void constellationBoundaryContainsAnUnwrappedRaPosition() throws Exception {
        List<Constellation> constellations = loadCatalog();
        Constellation andromeda = null;
        for (Constellation constellation : constellations) {
            if ("And".equals(constellation.getAbbreviation())) {
                andromeda = constellation;
                break;
            }
        }
        assertNotNull(andromeda);
        assertTrue(andromeda.contains(0.7, 41.3));
        assertEquals("Andromedae", andromeda.getGenitive());
    }

    @Test
    public void rejectsMalformedConstellationCatalogInputs() {
        assertThrows(IllegalArgumentException.class,
                () -> ConstellationCatalog.load(null, input("header\n"), input("header\n")));
        assertThrows(IOException.class,
                () -> ConstellationCatalog.load(input(""), input("header\n"), input("header\n")));
        assertThrows(IllegalArgumentException.class,
                () -> ConstellationCatalog.identify(null, 0.0, 0.0));
        assertThrows(IOException.class, () -> ConstellationCatalog.load(
                input("header\nLyr\tLyra\tLyrae\tLyre\t279\t38\n"
                        + "Lyr\tLyra\tLyrae\tLyre\t279\t38\n"),
                input("header\n"),
                input("header\n")));
        assertThrows(IOException.class, () -> ConstellationCatalog.load(
                input("header\nLyr\tLyra\tLyrae\tLyre\tnot-a-number\t38\n"),
                input("header\n"),
                input("header\n")));
        assertThrows(IOException.class, () -> ConstellationCatalog.load(
                metadata(),
                input("header\nUnknown\t0,0;1,0;0,1\n"),
                input("header\n")));
        assertThrows(IOException.class, () -> ConstellationCatalog.load(
                metadata(),
                input("header\nLyr\t0,0;1,0\n"),
                input("header\n")));
        assertThrows(IOException.class, () -> ConstellationCatalog.load(
                metadata(),
                input("header\nLyr\t0,0;1,0;0,1\n"),
                input("header\nLyr\t0,0\n")));
    }

    private static List<Constellation> loadCatalog() throws Exception {
        try (InputStream metadata = openAsset("constellations.tsv");
             InputStream boundaries = openAsset("constellation-boundaries.tsv");
             InputStream lines = openAsset("constellation-lines.tsv")) {
            return ConstellationCatalog.load(metadata, boundaries, lines);
        }
    }

    private static InputStream input(String value) {
        return new ByteArrayInputStream(value.getBytes(StandardCharsets.UTF_8));
    }

    private static InputStream metadata() {
        return input("header\nLyr\tLyra\tLyrae\tLyre\t279\t38\n");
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
}
