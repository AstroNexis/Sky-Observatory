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

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Loads the IAU constellation definitions and provides boundary classification. */
public final class ConstellationCatalog {

    public static final int IAU_CONSTELLATION_COUNT = 88;

    private ConstellationCatalog() {}

    /**
     * Loads the three UTF-8 TSV assets used for names, boundaries, and stick figures.
     * The input streams are closed by this method.
     */
    public static List<Constellation> load(
            InputStream metadataInput,
            InputStream boundaryInput,
            InputStream lineInput) throws IOException {
        if (metadataInput == null || boundaryInput == null || lineInput == null) {
            throw new IllegalArgumentException("constellation catalog inputs must not be null");
        }
        Map<String, Definition> definitions = new LinkedHashMap<>();
        readRows(metadataInput, 6, (fields, lineNumber) -> {
            String abbreviation = fields[0];
            if (definitions.containsKey(abbreviation)) {
                throw new IOException("Duplicate constellation: " + abbreviation);
            }
            Definition definition = new Definition(
                    abbreviation, fields[1], fields[2], fields[3],
                    new EquatorialCoordinates(parseFinite(fields[4]), parseFinite(fields[5])));
            definitions.put(abbreviation, definition);
        });
        readRows(boundaryInput, 2, (fields, lineNumber) -> {
            Definition definition = requireDefinition(definitions, fields[0], lineNumber);
            String[] polygons = fields[1].split("\\|\\|", -1);
            for (String polygon : polygons) {
                definition.boundaries.add(parsePath(polygon, 3, lineNumber));
            }
        });
        readRows(lineInput, 2, (fields, lineNumber) -> {
            Definition definition = requireDefinition(definitions, fields[0], lineNumber);
            definition.lines.add(parsePath(fields[1], 2, lineNumber));
        });

        if (definitions.size() != IAU_CONSTELLATION_COUNT) {
            throw new IOException("Expected 88 IAU constellations, found " + definitions.size());
        }
        List<Constellation> result = new ArrayList<>(definitions.size());
        for (Definition definition : definitions.values()) {
            if (definition.boundaries.isEmpty() || definition.lines.isEmpty()) {
                throw new IOException("Missing boundary or line figure for " + definition.abbreviation);
            }
            result.add(new Constellation(
                    definition.abbreviation, definition.latinName, definition.genitive,
                    definition.englishName, definition.labelPosition,
                    definition.boundaries, definition.lines));
        }
        return Collections.unmodifiableList(result);
    }

    /** Returns the first official boundary containing the supplied J2000 position, or null. */
    public static Constellation identify(
            List<Constellation> constellations,
            double rightAscensionDegrees,
            double declinationDegrees) {
        if (constellations == null) throw new IllegalArgumentException("constellations must not be null");
        for (Constellation constellation : constellations) {
            if (constellation.contains(rightAscensionDegrees, declinationDegrees)) {
                return constellation;
            }
        }
        return null;
    }

    private static Definition requireDefinition(
            Map<String, Definition> definitions, String abbreviation, int lineNumber)
            throws IOException {
        Definition definition = definitions.get(abbreviation);
        if (definition == null) {
            throw new IOException("Unknown constellation at line " + lineNumber + ": " + abbreviation);
        }
        return definition;
    }

    private static List<EquatorialCoordinates> parsePath(
            String encoded, int minimumSize, int lineNumber) throws IOException {
        String[] points = encoded.split(";", -1);
        if (points.length < minimumSize) {
            throw new IOException("Incomplete constellation geometry at line " + lineNumber);
        }
        List<EquatorialCoordinates> result = new ArrayList<>(points.length);
        for (String point : points) {
            String[] coordinates = point.split(",", -1);
            if (coordinates.length != 2) {
                throw new IOException("Invalid constellation coordinate at line " + lineNumber);
            }
            result.add(new EquatorialCoordinates(
                    normalizeRa(parseFinite(coordinates[0])),
                    parseFinite(coordinates[1])));
        }
        return result;
    }

    private static void readRows(
            InputStream input, int columns, RowConsumer consumer) throws IOException {
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(input, StandardCharsets.UTF_8))) {
            String line = reader.readLine();
            if (line == null) throw new IOException("Constellation catalog is empty");
            int lineNumber = 1;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                String[] fields = line.split("\t", -1);
                if (fields.length != columns) {
                    throw new IOException("Invalid constellation row at line " + lineNumber);
                }
                consumer.accept(fields, lineNumber);
            }
        }
    }

    private static double parseFinite(String value) throws IOException {
        try {
            double result = Double.parseDouble(value);
            if (!Double.isFinite(result)) throw new NumberFormatException("not finite");
            return result;
        } catch (NumberFormatException ex) {
            throw new IOException("Invalid numeric constellation value: " + value, ex);
        }
    }

    private static double normalizeRa(double ra) {
        double result = ra % 360.0;
        return result < 0.0 ? result + 360.0 : result;
    }

    @FunctionalInterface
    private interface RowConsumer {
        void accept(String[] fields, int lineNumber) throws IOException;
    }

    private static final class Definition {
        final String abbreviation;
        final String latinName;
        final String genitive;
        final String englishName;
        final EquatorialCoordinates labelPosition;
        final List<List<EquatorialCoordinates>> boundaries = new ArrayList<>();
        final List<List<EquatorialCoordinates>> lines = new ArrayList<>();

        Definition(
                String abbreviation,
                String latinName,
                String genitive,
                String englishName,
                EquatorialCoordinates labelPosition) {
            this.abbreviation = abbreviation;
            this.latinName = latinName;
            this.genitive = genitive;
            this.englishName = englishName;
            this.labelPosition = labelPosition;
        }
    }
}
