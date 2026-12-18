package com.skyobservatory.engine;

import com.skyobservatory.api.AstroException;
import com.skyobservatory.api.AstroTime;
import com.skyobservatory.api.CameraOrientation;
import com.skyobservatory.api.CelestialObject;
import com.skyobservatory.api.Constellation;
import com.skyobservatory.api.ConstellationCatalog;
import com.skyobservatory.api.EphemerisResult;
import com.skyobservatory.api.HorizontalCoordinate;
import com.skyobservatory.api.ObservableObject;
import com.skyobservatory.api.Observer;
import com.skyobservatory.api.PositionResult;
import com.skyobservatory.api.SkyCoordinate;
import com.skyobservatory.api.SkySnapshot;
import com.skyobservatory.api.ValidationException;
import com.skyobservatory.api.Viewport;
import com.skyobservatory.api.VisibleSkyRegion;
import com.skyobservatory.api.VisibilityState;
import com.skyobservatory.engine.coordinates.CoordinateConverter;
import com.skyobservatory.engine.validation.InputValidator;

import org.junit.Before;
import org.junit.Test;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.*;

public class DefaultAstroEngineTest {

    private static final double DELTA = 1e-9;
    private DefaultAstroEngine engine;
    private Observer observer;
    private AstroTime time;

    @Before
    public void setUp() {
        observer = new Observer(51.5, -0.1, 10.0);
        time = AstroTime.j2000();

        PositionProvider stubProvider = (target, obs, t) ->
                new PositionResult.Builder(180.0, 45.0, target, obs, t)
                        .distanceAu(1.0)
                        .build();

        PositionCalculator posCalc = new PositionCalculator(
                new InputValidator(), new CoordinateConverter(), stubProvider);
        EphemerisCalculator ephCalc = new EphemerisCalculator(new InputValidator(), stubProvider);
        engine = new DefaultAstroEngine(posCalc, ephCalc);
    }

    @Test
    public void calculatePositionReturnsResult() throws AstroException {
        PositionResult result = engine.calculatePosition(
                CelestialObject.sun(), observer, time);
        assertEquals(180.0, result.getAzimuthDegrees(), DELTA);
        assertEquals(45.0, result.getAltitudeDegrees(), DELTA);
    }

    @Test
    public void calculateEphemerisReturnsResult() throws AstroException {
        EphemerisResult result = engine.calculateEphemeris(
                CelestialObject.sun(), observer, time);
        assertTrue(result.hasVisualMagnitude());
    }

    @Test
    public void projectReturnsSkyCoordinate() {
        HorizontalCoordinate h = new HorizontalCoordinate(180.0, 45.0);
        SkyCoordinate c = engine.project(h);
        assertEquals(180.0, c.getAzimuthDegrees(), DELTA);
        assertEquals(45.0, c.getAltitudeDegrees(), DELTA);
    }

    @Test
    public void createSnapshotReturnsPopulatedSnapshot() throws AstroException {
        List<CelestialObject> targets = Arrays.asList(
                CelestialObject.sun(), CelestialObject.moon());
        SkySnapshot snapshot = engine.createSnapshot(targets, observer, time);

        assertEquals(2, snapshot.getObjects().size());
        assertEquals(time, snapshot.getTime());
        assertEquals(observer, snapshot.getObserver());
    }

    @Test
    public void createSnapshotPropagatesStarsAndClassifiesThemAgainstConstellationBoundaries()
            throws Exception {
        List<Constellation> constellations = loadConstellations();
        CelestialObject sirius = CelestialObject.star(
                "HIP 32349", "Sirius", "9Alp CMa",
                101.287481, -16.716116, -546.01, -1223.08, 2000.0, -1.44);

        SkySnapshot snapshot = engine.createSnapshot(
                Collections.singletonList(sirius), constellations, observer, time);

        assertEquals(1, snapshot.getObjectCount());
        assertEquals("CMa",
                snapshot.getObjects().get(0).getConstellationAbbreviation());
        assertEquals(88, snapshot.getConstellations().size());
        assertEquals(5, snapshot.getConstellations().get(0).getLineFigures().size());
    }

    @Test
    public void starEphemerisReturnsCatalogMagnitudeWithoutSolarDiameter() throws AstroException {
        CelestialObject star = CelestialObject.star(
                "HIP 91262", "Vega", "3Alp Lyr",
                279.2347, 38.7837, 201.02, 287.46, 2000.0, 0.03);

        EphemerisResult result = engine.calculateEphemeris(star, observer, time);

        assertEquals(0.03, result.getVisualMagnitude(), 0.0);
        assertFalse(result.hasApparentDiameter());
    }

    @Test
    public void objectsInSnapshotHaveVisibilityAboveHorizon() throws AstroException {
        List<CelestialObject> targets = Arrays.asList(CelestialObject.sun());
        SkySnapshot snapshot = engine.createSnapshot(targets, observer, time);

        for (ObservableObject obj : snapshot.getObjects()) {
            assertEquals(VisibilityState.VISIBLE, obj.getVisibility());
        }
    }

    @Test
    public void objectsBelowHorizonAreMarkedInvisible() throws AstroException {
        PositionProvider belowHorizonProvider = (target, obs, t) ->
                new PositionResult(180.0, -5.0, target, obs, t);
        DefaultAstroEngine belowHorizonEngine = new DefaultAstroEngine(
                new PositionCalculator(
                        new InputValidator(), new CoordinateConverter(), belowHorizonProvider),
                new EphemerisCalculator(new InputValidator(), belowHorizonProvider));

        SkySnapshot snapshot = belowHorizonEngine.createSnapshot(
                Arrays.asList(CelestialObject.sun()), observer, time);

        assertEquals(VisibilityState.BELOW_HORIZON,
                snapshot.getObjects().get(0).getVisibility());
    }

    @Test
    public void calculateVisibleRegionReturnsPartitionedLists() throws AstroException {
        List<CelestialObject> targets = Arrays.asList(CelestialObject.sun());
        SkySnapshot snapshot = engine.createSnapshot(targets, observer, time);
        CameraOrientation orientation = new CameraOrientation(0, 0, 0);
        Viewport viewport = new Viewport(90.0, 60.0, orientation);

        VisibleSkyRegion region = engine.calculateVisibleRegion(snapshot, viewport);
        assertEquals(1, region.getVisibleObjectCount() + region.getHiddenObjects().size());
    }

    @Test(expected = AstroException.class)
    public void calculatePositionThrowsOnInvalidTarget() throws AstroException {
        engine.calculatePosition(null, observer, time);
    }

    @Test(expected = ValidationException.class)
    public void createSnapshotThrowsOnNullTargets() throws AstroException {
        engine.createSnapshot(null, observer, time);
    }

    @Test(expected = ValidationException.class)
    public void createSnapshotThrowsOnEmptyTargets() throws AstroException {
        engine.createSnapshot(Collections.<CelestialObject>emptyList(), observer, time);
    }

    @Test(expected = ValidationException.class)
    public void createSnapshotThrowsOnNullConstellationList() throws AstroException {
        engine.createSnapshot(
                Collections.singletonList(CelestialObject.sun()),
                null,
                observer,
                time);
    }

    @Test(expected = ValidationException.class)
    public void createSnapshotThrowsOnNullConstellationEntry() throws AstroException {
        engine.createSnapshot(
                Collections.singletonList(CelestialObject.sun()),
                Collections.singletonList(null),
                observer,
                time);
    }

    private static List<Constellation> loadConstellations() throws Exception {
        try (InputStream metadata = openApiAsset("constellations.tsv");
             InputStream boundaries = openApiAsset("constellation-boundaries.tsv");
             InputStream lines = openApiAsset("constellation-lines.tsv")) {
            return ConstellationCatalog.load(metadata, boundaries, lines);
        }
    }

    private static InputStream openApiAsset(String name) throws Exception {
        File[] candidates = {
            new File("../api/src/main/assets", name),
            new File("api/src/main/assets", name),
            new File("src/main/assets", name)
        };
        for (File candidate : candidates) {
            if (candidate.isFile()) return new FileInputStream(candidate);
        }
        throw new IllegalStateException("Cannot locate API test asset " + name);
    }
}
