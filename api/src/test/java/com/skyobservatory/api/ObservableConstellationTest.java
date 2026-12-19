package com.skyobservatory.api;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;

public class ObservableConstellationTest {

    @Test
    public void copiesLineFiguresAndExposesImmutableLists() {
        Constellation definition = createDefinition();
        SkyCoordinate label = coordinate(10.0, 20.0);
        SkyCoordinate first = coordinate(30.0, 40.0);
        SkyCoordinate second = coordinate(50.0, 60.0);
        SkyCoordinate extra = coordinate(70.0, 80.0);
        List<SkyCoordinate> line = new ArrayList<>(Arrays.asList(first, second));
        List<List<SkyCoordinate>> figures = new ArrayList<>();
        figures.add(line);

        ObservableConstellation observable =
                new ObservableConstellation(definition, label, figures);
        line.add(extra);
        figures.clear();

        assertSame(definition, observable.getDefinition());
        assertSame(label, observable.getLabelPosition());
        assertEquals(Collections.singletonList(Arrays.asList(first, second)),
                observable.getLineFigures());
        assertThrows(UnsupportedOperationException.class,
                () -> observable.getLineFigures().add(Collections.emptyList()));
        assertThrows(UnsupportedOperationException.class,
                () -> observable.getLineFigures().get(0).add(extra));
    }

    @Test
    public void rejectsNullRequiredValuesAndInvalidLineFigures() {
        Constellation definition = createDefinition();
        SkyCoordinate coordinate = coordinate(10.0, 20.0);
        List<List<SkyCoordinate>> emptyFigures = Collections.emptyList();

        assertThrows(IllegalArgumentException.class,
                () -> new ObservableConstellation(null, coordinate, emptyFigures));
        assertThrows(IllegalArgumentException.class,
                () -> new ObservableConstellation(definition, null, emptyFigures));
        assertThrows(IllegalArgumentException.class,
                () -> new ObservableConstellation(definition, coordinate, null));
        assertThrows(IllegalArgumentException.class,
                () -> new ObservableConstellation(
                        definition, coordinate, Collections.<List<SkyCoordinate>>singletonList(null)));
        assertThrows(IllegalArgumentException.class,
                () -> new ObservableConstellation(
                        definition, coordinate, Collections.singletonList(
                                Collections.singletonList(coordinate))));
        assertThrows(IllegalArgumentException.class,
                () -> new ObservableConstellation(
                        definition, coordinate, Collections.singletonList(
                                Arrays.asList(coordinate, null))));
    }

    private static Constellation createDefinition() {
        List<EquatorialCoordinates> boundary = Arrays.asList(
                new EquatorialCoordinates(0.0, 0.0),
                new EquatorialCoordinates(1.0, 0.0),
                new EquatorialCoordinates(0.0, 1.0));
        return new Constellation(
                "Ori",
                "Orion",
                "Orionis",
                "Hunter",
                new EquatorialCoordinates(80.0, 0.0),
                Collections.singletonList(boundary),
                Collections.emptyList());
    }

    private static SkyCoordinate coordinate(double azimuth, double altitude) {
        return new SkyCoordinate(
                new HorizontalCoordinate(azimuth, altitude),
                new CartesianCoordinate(0.0, 1.0, 0.0));
    }
}
