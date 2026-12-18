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
import com.skyobservatory.api.CelestialObject;
import com.skyobservatory.api.EquatorialCoordinates;
import com.skyobservatory.api.HorizontalCoordinate;
import com.skyobservatory.api.Observer;
import com.skyobservatory.api.PositionResult;

/** Proper-motion propagation and mean-equator-of-date conversion for catalog stars. */
final class StarPositionCalculator {

    private static final double MAS_TO_RADIANS = Math.PI / (180.0 * 3_600_000.0);
    private static final double JULIAN_YEAR_DAYS = 365.25;

    PositionResult calculate(CelestialObject star, Observer observer, AstroTime time) {
        EquatorialCoordinates j2000 = catalogCoordinatesAtEpoch(star, time);
        EquatorialCoordinates ofDate =
                AstronomicalFrameTransform.precessJ2000ToDate(j2000, time);
        HorizontalCoordinate horizontal =
                AstronomicalFrameTransform.toHorizontal(ofDate, observer, time);
        return new PositionResult.Builder(
                normalizeAzimuth(horizontal.getAzimuthDegrees()),
                Math.max(-90.0, Math.min(90.0, horizontal.getAltitudeDegrees())),
                star, observer, time)
                .equatorial(ofDate)
                .build();
    }

    EquatorialCoordinates catalogCoordinatesAtEpoch(CelestialObject star, AstroTime time) {
        if (star == null || !star.isStar()) {
            throw new IllegalArgumentException("target must be a catalog star");
        }
        EquatorialCoordinates catalog = star.getCatalogCoordinates();
        double deltaYears = (time.getJulianDateTT() - AstroTime.J2000_EPOCH)
                / JULIAN_YEAR_DAYS + (2000.0 - star.getReferenceEpochYear());
        double pmRa = star.getProperMotionRaMasPerYear() == null
                ? 0.0 : star.getProperMotionRaMasPerYear();
        double pmDec = star.getProperMotionDecMasPerYear() == null
                ? 0.0 : star.getProperMotionDecMasPerYear();
        return propagate(catalog, pmRa, pmDec, deltaYears);
    }

    HorizontalCoordinate horizontalAt(
            EquatorialCoordinates coordinates,
            double referenceEpochYear,
            Observer observer,
            AstroTime time) {
        double deltaYears = (time.getJulianDateTT() - AstroTime.J2000_EPOCH)
                / JULIAN_YEAR_DAYS + (2000.0 - referenceEpochYear);
        EquatorialCoordinates propagated = propagate(coordinates, 0.0, 0.0, deltaYears);
        return AstronomicalFrameTransform.toHorizontal(
                AstronomicalFrameTransform.precessJ2000ToDate(propagated, time),
                observer, time);
    }

    private static EquatorialCoordinates propagate(
            EquatorialCoordinates coordinates,
            double pmRaMasPerYear,
            double pmDecMasPerYear,
            double deltaYears) {
        double ra = Math.toRadians(coordinates.getRightAscensionDegrees());
        double dec = Math.toRadians(coordinates.getDeclinationDegrees());
        double cosDec = Math.cos(dec);
        double x = cosDec * Math.cos(ra);
        double y = cosDec * Math.sin(ra);
        double z = Math.sin(dec);

        double pmRa = pmRaMasPerYear * MAS_TO_RADIANS * deltaYears;
        double pmDec = pmDecMasPerYear * MAS_TO_RADIANS * deltaYears;
        double movedX = x + pmRa * -Math.sin(ra) + pmDec * -Math.cos(ra) * Math.sin(dec);
        double movedY = y + pmRa * Math.cos(ra) + pmDec * -Math.sin(ra) * Math.sin(dec);
        double movedZ = z + pmDec * cosDec;
        double norm = Math.sqrt(movedX * movedX + movedY * movedY + movedZ * movedZ);
        movedX /= norm;
        movedY /= norm;
        movedZ /= norm;

        double movedRa = Math.atan2(movedY, movedX);
        if (movedRa < 0.0) movedRa += 2.0 * Math.PI;
        double movedDec = Math.asin(Math.max(-1.0, Math.min(1.0, movedZ)));
        return new EquatorialCoordinates(Math.toDegrees(movedRa), Math.toDegrees(movedDec));
    }

    private static double normalizeAzimuth(double degrees) {
        double result = degrees % 360.0;
        if (result < 0.0) result += 360.0;
        return result >= 360.0 ? 0.0 : result;
    }
}
