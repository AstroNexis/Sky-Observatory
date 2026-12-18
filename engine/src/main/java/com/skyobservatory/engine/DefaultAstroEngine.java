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

import com.skyobservatory.api.AstroEngine;
import com.skyobservatory.api.AstroException;
import com.skyobservatory.api.AstroTime;
import com.skyobservatory.api.CartesianCoordinate;
import com.skyobservatory.api.CelestialObject;
import com.skyobservatory.api.Constellation;
import com.skyobservatory.api.ConstellationCatalog;
import com.skyobservatory.api.EquatorialCoordinates;
import com.skyobservatory.api.EphemerisResult;
import com.skyobservatory.api.HorizontalCoordinate;
import com.skyobservatory.api.ObservableConstellation;
import com.skyobservatory.api.ObservableObject;
import com.skyobservatory.api.Observer;
import com.skyobservatory.api.PositionResult;
import com.skyobservatory.api.SkyCoordinate;
import com.skyobservatory.api.SkySnapshot;
import com.skyobservatory.api.ValidationException;
import com.skyobservatory.api.Viewport;
import com.skyobservatory.api.VisibleSkyRegion;
import com.skyobservatory.api.VisibilityState;
import com.skyobservatory.engine.projector.CoordinateProjector;
import com.skyobservatory.engine.viewport.VisibilityResolver;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The default {@link AstroEngine} implementation.
 *
 * This class is intentionally package-private. It is not part of the public API.
 * Applications always interact through the {@link AstroEngine} interface obtained
 * from {@link com.skyobservatory.api.AstroSdk}.
 */
final class DefaultAstroEngine implements AstroEngine {

    private final PositionCalculator positionCalculator;
    private final CoordinateProjector projector;
    private final VisibilityResolver visibilityResolver;
    private final EphemerisCalculator ephemerisCalculator;
    private final StarPositionCalculator starPositionCalculator;

    DefaultAstroEngine(PositionCalculator positionCalculator, EphemerisCalculator ephemerisCalculator) {
        this.positionCalculator  = positionCalculator;
        this.ephemerisCalculator = ephemerisCalculator;
        this.starPositionCalculator = new StarPositionCalculator();
        this.projector           = new CoordinateProjector();
        this.visibilityResolver  = new VisibilityResolver();
    }

    @Override
    public PositionResult calculatePosition(
            CelestialObject target,
            Observer observer,
            AstroTime time) throws AstroException {
        return positionCalculator.calculate(target, observer, time);
    }

    @Override
    public EphemerisResult calculateEphemeris(
            CelestialObject target,
            Observer observer,
            AstroTime time) throws AstroException {
        if (target != null && target.isStar()) {
            positionCalculator.calculate(target, observer, time);
            return new EphemerisResult.Builder()
                    .visualMagnitude(target.getVisualMagnitude())
                    .build();
        }
        return ephemerisCalculator.calculate(target, observer, time);
    }

    @Override
    public SkyCoordinate project(HorizontalCoordinate coordinate) {
        return projector.project(coordinate.getAzimuthDegrees(), coordinate.getAltitudeDegrees());
    }

    @Override
    public SkySnapshot createSnapshot(
            List<CelestialObject> targets,
            Observer observer,
            AstroTime time) throws AstroException {
        return createSnapshot(targets, Collections.<Constellation>emptyList(), observer, time);
    }

    @Override
    public SkySnapshot createSnapshot(
            List<CelestialObject> targets,
            List<Constellation> constellations,
            Observer observer,
            AstroTime time) throws AstroException {
        if (targets == null || targets.isEmpty()) {
            throw new ValidationException("Targets must not be null or empty");
        }
        if (constellations == null) {
            throw new ValidationException("Constellations must not be null");
        }
        for (Constellation constellation : constellations) {
            if (constellation == null) {
                throw new ValidationException("Constellations must not contain null elements");
            }
        }

        List<ObservableObject> objects = new ArrayList<>(targets.size());

        for (CelestialObject target : targets) {
            PositionResult result = positionCalculator.calculate(target, observer, time);
            VisibilityState visibility = result.isAboveHorizon()
                    ? VisibilityState.VISIBLE : VisibilityState.BELOW_HORIZON;

            HorizontalCoordinate horizontal = new HorizontalCoordinate(
                    result.getAzimuthDegrees(), result.getAltitudeDegrees());
            CartesianCoordinate cartesian = projector.toCartesian(horizontal);
            SkyCoordinate position = new SkyCoordinate(horizontal, cartesian);

            String constellationAbbreviation = null;
            if (target.isStar() && result.hasEquatorial()) {
                EquatorialCoordinates catalogPosition =
                        starPositionCalculator.catalogCoordinatesAtEpoch(target, time);
                Constellation constellation = ConstellationCatalog.identify(
                        constellations,
                        catalogPosition.getRightAscensionDegrees(),
                        catalogPosition.getDeclinationDegrees());
                if (constellation != null) {
                    constellationAbbreviation = constellation.getAbbreviation();
                }
            }
            objects.add(new ObservableObject(
                    target, position, visibility, target.getCategory(), constellationAbbreviation));
        }

        List<ObservableConstellation> observableConstellations =
                projectConstellations(constellations, observer, time);
        return new SkySnapshot.Builder(time, observer, objects)
                .constellations(observableConstellations)
                .build();
    }

    private List<ObservableConstellation> projectConstellations(
            List<Constellation> constellations, Observer observer, AstroTime time) {
        List<ObservableConstellation> result = new ArrayList<>(constellations.size());
        for (Constellation constellation : constellations) {
            SkyCoordinate label = projectEquatorial(
                    constellation.getLabelPosition(), observer, time);
            List<List<SkyCoordinate>> lineFigures = new ArrayList<>(
                    constellation.getLineFigures().size());
            for (List<EquatorialCoordinates> line : constellation.getLineFigures()) {
                List<SkyCoordinate> projectedLine = new ArrayList<>(line.size());
                for (EquatorialCoordinates coordinate : line) {
                    projectedLine.add(projectEquatorial(coordinate, observer, time));
                }
                lineFigures.add(projectedLine);
            }
            result.add(new ObservableConstellation(constellation, label, lineFigures));
        }
        return result;
    }

    private SkyCoordinate projectEquatorial(
            EquatorialCoordinates coordinate,
            Observer observer,
            AstroTime time) {
        HorizontalCoordinate horizontal = starPositionCalculator.horizontalAt(
                coordinate, 2000.0, observer, time);
        return projector.project(horizontal.getAzimuthDegrees(), horizontal.getAltitudeDegrees());
    }

    @Override
    public VisibleSkyRegion calculateVisibleRegion(SkySnapshot snapshot, Viewport viewport) {
        return visibilityResolver.resolve(snapshot, viewport);
    }
}
