package com.skyobservatory.native_bridge;

import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class NativeGatewayTest {

    @Test
    public void constructorIsPrivate() throws ReflectiveOperationException {
        Constructor<NativeGateway> constructor = NativeGateway.class.getDeclaredConstructor();
        assertTrue(Modifier.isPrivate(constructor.getModifiers()));
        constructor.setAccessible(true);
        assertNotNull(constructor.newInstance());
    }

    @Test
    public void nativeGetVersionReturnsLibraryVersion() {
        assertTrue(NativeGateway.nativeGetVersion().startsWith("astro_bridge/"));
    }

    @Test
    public void nativeCalculatePositionReturnsSevenValues() {
        double[] result = NativeGateway.nativeCalculatePosition(
                10,
                2451545.0,
                0.0,
                0.0,
                0.0);

        assertNotNull(result);
        assertEquals(7, result.length);
    }
}
