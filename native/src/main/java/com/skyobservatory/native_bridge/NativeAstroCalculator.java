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

package com.skyobservatory.native_bridge;

import com.skyobservatory.api.AstroTime;
import com.skyobservatory.api.CelestialObject;
import com.skyobservatory.api.EquatorialCoordinates;
import com.skyobservatory.api.NativeException;
import com.skyobservatory.api.Observer;
import com.skyobservatory.api.PositionResult;

import java.util.Objects;

public class NativeAstroCalculator {

    private static final double ERROR_FLAG = -1.0;

    private final NativeCall nativeCall;

    public NativeAstroCalculator() {
        this(NativeGateway::nativeCalculatePosition);
    }

    NativeAstroCalculator(NativeCall nativeCall) {
        this.nativeCall = Objects.requireNonNull(nativeCall, "nativeCall");
    }

    @FunctionalInterface
    interface NativeCall {
        double[] calculate(
                int naifId,
                double julianDateTT,
                double latitudeDeg,
                double longitudeDeg,
                double altitudeMeters);
    }

    public String getNativeLibraryVersion() {
        return NativeGateway.nativeGetVersion();
    }

    public PositionResult calculatePosition(
            CelestialObject target,
            Observer observer,
            AstroTime time) throws NativeException {

        if (target == null) {
            throw new NativeException("Target must not be null");
        }
        if (!target.hasNaifId()) {
            throw new NativeException("Native calculations only support NAIF solar-system targets");
        }
        if (observer == null) {
            throw new NativeException("Observer must not be null");
        }
        if (time == null) {
            throw new NativeException("Time must not be null");
        }

        double julianDateTT = time.getJulianDateTT();
        double latitudeDeg = observer.getLatitudeDegrees();
        double longitudeDeg = observer.getLongitudeDegrees();
        double altitudeMeters = observer.getAltitudeMeters();
        if (!Double.isFinite(julianDateTT)
                || !Double.isFinite(latitudeDeg)
                || !Double.isFinite(longitudeDeg)
                || !Double.isFinite(altitudeMeters)) {
            throw new NativeException("Native calculation input contains a non-finite value");
        }

        double[] r = nativeCall.calculate(
                target.getNaifId(),
                julianDateTT,
                latitudeDeg,
                longitudeDeg,
                altitudeMeters);

        if (r == null || r.length < 7 || r[6] == ERROR_FLAG
                || !Double.isFinite(r[0]) || !Double.isFinite(r[1])
                || !Double.isFinite(r[4]) || r[4] < 0.0) {
            throw new NativeException(
                    "Native calculation failed for " + target.getName());
        }

        double azimuth     = normalizeAzimuth(r[0]);
        double altitude    = clampAltitude(r[1]);
        double raHours     = r[2];
        double decDeg      = r[3];
        double distanceAu  = r[4];

        PositionResult.Builder builder = new PositionResult.Builder(
                azimuth, altitude, target, observer, time);

        if (Double.isFinite(raHours)
                && raHours >= 0.0 && raHours < 24.0
                && Double.isFinite(decDeg)
                && decDeg >= -90.0 && decDeg <= 90.0) {
            builder.equatorial(new EquatorialCoordinates(raHours * 15.0, decDeg));
        }

        if (distanceAu > 0.0) {
            builder.distanceAu(distanceAu);
        }

        return builder.build();
    }

    private static double normalizeAzimuth(double degrees) {
        double normalized = degrees % 360.0;
        if (normalized < 0.0) {
            normalized += 360.0;
        }
        return normalized == 0.0 || normalized >= 360.0 ? 0.0 : normalized;
    }

    private static double clampAltitude(double degrees) {
        return Math.max(-90.0, Math.min(90.0, degrees));
    }
}
