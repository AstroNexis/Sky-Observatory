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

package com.skyobservatory.api;

import org.junit.Test;

import static org.junit.Assert.*;
import static org.junit.Assert.assertNotEquals;

public class CelestialObjectTest {

    @Test
    public void defaultTargetsReturnsEnabledObjects() {
        java.util.List<CelestialObject> targets = CelestialObject.defaultTargets();
        assertFalse(targets.isEmpty());
        for (CelestialObject obj : targets) {
            assertTrue(obj.isEnabledByDefault());
        }
    }

    @Test
    public void defaultTargetsIncludesSun() {
        java.util.List<CelestialObject> targets = CelestialObject.defaultTargets();
        assertTrue(targets.contains(CelestialObject.sun()));
    }

    @Test
    public void sunFactoryHasCorrectNaifId() {
        CelestialObject sun = CelestialObject.sun();
        assertEquals(CelestialObject.NAIF_SUN, sun.getNaifId());
        assertEquals("Sun", sun.getName());
    }

    @Test
    public void physicalPropertiesAreExposed() {
        CelestialObject saturn = CelestialObject.fromNaifId(CelestialObject.NAIF_SATURN);

        assertEquals(60268.0, saturn.getEquatorialRadiusKm(), 0.0);
        assertEquals(58232.0, saturn.getMeanRadiusKm(), 0.0);
        assertEquals(120536.0, saturn.getDiameterKm(), 0.0);
        assertTrue(saturn.hasRings());
    }

    @Test
    public void visualMetadataIsExposed() {
        CelestialObject sun = CelestialObject.sun();
        assertEquals("sun.jpg", sun.getAssetName());
        assertEquals(ObservableObject.ObjectCategory.SOLAR_SYSTEM_BODY, sun.getCategory());
        assertEquals(0.80f, sun.getRenderRadius(), 0.0f);
        assertTrue(sun.isEnabledByDefault());

        assertNull(CelestialObject.uranus().getAssetName());
    }

    @Test
    public void equalityBasedOnNaifId() {
        CelestialObject a = CelestialObject.sun();
        CelestialObject b = new CelestialObject(CelestialObject.NAIF_SUN, "Sol");

        // Two objects with the same NAIF id are equal regardless of display name.
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
    }

    @Test(expected = IllegalArgumentException.class)
    public void constructorRejectsNullName() {
        new CelestialObject(1, null);
    }

    @Test(expected = IllegalArgumentException.class)
    public void constructorRejectsEmptyName() {
        new CelestialObject(1, "");
    }

    @Test
    public void moonFactoryHasCorrectNaifId() {
        CelestialObject moon = CelestialObject.moon();
        assertEquals(CelestialObject.NAIF_MOON, moon.getNaifId());
    }

    @Test
    public void marsFactoryHasCorrectNaifId() {
        CelestialObject mars = CelestialObject.mars();
        assertEquals(CelestialObject.NAIF_MARS, mars.getNaifId());
    }

    @Test
    public void catalogConvenienceFactoriesReturnExpectedBodies() {
        assertEquals(CelestialObject.NAIF_MERCURY, CelestialObject.mercury().getNaifId());
        assertEquals(CelestialObject.NAIF_VENUS, CelestialObject.venus().getNaifId());
        assertEquals(CelestialObject.NAIF_JUPITER, CelestialObject.jupiter().getNaifId());
        assertEquals(CelestialObject.NAIF_SATURN, CelestialObject.saturn().getNaifId());
        assertEquals(CelestialObject.NAIF_URANUS, CelestialObject.uranus().getNaifId());
        assertEquals(CelestialObject.NAIF_NEPTUNE, CelestialObject.neptune().getNaifId());
    }

    @Test
    public void fromNaifIdReturnsKnownObject() {
        CelestialObject jupiter = CelestialObject.fromNaifId(CelestialObject.NAIF_JUPITER);
        assertNotNull(jupiter);
        assertEquals("Jupiter", jupiter.getName());
    }

    @Test
    public void fromNaifIdReturnsNullForUnknown() {
        assertNull(CelestialObject.fromNaifId(999999));
    }

    @Test
    public void toStringContainsName() {
        String s = CelestialObject.sun().toString();
        assertTrue(s.contains("Sun"));
    }

    @Test
    public void notEqualsDifferentNaifId() {
        CelestialObject a = CelestialObject.sun();
        CelestialObject b = CelestialObject.moon();
        assertNotEquals(a, b);
    }

    @Test
    public void notEqualsNull() {
        assertNotEquals(null, CelestialObject.sun());
    }

    @Test
    public void notEqualsDifferentType() {
        assertFalse(CelestialObject.sun().equals("string"));
    }

    @Test
    public void equalsHandlesIdentity() {
        CelestialObject sun = CelestialObject.sun();
        assertTrue(sun.equals(sun));
    }

    @Test
    public void starFactoryRetainsCatalogAstrometryAndIdentity() {
        CelestialObject star = CelestialObject.star(
                "HIP 32349",
                "Sirius",
                "9Alp CMa",
                101.2872,
                -16.7161,
                -546.01,
                -1223.08,
                2000.0,
                -1.44);

        assertTrue(star.isStar());
        assertFalse(star.hasNaifId());
        assertEquals(0, star.getNaifId());
        assertEquals("HIP 32349", star.getCatalogIdentifier());
        assertEquals("9Alp CMa", star.getDesignation());
        assertEquals(101.2872, star.getCatalogCoordinates().getRightAscensionDegrees(), 0.0);
        assertEquals(-16.7161, star.getCatalogCoordinates().getDeclinationDegrees(), 0.0);
        assertEquals(-546.01, star.getProperMotionRaMasPerYear(), 0.0);
        assertEquals(-1223.08, star.getProperMotionDecMasPerYear(), 0.0);
        assertEquals(2000.0, star.getReferenceEpochYear(), 0.0);
        assertEquals(-1.44, star.getVisualMagnitude(), 0.0);
        assertTrue(star.toString().contains("HIP 32349"));
    }

    @Test
    public void starFactoryPreservesUnavailableProperMotionAsUnknown() {
        CelestialObject star = CelestialObject.star(
                "HIP 2", "Star", null, 0.0, 90.0, null, null, 2000.0, 5.0);

        assertNull(star.getProperMotionRaMasPerYear());
        assertNull(star.getProperMotionDecMasPerYear());
        assertNull(star.getDesignation());
        assertNull(star.getAssetName());
        assertEquals(5.0, star.getVisualMagnitude(), 0.0);
    }

    @Test
    public void starFactoryRejectsInvalidCatalogData() {
        assertThrows(IllegalArgumentException.class,
                () -> CelestialObject.star(null, "Star", null, 0, 0, null, null, 2000, 1));
        assertThrows(IllegalArgumentException.class,
                () -> CelestialObject.star("", "Star", null, 0, 0, null, null, 2000, 1));
        assertThrows(IllegalArgumentException.class,
                () -> CelestialObject.star("HIP 1", null, null, 0, 0, null, null, 2000, 1));
        assertThrows(IllegalArgumentException.class,
                () -> CelestialObject.star("HIP 1", "Star", null, 360, 0, null, null, 2000, 1));
        assertThrows(IllegalArgumentException.class,
                () -> CelestialObject.star("HIP 1", "Star", null, 0, 91, null, null, 2000, 1));
        assertThrows(IllegalArgumentException.class,
                () -> CelestialObject.star("HIP 1", "Star", null, 0, 0, Double.NaN, null, 2000, 1));
        assertThrows(IllegalArgumentException.class,
                () -> CelestialObject.star("HIP 1", "Star", null, 0, 0, null, Double.NaN, 2000, 1));
        assertThrows(IllegalArgumentException.class,
                () -> CelestialObject.star("HIP 1", "Star", null, 0, 0, null, null, Double.NaN, 1));
        assertThrows(IllegalArgumentException.class,
                () -> CelestialObject.star("HIP 1", "Star", null, 0, 0, null, null, 2000, Double.POSITIVE_INFINITY));
    }
}
