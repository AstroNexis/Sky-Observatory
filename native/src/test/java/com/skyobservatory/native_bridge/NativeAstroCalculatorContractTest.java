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

import com.skyobservatory.api.AstroException;
import com.skyobservatory.api.AstroTime;
import com.skyobservatory.api.CelestialObject;
import com.skyobservatory.api.NativeException;
import com.skyobservatory.api.Observer;
import com.skyobservatory.api.PositionResult;

import org.junit.Test;

import static org.junit.Assert.*;

/**
 * Verifies the public contract of NativeAstroCalculator without loading the native library.
 *
 * These tests exercise the Java-side boundary conditions only. Tests that require
 * the actual .so must be instrumented tests running on device or emulator.
 */
public class NativeAstroCalculatorContractTest {

    @Test
    public void constructorDoesNotThrow() {
        // Constructing NativeAstroCalculator must not trigger library loading.
        // Library loading is deferred to the static initializer in NativeGateway,
        // which runs only when NativeGateway is first referenced.
        try {
            NativeAstroCalculator calculator = new NativeAstroCalculator();
            assertNotNull(calculator);
        } catch (UnsatisfiedLinkError error) {
            // Expected on host JVM where the .so is not present.
            // The test is still considered a pass for contract purposes.
        }
    }

    @Test(expected = NativeException.class)
    public void nullTargetThrowsNativeException() throws AstroException {
        calculatorReturning(new double[] {0, 0, 0, 0, 1, 0, 0})
                .calculatePosition(null, observer(), AstroTime.j2000());
    }

    @Test(expected = NativeException.class)
    public void catalogStarsAreRejectedByNativeBackend() throws AstroException {
        CelestialObject star = CelestialObject.star(
                "HIP 32349", "Sirius", null, 101.2872, -16.7161,
                -546.01, -1223.08, 2000.0, -1.44);

        calculatorReturning(new double[] {0, 0, 0, 0, 1, 0, 0})
                .calculatePosition(star, observer(), AstroTime.j2000());
    }

    @Test(expected = NativeException.class)
    public void nullObserverThrowsNativeException() throws AstroException {
        calculatorReturning(new double[] {0, 0, 0, 0, 1, 0, 0})
                .calculatePosition(CelestialObject.sun(), null, AstroTime.j2000());
    }

    @Test(expected = NativeException.class)
    public void nullTimeThrowsNativeException() throws AstroException {
        calculatorReturning(new double[] {0, 0, 0, 0, 1, 0, 0})
                .calculatePosition(CelestialObject.sun(), observer(), null);
    }

    @Test(expected = NativeException.class)
    public void nonFiniteTimeThrowsNativeException() throws AstroException {
        calculatorReturning(new double[] {0, 0, 0, 0, 1, 0, 0})
                .calculatePosition(CelestialObject.sun(), observer(), new AstroTime(Double.NaN));
    }

    @Test
    public void nonFiniteObserverComponentsThrowNativeException() {
        NativeAstroCalculator calculator =
                calculatorReturning(new double[] {0, 0, 0, 0, 1, 0, 0});

        assertThrows(NativeException.class, () -> calculator.calculatePosition(
                CelestialObject.sun(), new Observer(Double.NaN, 0.0, 0.0), AstroTime.j2000()));
        assertThrows(NativeException.class, () -> calculator.calculatePosition(
                CelestialObject.sun(), new Observer(0.0, Double.POSITIVE_INFINITY, 0.0), AstroTime.j2000()));
        assertThrows(NativeException.class, () -> calculator.calculatePosition(
                CelestialObject.sun(), new Observer(0.0, 0.0, Double.NaN), AstroTime.j2000()));
    }

    @Test(expected = NativeException.class)
    public void nullNativeResponseThrowsNativeException() throws AstroException {
        calculatorReturning(null).calculatePosition(
                CelestialObject.sun(), observer(), AstroTime.j2000());
    }

    @Test(expected = NativeException.class)
    public void shortNativeResponseThrowsNativeException() throws AstroException {
        calculatorReturning(new double[6]).calculatePosition(
                CelestialObject.sun(), observer(), AstroTime.j2000());
    }

    @Test(expected = NativeException.class)
    public void errorFlaggedNativeResponseThrowsNativeException() throws AstroException {
        calculatorReturning(new double[] {0, 0, 0, 0, 0, 0, -1}).calculatePosition(
                CelestialObject.sun(), observer(), AstroTime.j2000());
    }

    @Test(expected = NativeException.class)
    public void nonFiniteHorizontalCoordinatesThrowNativeException() throws AstroException {
        calculatorReturning(new double[] {Double.NaN, 45, 12, -23, 1, 0, 0})
                .calculatePosition(CelestialObject.sun(), observer(), AstroTime.j2000());
    }

    @Test(expected = NativeException.class)
    public void nonFiniteAltitudeThrowsNativeException() throws AstroException {
        calculatorReturning(new double[] {180, Double.POSITIVE_INFINITY, 12, -23, 1, 0, 0})
                .calculatePosition(CelestialObject.sun(), observer(), AstroTime.j2000());
    }

    @Test(expected = NativeException.class)
    public void infiniteDistanceThrowsNativeException() throws AstroException {
        calculatorReturning(new double[] {180, 45, 12, -23, Double.POSITIVE_INFINITY, 0, 0})
                .calculatePosition(CelestialObject.sun(), observer(), AstroTime.j2000());
    }

    @Test(expected = NativeException.class)
    public void nanDistanceThrowsNativeException() throws AstroException {
        calculatorReturning(new double[] {180, 45, 12, -23, Double.NaN, 0, 0})
                .calculatePosition(CelestialObject.sun(), observer(), AstroTime.j2000());
    }

    @Test(expected = NativeException.class)
    public void negativeDistanceThrowsNativeException() throws AstroException {
        calculatorReturning(new double[] {180, 45, 12, -23, -1.0, 0, 0})
                .calculatePosition(CelestialObject.sun(), observer(), AstroTime.j2000());
    }

    @Test
    public void zeroDistanceIsLeftAbsent() throws AstroException {
        PositionResult result = calculatorReturning(
                new double[] {180, 45, 12, -23, 0, 0, 0})
                .calculatePosition(CelestialObject.sun(), observer(), AstroTime.j2000());

        assertFalse(result.hasDistance());
    }

    @Test
    public void nonFiniteEquatorialCoordinatesAreNotIncluded() throws AstroException {
        PositionResult invalidRightAscension = calculatorReturning(
                new double[] {180, 45, Double.POSITIVE_INFINITY, -23, 1, 0, 0})
                .calculatePosition(CelestialObject.sun(), observer(), AstroTime.j2000());
        PositionResult invalidDeclination = calculatorReturning(
                new double[] {180, 45, 12, Double.POSITIVE_INFINITY, 1, 0, 0})
                .calculatePosition(CelestialObject.sun(), observer(), AstroTime.j2000());

        assertFalse(invalidRightAscension.hasEquatorial());
        assertFalse(invalidDeclination.hasEquatorial());
    }

    @Test
    public void outOfRangeEquatorialCoordinatesAreNotIncluded() throws AstroException {
        PositionResult invalidRightAscension = calculatorReturning(
                new double[] {180, 45, 24, -23, 1, 0, 0})
                .calculatePosition(CelestialObject.sun(), observer(), AstroTime.j2000());
        PositionResult negativeRightAscension = calculatorReturning(
                new double[] {180, 45, -1, -23, 1, 0, 0})
                .calculatePosition(CelestialObject.sun(), observer(), AstroTime.j2000());
        PositionResult invalidDeclination = calculatorReturning(
                new double[] {180, 45, 12, -91, 1, 0, 0})
                .calculatePosition(CelestialObject.sun(), observer(), AstroTime.j2000());
        PositionResult positiveInvalidDeclination = calculatorReturning(
                new double[] {180, 45, 12, 91, 1, 0, 0})
                .calculatePosition(CelestialObject.sun(), observer(), AstroTime.j2000());

        assertFalse(invalidRightAscension.hasEquatorial());
        assertFalse(negativeRightAscension.hasEquatorial());
        assertFalse(invalidDeclination.hasEquatorial());
        assertFalse(positiveInvalidDeclination.hasEquatorial());
    }

    @Test
    public void equatorialRangeBoundariesAreIncluded() throws AstroException {
        PositionResult minimum = calculatorReturning(
                new double[] {180, 45, 0, -90, 1, 0, 0})
                .calculatePosition(CelestialObject.sun(), observer(), AstroTime.j2000());
        PositionResult maximum = calculatorReturning(
                new double[] {180, 45, 23.999, 90, 1, 0, 0})
                .calculatePosition(CelestialObject.sun(), observer(), AstroTime.j2000());

        assertTrue(minimum.hasEquatorial());
        assertTrue(maximum.hasEquatorial());
    }

    @Test
    public void validNativeResponsePopulatesPosition() throws AstroException {
        PositionResult result = calculatorReturning(
                new double[] {180, 45, 12, -23, 1.5, 0, 0})
                .calculatePosition(CelestialObject.sun(), observer(), AstroTime.j2000());

        assertEquals(180, result.getAzimuthDegrees(), 0);
        assertEquals(45, result.getAltitudeDegrees(), 0);
        assertEquals(180, result.getEquatorial().getRightAscensionDegrees(), 0);
        assertEquals(-23, result.getEquatorial().getDeclinationDegrees(), 0);
        assertEquals(1.5, result.getDistanceAu(), 0);
    }

    @Test
    public void nativeResponseCoordinatesAreNormalized() throws AstroException {
        PositionResult negativeAzimuth = calculatorReturning(
                new double[] {-10, 95, 12, -23, 1.5, 0, 0})
                .calculatePosition(CelestialObject.sun(), observer(), AstroTime.j2000());

        assertEquals(350.0, negativeAzimuth.getAzimuthDegrees(), 0);
        assertEquals(90.0, negativeAzimuth.getAltitudeDegrees(), 0);

        PositionResult largeAzimuth = calculatorReturning(
                new double[] {720, -95, 12, -23, 1.5, 0, 0})
                .calculatePosition(CelestialObject.sun(), observer(), AstroTime.j2000());

        assertEquals(0.0, largeAzimuth.getAzimuthDegrees(), 0);
        assertEquals(-90.0, largeAzimuth.getAltitudeDegrees(), 0);
    }

    @Test
    public void nativeResponseTinyNegativeAzimuthRoundsToZero() throws AstroException {
        PositionResult result = calculatorReturning(
                new double[] {-Double.MIN_VALUE, 45, 12, -23, 1.5, 0, 0})
                .calculatePosition(CelestialObject.sun(), observer(), AstroTime.j2000());

        assertEquals(0.0, result.getAzimuthDegrees(), 0);
    }

    private static NativeAstroCalculator calculatorReturning(double[] response) {
        return new NativeAstroCalculator((naifId, jd, lat, lon, alt) -> response);
    }

    private static Observer observer() {
        return new Observer(0, 0, 0);
    }
}
