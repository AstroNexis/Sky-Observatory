/*
 * Copyright 2026 Phuc An <phucan@tutamail.com>
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.skyobservatory.engine;

import com.skyobservatory.api.AstroTime;
import com.skyobservatory.api.EquatorialCoordinates;
import com.skyobservatory.api.HorizontalCoordinate;
import com.skyobservatory.api.Observer;

/** Shared precession and equatorial-to-horizontal transformations. */
public final class AstronomicalFrameTransform {

    private static final double ARCSECONDS_TO_RADIANS = Math.PI / (180.0 * 3600.0);

    private AstronomicalFrameTransform() {}

    /**
     * Returns a row-major 3x3 matrix mapping J2000 equatorial vectors
     * {@code (cos(dec) sin(ra), sin(dec), -cos(dec) cos(ra))} to local
     * {@code (east, up, south)} unit vectors for the supplied observation.
     */
    public static double[] equatorialJ2000ToLocalSkyMatrix(Observer observer, AstroTime time) {
        if (observer == null) {
            throw new IllegalArgumentException("observer must not be null");
        }
        if (time == null) {
            throw new IllegalArgumentException("time must not be null");
        }

        double siderealDegrees = normalizeDegrees(
                greenwichMeanSiderealTimeDegrees(time) + observer.getLongitudeDegrees());
        double latitude = Math.toRadians(observer.getLatitudeDegrees());
        double cosLatitude = Math.cos(latitude);
        double sinLatitude = Math.sin(latitude);
        double[] matrix = new double[9];

        for (int column = 0; column < 3; column++) {
            double x = column == 0 ? 1.0 : 0.0;
            double y = column == 1 ? 1.0 : 0.0;
            double z = column == 2 ? 1.0 : 0.0;
            double ra = Math.atan2(x, -z);
            if (ra < 0.0) {
                ra += 2.0 * Math.PI;
            }
            EquatorialCoordinates j2000 = new EquatorialCoordinates(
                    Math.toDegrees(ra),
                    Math.toDegrees(Math.asin(clamp(y, -1.0, 1.0))));
            EquatorialCoordinates ofDate = precessJ2000ToDate(j2000, time);

            double declination = Math.toRadians(ofDate.getDeclinationDegrees());
            double hourAngle = Math.toRadians(normalizeSignedDegrees(
                    siderealDegrees - ofDate.getRightAscensionDegrees()));
            double cosDeclination = Math.cos(declination);
            double east = -cosDeclination * Math.sin(hourAngle);
            double north = Math.sin(declination) * cosLatitude
                    - cosDeclination * Math.cos(hourAngle) * sinLatitude;
            double up = Math.sin(declination) * sinLatitude
                    + cosDeclination * Math.cos(hourAngle) * cosLatitude;

            matrix[column] = east;
            matrix[3 + column] = up;
            matrix[6 + column] = -north;
        }
        return matrix;
    }

    static EquatorialCoordinates precessJ2000ToDate(
            EquatorialCoordinates coordinates, AstroTime time) {
        double t = (time.getJulianDateTT() - AstroTime.J2000_EPOCH) / 36525.0;
        double t2 = t * t;
        double t3 = t2 * t;
        double zeta = (2306.2181 * t + 0.30188 * t2 + 0.017998 * t3)
                * ARCSECONDS_TO_RADIANS;
        double z = (2306.2181 * t + 1.09468 * t2 + 0.018203 * t3)
                * ARCSECONDS_TO_RADIANS;
        double theta = (2004.3109 * t - 0.42665 * t2 - 0.041833 * t3)
                * ARCSECONDS_TO_RADIANS;

        double ra = Math.toRadians(coordinates.getRightAscensionDegrees());
        double dec = Math.toRadians(coordinates.getDeclinationDegrees());
        double a = Math.cos(dec) * Math.sin(ra + zeta);
        double b = Math.cos(theta) * Math.cos(dec) * Math.cos(ra + zeta)
                - Math.sin(theta) * Math.sin(dec);
        double c = Math.sin(theta) * Math.cos(dec) * Math.cos(ra + zeta)
                + Math.cos(theta) * Math.sin(dec);
        double rightAscension = Math.atan2(a, b) + z;
        rightAscension %= 2.0 * Math.PI;
        if (rightAscension < 0.0) {
            rightAscension += 2.0 * Math.PI;
        }
        return new EquatorialCoordinates(
                Math.toDegrees(rightAscension),
                Math.toDegrees(Math.asin(clamp(c, -1.0, 1.0))));
    }

    static HorizontalCoordinate toHorizontal(
            EquatorialCoordinates equatorial, Observer observer, AstroTime time) {
        double siderealDegrees = normalizeDegrees(
                greenwichMeanSiderealTimeDegrees(time) + observer.getLongitudeDegrees());
        double hourAngle = Math.toRadians(normalizeSignedDegrees(
                siderealDegrees - equatorial.getRightAscensionDegrees()));
        double declination = Math.toRadians(equatorial.getDeclinationDegrees());
        double latitude = Math.toRadians(observer.getLatitudeDegrees());

        double east = -Math.cos(declination) * Math.sin(hourAngle);
        double north = Math.sin(declination) * Math.cos(latitude)
                - Math.cos(declination) * Math.cos(hourAngle) * Math.sin(latitude);
        double up = Math.sin(declination) * Math.sin(latitude)
                + Math.cos(declination) * Math.cos(hourAngle) * Math.cos(latitude);
        double azimuth = Math.toDegrees(Math.atan2(east, north));
        if (azimuth < 0.0) {
            azimuth += 360.0;
        }
        return new HorizontalCoordinate(
                azimuth,
                Math.toDegrees(Math.asin(clamp(up, -1.0, 1.0))));
    }

    private static double greenwichMeanSiderealTimeDegrees(AstroTime time) {
        double jd = time.getJulianDateTT();
        double centuries = (jd - AstroTime.J2000_EPOCH) / 36525.0;
        return 280.46061837
                + 360.98564736629 * (jd - AstroTime.J2000_EPOCH)
                + 0.000387933 * centuries * centuries
                - centuries * centuries * centuries / 38_710_000.0;
    }

    private static double normalizeDegrees(double degrees) {
        double result = degrees % 360.0;
        return result < 0.0 ? result + 360.0 : result;
    }

    private static double normalizeSignedDegrees(double degrees) {
        double result = degrees % 360.0;
        if (result > 180.0) {
            result -= 360.0;
        }
        if (result < -180.0) {
            result += 360.0;
        }
        return result;
    }

    private static double clamp(double value, double min, double max) {
        return Math.min(max, Math.max(min, value));
    }
}
