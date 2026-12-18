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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class ObservableObjectTest {

    private static final double DELTA = 1e-12;

    @Test
    public void constructor_createsObject() {
        CelestialObject sun = CelestialObject.sun();
        HorizontalCoordinate h = new HorizontalCoordinate(45.0, 30.0);
        CartesianCoordinate c = new CartesianCoordinate(0.5, 0.5, 0.7071067811865476);
        SkyCoordinate pos = new SkyCoordinate(h, c);
        ObservableObject obj = new ObservableObject(
                sun, pos, VisibilityState.VISIBLE, ObservableObject.ObjectCategory.STAR);
        assertEquals(sun, obj.getTarget());
        assertEquals(pos, obj.getPosition());
        assertEquals(VisibilityState.VISIBLE, obj.getVisibility());
        assertEquals(ObservableObject.ObjectCategory.STAR, obj.getCategory());
    }

    @Test(expected = IllegalArgumentException.class)
    public void constructorRejectsNullTarget() {
        new ObservableObject(null, position(), VisibilityState.VISIBLE,
                ObservableObject.ObjectCategory.STAR);
    }

    @Test(expected = IllegalArgumentException.class)
    public void constructorRejectsNullPosition() {
        new ObservableObject(CelestialObject.sun(), null, VisibilityState.VISIBLE,
                ObservableObject.ObjectCategory.STAR);
    }

    @Test(expected = IllegalArgumentException.class)
    public void constructorRejectsNullVisibility() {
        new ObservableObject(CelestialObject.sun(), position(), null,
                ObservableObject.ObjectCategory.STAR);
    }

    @Test(expected = IllegalArgumentException.class)
    public void constructorRejectsNullCategory() {
        new ObservableObject(CelestialObject.sun(), position(), VisibilityState.VISIBLE, null);
    }

    @Test
    public void equals_byValue() {
        ObservableObject a = makeSunObj(45.0, 30.0, VisibilityState.VISIBLE, ObservableObject.ObjectCategory.STAR);
        ObservableObject b = makeSunObj(45.0, 30.0, VisibilityState.VISIBLE, ObservableObject.ObjectCategory.STAR);
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
    }

    @Test
    public void notEquals_differentTarget() {
        ObservableObject a = makeSunObj(45.0, 30.0, VisibilityState.VISIBLE, ObservableObject.ObjectCategory.STAR);
        ObservableObject b = makeMoonObj(45.0, 30.0, VisibilityState.VISIBLE, ObservableObject.ObjectCategory.MOON);
        assertFalse(a.equals(b));
    }

    @Test
    public void notEquals_differentVisibility() {
        ObservableObject a = makeSunObj(45.0, 30.0, VisibilityState.VISIBLE, ObservableObject.ObjectCategory.STAR);
        ObservableObject b = makeSunObj(45.0, 30.0, VisibilityState.BELOW_HORIZON, ObservableObject.ObjectCategory.STAR);
        assertFalse(a.equals(b));
    }

    @Test
    public void notEquals_differentPositionOrCategory() {
        ObservableObject base = makeSunObj(
                45.0, 30.0, VisibilityState.VISIBLE, ObservableObject.ObjectCategory.STAR);
        ObservableObject differentPosition = makeSunObj(
                46.0, 30.0, VisibilityState.VISIBLE, ObservableObject.ObjectCategory.STAR);
        ObservableObject differentCategory = makeSunObj(
                45.0, 30.0, VisibilityState.VISIBLE, ObservableObject.ObjectCategory.PLANET);

        assertFalse(base.equals(differentPosition));
        assertFalse(base.equals(differentCategory));
    }

    @Test
    public void equalsHandlesIdentityAndOtherTypes() {
        ObservableObject object = makeSunObj(
                45.0, 30.0, VisibilityState.VISIBLE, ObservableObject.ObjectCategory.STAR);

        assertTrue(object.equals(object));
        assertFalse(object.equals(null));
        assertFalse(object.equals("object"));
    }

    @Test
    public void convenienceAccessors() {
        ObservableObject obj = makeSunObj(90.0, 45.0, VisibilityState.VISIBLE, ObservableObject.ObjectCategory.STAR);
        assertEquals(90.0, obj.getAzimuthDegrees(), DELTA);
        assertEquals(45.0, obj.getAltitudeDegrees(), DELTA);
        assertEquals(0.0, obj.getX(), DELTA);
        assertEquals(0.0, obj.getY(), DELTA);
        assertEquals(-1.0, obj.getZ(), DELTA);
    }

    @Test
    public void toString_containsTargetName() {
        ObservableObject obj = makeSunObj(0.0, 0.0, VisibilityState.VISIBLE, ObservableObject.ObjectCategory.STAR);
        assertTrue(obj.toString().contains("Sun"));
    }

    @Test
    public void objectCategory_hasExpectedValues() {
        assertEquals(8, ObservableObject.ObjectCategory.values().length);
        assertNotNull(ObservableObject.ObjectCategory.valueOf("STAR"));
        assertNotNull(ObservableObject.ObjectCategory.valueOf("PLANET"));
        assertNotNull(ObservableObject.ObjectCategory.valueOf("MOON"));
        assertNotNull(ObservableObject.ObjectCategory.valueOf("SATELLITE"));
        assertNotNull(ObservableObject.ObjectCategory.valueOf("DEEP_SKY"));
        assertNotNull(ObservableObject.ObjectCategory.valueOf("CONSTELLATION"));
        assertNotNull(ObservableObject.ObjectCategory.valueOf("SOLAR_SYSTEM_BODY"));
        assertNotNull(ObservableObject.ObjectCategory.valueOf("UNKNOWN"));
    }

    @Test
    public void constellationMembershipIsRetainedAndAffectsIdentity() {
        CelestialObject star = CelestialObject.star(
                "HIP 1", "Star", null, 0.0, 0.0, null, null, 2000.0, 5.0);
        ObservableObject inLyra = new ObservableObject(
                star, position(), VisibilityState.VISIBLE,
                ObservableObject.ObjectCategory.STAR, "Lyr");
        ObservableObject inOrion = new ObservableObject(
                star, position(), VisibilityState.VISIBLE,
                ObservableObject.ObjectCategory.STAR, "Ori");
        ObservableObject unclassified = new ObservableObject(
                star, position(), VisibilityState.VISIBLE,
                ObservableObject.ObjectCategory.STAR);

        assertEquals("Lyr", inLyra.getConstellationAbbreviation());
        assertNull(unclassified.getConstellationAbbreviation());
        assertFalse(inLyra.equals(inOrion));
        assertFalse(inLyra.equals(unclassified));
        assertThrows(IllegalArgumentException.class,
                () -> new ObservableObject(
                        star, position(), VisibilityState.VISIBLE,
                        ObservableObject.ObjectCategory.STAR, ""));
    }

    private static ObservableObject makeSunObj(double az, double alt, VisibilityState v, ObservableObject.ObjectCategory cat) {
        return new ObservableObject(
                CelestialObject.sun(),
                new SkyCoordinate(new HorizontalCoordinate(az, alt), new CartesianCoordinate(0.0, 0.0, -1.0)),
                v, cat);
    }

    private static SkyCoordinate position() {
        return new SkyCoordinate(
                new HorizontalCoordinate(45.0, 30.0),
                new CartesianCoordinate(0.0, 0.0, -1.0));
    }

    private static ObservableObject makeMoonObj(double az, double alt, VisibilityState v, ObservableObject.ObjectCategory cat) {
        return new ObservableObject(
                CelestialObject.moon(),
                new SkyCoordinate(new HorizontalCoordinate(az, alt), new CartesianCoordinate(0.0, 0.0, -1.0)),
                v, cat);
    }
}
