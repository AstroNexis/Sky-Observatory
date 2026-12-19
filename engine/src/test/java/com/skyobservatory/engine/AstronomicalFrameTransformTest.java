package com.skyobservatory.engine;

import com.skyobservatory.api.AstroTime;
import com.skyobservatory.api.EquatorialCoordinates;
import com.skyobservatory.api.HorizontalCoordinate;
import com.skyobservatory.api.Observer;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class AstronomicalFrameTransformTest {

    @Test
    public void j2000EquatorialGridTransformsIntoObserverHorizonFrame() {
        AstroTime time = AstroTime.j2000();
        Observer observer = new Observer(45.0, 79.53938163, 0.0);
        double[] matrix = AstronomicalFrameTransform.equatorialJ2000ToLocalSkyMatrix(
                observer, time);

        // At this longitude and epoch the local sidereal angle is zero. RA=0,
        // Dec=0 is therefore due north at 45 degrees altitude, not on the horizon.
        assertVector(matrix, 0.0, 0.0, -1.0,
                0.0, Math.sqrt(0.5), Math.sqrt(0.5));
    }

    @Test
    public void matrixMatchesStarCoordinateProjectionAcrossDatesAndObservers() {
        AstroTime time = new AstroTime(2461380.0);
        Observer observer = new Observer(21.03, 105.85, 15.0);
        double[] matrix = AstronomicalFrameTransform.equatorialJ2000ToLocalSkyMatrix(
                observer, time);
        double[][] coordinates = {
            {101.287155, -16.716116},
            {279.234735, 38.783689},
            {37.954561, 89.264109}
        };
        StarPositionCalculator calculator = new StarPositionCalculator();

        for (double[] coordinate : coordinates) {
            double ra = Math.toRadians(coordinate[0]);
            double dec = Math.toRadians(coordinate[1]);
            double x = Math.cos(dec) * Math.sin(ra);
            double y = Math.sin(dec);
            double z = -Math.cos(dec) * Math.cos(ra);
            HorizontalCoordinate expected = calculator.horizontalAt(
                    new EquatorialCoordinates(coordinate[0], coordinate[1]),
                    2000.0, observer, time);

            double altitude = Math.toRadians(expected.getAltitudeDegrees());
            double azimuth = Math.toRadians(expected.getAzimuthDegrees());
            assertVector(matrix, x, y, z,
                    Math.cos(altitude) * Math.sin(azimuth),
                    Math.sin(altitude),
                    -Math.cos(altitude) * Math.cos(azimuth));
        }
    }

    @Test
    public void matrixRequiresObserverAndTime() {
        assertThrows(IllegalArgumentException.class,
                () -> AstronomicalFrameTransform.equatorialJ2000ToLocalSkyMatrix(
                        null, AstroTime.j2000()));
        assertThrows(IllegalArgumentException.class,
                () -> AstronomicalFrameTransform.equatorialJ2000ToLocalSkyMatrix(
                        new Observer(0.0, 0.0, 0.0), null));
    }

    @Test
    public void precessionNormalizesRightAscensionForPreJ2000Dates() {
        EquatorialCoordinates precessed = AstronomicalFrameTransform.precessJ2000ToDate(
                new EquatorialCoordinates(0.0, 0.0),
                new AstroTime(AstroTime.J2000_EPOCH - 36525.0));

        assertTrue(precessed.getRightAscensionDegrees() > 350.0);
        assertTrue(precessed.getRightAscensionDegrees() < 360.0);
    }

    @Test
    public void toHorizontalProjectsCardinalDirectionsAndNormalizesAzimuth() {
        Observer observer = new Observer(0.0, 0.0, 0.0);
        AstroTime time = AstroTime.j2000();

        HorizontalCoordinate east = AstronomicalFrameTransform.toHorizontal(
                new EquatorialCoordinates(10.46061837, 0.0), observer, time);
        assertEquals(0.0, east.getAltitudeDegrees(), 1e-10);
        assertEquals(90.0, east.getAzimuthDegrees(), 1e-10);

        HorizontalCoordinate zenith = AstronomicalFrameTransform.toHorizontal(
                new EquatorialCoordinates(280.46061837, 90.0),
                new Observer(90.0, 0.0, 0.0), time);
        assertEquals(90.0, zenith.getAltitudeDegrees(), 1e-10);
    }

    private static void assertVector(
            double[] matrix, double x, double y, double z,
            double expectedEast, double expectedUp, double expectedSouth) {
        assertEquals(expectedEast,
                matrix[0] * x + matrix[1] * y + matrix[2] * z, 1e-10);
        assertEquals(expectedUp,
                matrix[3] * x + matrix[4] * y + matrix[5] * z, 1e-10);
        assertEquals(expectedSouth,
                matrix[6] * x + matrix[7] * y + matrix[8] * z, 1e-10);
    }
}
