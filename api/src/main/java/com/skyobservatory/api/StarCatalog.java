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
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Loads the bundled bright-star subset into immutable catalog objects. */
public final class StarCatalog {

    private StarCatalog() {}

    /**
     * Reads the bundled HYG-derived tab-separated catalog.
     *
     * <p>The input stream is closed by this method. Empty proper-motion fields
     * remain unknown rather than being represented as measured zero motion.</p>
     */
    public static List<CelestialObject> load(InputStream input) throws IOException {
        if (input == null) throw new IllegalArgumentException("input must not be null");
        List<CelestialObject> stars = new ArrayList<>();
        Set<String> identifiers = new HashSet<>();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(input, StandardCharsets.UTF_8))) {
            String line = reader.readLine();
            if (line == null || !line.startsWith("hip\t")) {
                throw new IOException("Star catalog has an invalid or missing header");
            }
            int lineNumber = 1;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                String[] fields = line.split("\t", -1);
                if (fields.length != 8) {
                    throw new IOException("Invalid star catalog row at line " + lineNumber);
                }
                try {
                    int hip = Integer.parseInt(fields[0]);
                    String properName = fields[1].trim();
                    String designation = fields[2].trim();
                    String name = !properName.isEmpty() ? properName
                            : !designation.isEmpty() ? designation : "HIP " + hip;
                    String identifier = "HIP " + hip;
                    if (hip <= 0 || !identifiers.add(identifier)) {
                        throw new IllegalArgumentException("Invalid or duplicate HIP identifier");
                    }
                    double ra = parseFinite(fields[3]);
                    double dec = parseFinite(fields[4]);
                    Double pmRa = parseOptionalFinite(fields[5]);
                    Double pmDec = parseOptionalFinite(fields[6]);
                    double magnitude = parseFinite(fields[7]);
                    stars.add(CelestialObject.star(
                            identifier, name, designation, ra, dec, pmRa, pmDec,
                            2000.0, magnitude));
                } catch (IllegalArgumentException ex) {
                    throw new IOException("Invalid star catalog row at line " + lineNumber, ex);
                }
            }
        }
        if (stars.isEmpty()) throw new IOException("Star catalog contains no records");
        return Collections.unmodifiableList(stars);
    }

    private static double parseFinite(String value) {
        double result = Double.parseDouble(value);
        if (!Double.isFinite(result)) throw new IllegalArgumentException("value must be finite");
        return result;
    }

    private static Double parseOptionalFinite(String value) {
        return value.isEmpty() ? null : parseFinite(value);
    }
}
