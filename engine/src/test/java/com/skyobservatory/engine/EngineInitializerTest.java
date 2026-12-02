package com.skyobservatory.engine;

import com.skyobservatory.api.AstroEngine;
import com.skyobservatory.api.AstronomyProvider;

import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;

import org.junit.Test;

import static org.junit.Assert.*;

public class EngineInitializerTest {

    @Test
    public void constructorIsPrivate() throws ReflectiveOperationException {
        Constructor<EngineInitializer> constructor = EngineInitializer.class.getDeclaredConstructor();
        assertTrue(Modifier.isPrivate(constructor.getModifiers()));
        constructor.setAccessible(true);
        assertNotNull(constructor.newInstance());
    }

    @Test
    public void providerReturnsNonNullProvider() {
        AstronomyProvider provider = EngineInitializer.provider();
        assertNotNull(provider);
    }

    @Test
    public void providerCreatesEngine() {
        AstroEngine engine = EngineInitializer.provider().create();
        assertNotNull(engine);
    }

    @Test
    public void registerDoesNotThrow() {
        EngineInitializer.register();
        EngineInitializer.register();
    }
}
