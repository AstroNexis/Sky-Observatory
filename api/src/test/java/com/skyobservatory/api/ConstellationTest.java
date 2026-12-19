package com.skyobservatory.api;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

public class ConstellationTest {

    @Test
    public void containsAcrossRaZeroAndIncludesPolygonEdges() {
        Constellation constellation = create(
                Arrays.asList(
                        new EquatorialCoordinates(350.0, -5.0),
                        new EquatorialCoordinates(10.0, -5.0),
                        new EquatorialCoordinates(10.0, 5.0),
                        new EquatorialCoordinates(350.0, 5.0)),
                2);

        assertTrue(constellation.contains(359.0, 0.0));
        assertTrue(constellation.contains(1.0, 0.0));
        assertTrue(constellation.contains(350.0, 0.0));
        assertFalse(constellation.contains(180.0, 0.0));
        assertFalse(constellation.contains(0.0, 6.0));
    }

    @Test
    public void closesWrappedBoundaryPolygonsTowardTheirNearestPole() {
        Constellation north = create(
                Arrays.asList(
                        new EquatorialCoordinates(0.0, 80.0),
                        new EquatorialCoordinates(120.0, 80.0),
                        new EquatorialCoordinates(240.0, 80.0)),
                2);
        Constellation south = create(
                Arrays.asList(
                        new EquatorialCoordinates(0.0, -80.0),
                        new EquatorialCoordinates(120.0, -80.0),
                        new EquatorialCoordinates(240.0, -80.0)),
                2);

        assertTrue(north.contains(0.0, 80.0));
        assertTrue(south.contains(0.0, -80.0));
    }

    @Test
    public void rejectsInvalidCoordinatesAndIncompleteGeometry() {
        Constellation valid = create(
                Arrays.asList(
                        new EquatorialCoordinates(0.0, 0.0),
                        new EquatorialCoordinates(1.0, 0.0),
                        new EquatorialCoordinates(0.0, 1.0)),
                2);

        assertThrows(IllegalArgumentException.class, () -> valid.contains(Double.NaN, 0.0));
        assertThrows(IllegalArgumentException.class, () -> valid.contains(0.0, 91.0));
        assertThrows(IllegalArgumentException.class, () -> create(
                Collections.singletonList(new EquatorialCoordinates(0.0, 0.0)), 2));
        assertThrows(IllegalArgumentException.class, () -> create(
                Arrays.asList(
                        new EquatorialCoordinates(0.0, 0.0),
                        null,
                        new EquatorialCoordinates(0.0, 1.0)),
                2));
        assertThrows(IllegalArgumentException.class, () -> create(
                Arrays.asList(
                        new EquatorialCoordinates(0.0, 0.0),
                        new EquatorialCoordinates(1.0, 1.0),
                        new EquatorialCoordinates(0.0, 1.0)),
                1));
    }

    @Test
    public void rejectsMissingIdentityAndLabelFields() {
        List<EquatorialCoordinates> boundary = Arrays.asList(
                new EquatorialCoordinates(0.0, 0.0),
                new EquatorialCoordinates(1.0, 0.0),
                new EquatorialCoordinates(0.0, 1.0));
        List<List<EquatorialCoordinates>> polygons = Collections.singletonList(boundary);
        List<List<EquatorialCoordinates>> lines = Collections.singletonList(boundary);
        EquatorialCoordinates label = new EquatorialCoordinates(0.0, 0.0);

        assertThrows(IllegalArgumentException.class, () -> new Constellation(
                null, "Lyra", "Lyrae", "Lyre", label, polygons, lines));
        assertThrows(IllegalArgumentException.class, () -> new Constellation(
                "Lyr", "", "Lyrae", "Lyre", label, polygons, lines));
        assertThrows(IllegalArgumentException.class, () -> new Constellation(
                "Lyr", "Lyra", "", "Lyre", label, polygons, lines));
        assertThrows(IllegalArgumentException.class, () -> new Constellation(
                "Lyr", "Lyra", "Lyrae", "", label, polygons, lines));
        assertThrows(IllegalArgumentException.class, () -> new Constellation(
                "Lyr", "Lyra", "Lyrae", "Lyre", null, polygons, lines));
        assertThrows(IllegalArgumentException.class, () -> new Constellation(
                "Lyr", "Lyra", "Lyrae", "Lyre", label, null, lines));
        assertThrows(IllegalArgumentException.class, () -> new Constellation(
                "Lyr", "Lyra", "Lyrae", "Lyre", label, polygons, null));
    }

    @Test
    public void rejectsIncompleteAndInvalidGeometryAndExposesImmutableIdentity() {
        EquatorialCoordinates label = new EquatorialCoordinates(279.0, 38.0);
        List<EquatorialCoordinates> boundary = Arrays.asList(
                new EquatorialCoordinates(278.0, 37.0),
                new EquatorialCoordinates(280.0, 37.0),
                new EquatorialCoordinates(279.0, 39.0));
        List<List<EquatorialCoordinates>> polygons = Collections.singletonList(boundary);

        assertThrows(IllegalArgumentException.class, () -> new Constellation(
                "Lyr", "Lyra", "Lyrae", "Lyre", label, polygons,
                Collections.singletonList(Collections.singletonList(new EquatorialCoordinates(279.0, 38.0)))));
        assertThrows(IllegalArgumentException.class, () -> new Constellation(
                "Lyr", "Lyra", "Lyrae", "Lyre", label,
                Collections.singletonList(Arrays.asList(
                        new EquatorialCoordinates(278.0, 37.0),
                        null,
                        new EquatorialCoordinates(279.0, 39.0))),
                polygons));

        Constellation lyra = new Constellation(
                "Lyr", "Lyra", "Lyrae", "Lyre", label, polygons,
                Collections.singletonList(boundary));
        assertTrue(lyra.getAbbreviation().equals("Lyr"));
        assertTrue(lyra.getLatinName().equals("Lyra"));
        assertTrue(lyra.getGenitive().equals("Lyrae"));
        assertTrue(lyra.getEnglishName().equals("Lyre"));
        assertTrue(lyra.getLabelPosition().equals(label));
        assertThrows(UnsupportedOperationException.class,
                () -> lyra.getBoundaryPolygons().add(polygons.get(0)));
        assertThrows(UnsupportedOperationException.class,
                () -> lyra.getLineFigures().get(0).add(new EquatorialCoordinates(0.0, 0.0)));
    }

    private static Constellation create(List<EquatorialCoordinates> boundary, int lineSize) {
        List<EquatorialCoordinates> line = Arrays.asList(
                new EquatorialCoordinates(0.0, 0.0),
                new EquatorialCoordinates(1.0, 1.0)).subList(0, lineSize);
        return new Constellation(
                "Test", "Test", "Testis", "Test", new EquatorialCoordinates(0.0, 0.0),
                Collections.singletonList(boundary),
                Collections.singletonList(line));
    }
}
