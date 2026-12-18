package com.skyobservatory.engine;

import com.skyobservatory.api.AstroTime;
import com.skyobservatory.api.CelestialObject;
import com.skyobservatory.api.EquatorialCoordinates;
import com.skyobservatory.api.Observer;
import com.skyobservatory.api.PositionResult;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

public class StarPositionCalculatorTest {

    private static final double J2000_GMST_DEGREES = 280.46061837;

    @Test
    public void starOnLocalMeridianProjectsToZenith() {
        StarPositionCalculator calculator = new StarPositionCalculator();
        CelestialObject star = star(
                "ZENITH", J2000_GMST_DEGREES, 0.0, 0.0, 0.0, 2000.0);

        PositionResult result = calculator.calculate(
                star, new Observer(0.0, 0.0, 0.0), AstroTime.j2000());

        assertEquals(90.0, result.getAltitudeDegrees(), 1e-8);
    }

    @Test
    public void risingEquatorialStarAppearsDueEastAtTheHorizon() {
        StarPositionCalculator calculator = new StarPositionCalculator();
        CelestialObject star = star(
                "EAST", J2000_GMST_DEGREES + 90.0, 0.0, 0.0, 0.0, 2000.0);

        PositionResult result = calculator.calculate(
                star, new Observer(0.0, 0.0, 0.0), AstroTime.j2000());

        assertEquals(90.0, result.getAzimuthDegrees(), 1e-8);
        assertEquals(0.0, result.getAltitudeDegrees(), 1e-8);
    }

    @Test
    public void properMotionIsAppliedBeforePrecessionAndHorizontalProjection() {
        StarPositionCalculator calculator = new StarPositionCalculator();
        CelestialObject star = star("PM", 0.0, 0.0, 0.0, 1000.0, 2000.0);

        EquatorialCoordinates atEpoch = calculator.catalogCoordinatesAtEpoch(
                star, AstroTime.j2000());
        EquatorialCoordinates oneYearLater = calculator.catalogCoordinatesAtEpoch(
                star, new AstroTime(AstroTime.J2000_EPOCH + 365.25));

        assertEquals(0.0, atEpoch.getDeclinationDegrees(), 1e-12);
        assertEquals(1.0 / 3600.0, oneYearLater.getDeclinationDegrees(), 1e-8);
    }

    @Test
    public void precessionChangesTheMeanEquatorOfDateCoordinates() {
        StarPositionCalculator calculator = new StarPositionCalculator();
        CelestialObject star = star("PRECESS", 0.0, 0.0, 0.0, 0.0, 2000.0);

        double raAtJ2000 = calculator.calculate(
                star, new Observer(0, 0, 0), AstroTime.j2000())
                .getEquatorial().getRightAscensionDegrees();
        double raAt2100 = calculator.calculate(
                star, new Observer(0, 0, 0),
                new AstroTime(AstroTime.J2000_EPOCH + 36525.0))
                .getEquatorial().getRightAscensionDegrees();

        assertNotEquals(raAtJ2000, raAt2100, 1e-4);
    }

    private static CelestialObject star(
            String id, double ra, double dec, double pmRa, double pmDec, double epoch) {
        double normalizedRa = ra % 360.0;
        if (normalizedRa < 0.0) normalizedRa += 360.0;
        return CelestialObject.star(
                id, id, null, normalizedRa, dec, pmRa, pmDec, epoch, 1.0);
    }
}
