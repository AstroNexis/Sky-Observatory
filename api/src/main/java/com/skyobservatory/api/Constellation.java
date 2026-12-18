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

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Official constellation identity, boundary polygons, and independent line figures. */
public final class Constellation {

    private final String abbreviation;
    private final String latinName;
    private final String genitive;
    private final String englishName;
    private final EquatorialCoordinates labelPosition;
    private final List<List<EquatorialCoordinates>> boundaryPolygons;
    private final List<List<EquatorialCoordinates>> lineFigures;
    private final double minimumDeclination;
    private final double maximumDeclination;

    Constellation(
            String abbreviation,
            String latinName,
            String genitive,
            String englishName,
            EquatorialCoordinates labelPosition,
            List<List<EquatorialCoordinates>> boundaryPolygons,
            List<List<EquatorialCoordinates>> lineFigures) {
        if (abbreviation == null || abbreviation.isEmpty()) {
            throw new IllegalArgumentException("abbreviation must not be empty");
        }
        if (latinName == null || latinName.isEmpty()) {
            throw new IllegalArgumentException("latinName must not be empty");
        }
        if (genitive == null || genitive.isEmpty()) {
            throw new IllegalArgumentException("genitive must not be empty");
        }
        if (englishName == null || englishName.isEmpty()) {
            throw new IllegalArgumentException("englishName must not be empty");
        }
        if (labelPosition == null) throw new IllegalArgumentException("labelPosition must not be null");
        if (boundaryPolygons == null || boundaryPolygons.isEmpty()) {
            throw new IllegalArgumentException("boundaryPolygons must not be empty");
        }
        if (lineFigures == null) throw new IllegalArgumentException("lineFigures must not be null");
        this.abbreviation = abbreviation;
        this.latinName = latinName;
        this.genitive = genitive;
        this.englishName = englishName;
        this.labelPosition = labelPosition;
        this.boundaryPolygons = immutableNestedList(boundaryPolygons, 3, "boundary polygon");
        this.lineFigures = immutableNestedList(lineFigures, 2, "line figure");
        double minDec = 90.0;
        double maxDec = -90.0;
        for (List<EquatorialCoordinates> polygon : this.boundaryPolygons) {
            for (EquatorialCoordinates coordinate : polygon) {
                minDec = Math.min(minDec, coordinate.getDeclinationDegrees());
                maxDec = Math.max(maxDec, coordinate.getDeclinationDegrees());
            }
        }
        this.minimumDeclination = minDec;
        this.maximumDeclination = maxDec;
    }

    private static List<List<EquatorialCoordinates>> immutableNestedList(
            List<List<EquatorialCoordinates>> source, int minimumSize, String description) {
        List<List<EquatorialCoordinates>> copy = new ArrayList<>(source.size());
        for (List<EquatorialCoordinates> path : source) {
            if (path == null || path.size() < minimumSize) {
                throw new IllegalArgumentException(description + " is incomplete");
            }
            for (EquatorialCoordinates coordinate : path) {
                if (coordinate == null
                        || !Double.isFinite(coordinate.getRightAscensionDegrees())
                        || !Double.isFinite(coordinate.getDeclinationDegrees())) {
                    throw new IllegalArgumentException(description + " contains invalid coordinates");
                }
            }
            copy.add(Collections.unmodifiableList(new ArrayList<>(path)));
        }
        return Collections.unmodifiableList(copy);
    }

    public String getAbbreviation() { return abbreviation; }
    public String getLatinName() { return latinName; }
    public String getGenitive() { return genitive; }
    public String getEnglishName() { return englishName; }
    public EquatorialCoordinates getLabelPosition() { return labelPosition; }
    public List<List<EquatorialCoordinates>> getBoundaryPolygons() { return boundaryPolygons; }
    public List<List<EquatorialCoordinates>> getLineFigures() { return lineFigures; }

    /** Tests whether an ICRS/J2000 position falls within this constellation's boundary. */
    public boolean contains(double rightAscensionDegrees, double declinationDegrees) {
        if (!Double.isFinite(rightAscensionDegrees) || !Double.isFinite(declinationDegrees)
                || declinationDegrees < -90.0 || declinationDegrees > 90.0) {
            throw new IllegalArgumentException("coordinates must be finite and declination in [-90, 90]");
        }
        if (declinationDegrees < minimumDeclination - 1e-8
                || declinationDegrees > maximumDeclination + 1e-8) {
            return false;
        }
        double pointRa = normalizeSignedDegrees(rightAscensionDegrees);
        for (List<EquatorialCoordinates> polygon : boundaryPolygons) {
            if (contains(polygon, pointRa, declinationDegrees)) return true;
        }
        return false;
    }

    private static boolean contains(
            List<EquatorialCoordinates> polygon, double pointRa, double pointDec) {
        int size = polygon.size();
        double[] ra = new double[size];
        double[] dec = new double[size];
        ra[0] = polygon.get(0).getRightAscensionDegrees();
        double meanDec = 0.0;
        for (int i = 0; i < size; i++) {
            EquatorialCoordinates coordinate = polygon.get(i);
            dec[i] = coordinate.getDeclinationDegrees();
            meanDec += dec[i];
            if (i > 0) {
                ra[i] = ra[i - 1] + signedDifference(
                        coordinate.getRightAscensionDegrees(),
                        polygon.get(i - 1).getRightAscensionDegrees());
            }
        }
        int winding = (int) Math.round((ra[size - 1] - ra[0]) / 360.0);
        double[] closedRa;
        double[] closedDec;
        if (winding == 0) {
            closedRa = ra;
            closedDec = dec;
        } else {
            double pole = meanDec >= 0.0 ? 90.0 : -90.0;
            closedRa = new double[size + 2];
            closedDec = new double[size + 2];
            System.arraycopy(ra, 0, closedRa, 0, size);
            System.arraycopy(dec, 0, closedDec, 0, size);
            closedRa[size] = ra[size - 1];
            closedDec[size] = pole;
            closedRa[size + 1] = ra[0];
            closedDec[size + 1] = pole;
        }

        double centre = 0.0;
        for (double vertexRa : closedRa) centre += vertexRa;
        centre /= closedRa.length;
        double queryRa = pointRa + 360.0 * Math.rint((centre - pointRa) / 360.0);
        boolean inside = false;
        for (int i = 0, j = closedRa.length - 1; i < closedRa.length; j = i++) {
            double x1 = closedRa[j];
            double x2 = closedRa[i];
            double y1 = closedDec[j];
            double y2 = closedDec[i];
            if (pointOnSegment(queryRa - x1, y1, queryRa - x2, y2, pointDec)) {
                return true;
            }
            if ((y1 > pointDec) != (y2 > pointDec)) {
                double crossingRa = x1 + (x2 - x1) * (pointDec - y1) / (y2 - y1);
                if (crossingRa > queryRa) inside = !inside;
            }
        }
        return inside;
    }

    private static boolean pointOnSegment(
            double x1, double y1, double x2, double y2, double pointDec) {
        double cross = (0.0 - x1) * (y2 - y1) - (pointDec - y1) * (x2 - x1);
        if (Math.abs(cross) > 1e-8) return false;
        return pointDec >= Math.min(y1, y2) - 1e-8
                && pointDec <= Math.max(y1, y2) + 1e-8
                && 0.0 >= Math.min(x1, x2) - 1e-8
                && 0.0 <= Math.max(x1, x2) + 1e-8;
    }

    private static double signedDifference(double degrees, double reference) {
        double difference = normalizeSignedDegrees(degrees - reference);
        return difference == -180.0 ? 180.0 : difference;
    }

    private static double normalizeSignedDegrees(double degrees) {
        double result = degrees % 360.0;
        if (result > 180.0) result -= 360.0;
        if (result < -180.0) result += 360.0;
        return result;
    }
}
