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

/** A constellation's rendered name anchor and projected line figures for one snapshot. */
public final class ObservableConstellation {

    private final Constellation definition;
    private final SkyCoordinate labelPosition;
    private final List<List<SkyCoordinate>> lineFigures;

    public ObservableConstellation(
            Constellation definition,
            SkyCoordinate labelPosition,
            List<List<SkyCoordinate>> lineFigures) {
        if (definition == null) throw new IllegalArgumentException("definition must not be null");
        if (labelPosition == null) throw new IllegalArgumentException("labelPosition must not be null");
        if (lineFigures == null) throw new IllegalArgumentException("lineFigures must not be null");
        this.definition = definition;
        this.labelPosition = labelPosition;
        List<List<SkyCoordinate>> copy = new ArrayList<>(lineFigures.size());
        for (List<SkyCoordinate> line : lineFigures) {
            if (line == null || line.size() < 2) {
                throw new IllegalArgumentException("line figure must contain at least two coordinates");
            }
            for (SkyCoordinate coordinate : line) {
                if (coordinate == null) {
                    throw new IllegalArgumentException("line figure must not contain null coordinates");
                }
            }
            copy.add(Collections.unmodifiableList(new ArrayList<>(line)));
        }
        this.lineFigures = Collections.unmodifiableList(copy);
    }

    public Constellation getDefinition() { return definition; }
    public SkyCoordinate getLabelPosition() { return labelPosition; }
    public List<List<SkyCoordinate>> getLineFigures() { return lineFigures; }
}
