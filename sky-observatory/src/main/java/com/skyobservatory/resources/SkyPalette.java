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

package com.skyobservatory.resources;

import android.graphics.Color;

/** Shared colors for the planetarium sky, stars, guides, and labels. */
public final class SkyPalette {

    public static final int BACKGROUND = Color.rgb(0x08, 0x0D, 0x1A);
    public static final int STAR_CORE = Color.rgb(0xFF, 0xFF, 0xFF);
    public static final int BRIGHT_STAR_GLOW = Color.rgb(0xFF, 0xF1, 0xD6);
    public static final int FAINT_STAR = Color.rgb(0x9B, 0xAF, 0xCB);
    public static final int CONSTELLATION_LINE = Color.rgb(0x45, 0x65, 0x8A);
    public static final int CONSTELLATION_LABEL = Color.rgb(0x91, 0xA6, 0xC2);
    public static final int BRIGHT_STAR_LABEL = Color.rgb(0xE6, 0xED, 0xF7);
    public static final int ECLIPTIC = Color.rgb(0xE3, 0x6B, 0x58);
    public static final int HORIZON_GRID = Color.rgb(0x35, 0x46, 0x5E);
    public static final int BODY_LABEL = Color.rgb(0xE8, 0xE8, 0xFF);

    private SkyPalette() { }
}
