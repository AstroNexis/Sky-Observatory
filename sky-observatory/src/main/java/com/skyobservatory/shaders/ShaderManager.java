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

package com.skyobservatory.shaders;

import android.opengl.GLES30;

public final class ShaderManager {

    // Sky dome
    public final int skyProgram;
    public final int skyMvp;
    public final int skyTex;

    // Cardinal / grid / line tinted pass
    public final int cardinalProgram;
    public final int cardMvp;
    public final int cardTex;
    public final int cardColor;

    // Texture-free grid and constellation lines
    public final int lineProgram;
    public final int lineMvp;
    public final int lineColor;

    // Soft, texture-free star sprites
    public final int starProgram;
    public final int starMvp;
    public final int starBrightColor;
    public final int starFaintColor;
    public final int starGlowColor;

    // Celestial body (textured sphere)
    public final int bodyProgram;
    public final int bodyMvp;
    public final int bodyTex;

    // Moon body (textured sphere with sun-direction illumination for phases)
    public final int moonProgram;
    public final int moonMvp;
    public final int moonModel;
    public final int moonTex;
    public final int moonSunDir;

    // Camera-facing billboard label
    public final int labelProgram;
    /** NDC xy position of the projected parent body centre. */
    public final int labelNdcCenter;
    /** Downward shift from body centre in NDC units (negative value). */
    public final int labelNdcOffsetY;
    /** Half-width of the label quad in NDC units. */
    public final int labelNdcHalfW;
    /** Half-height of the label quad in NDC units. */
    public final int labelNdcHalfH;
    /** Screen roll in radians applied to label quads. */
    public final int labelRoll;
    /** Viewport width / height, used to rotate labels without shearing. */
    public final int labelAspect;
    public final int labelTex;

    // Horizon glow ring
    public final int horizonProgram;
    public final int horizonMvp;
    public final int horizonColor;

    // Saturn ring
    public final int ringProgram;
    public final int ringMvp;
    public final int ringTex;

    public ShaderManager() {
        skyProgram     = ShaderLoader.createProgram(ShaderSources.SKY_VERTEX,      ShaderSources.SKY_FRAGMENT);
        cardinalProgram = ShaderLoader.createProgram(ShaderSources.CARDINAL_VERTEX, ShaderSources.CARDINAL_FRAGMENT);
        lineProgram    = ShaderLoader.createProgram(ShaderSources.LINE_VERTEX, ShaderSources.LINE_FRAGMENT);
        starProgram    = ShaderLoader.createProgram(ShaderSources.STAR_VERTEX, ShaderSources.STAR_FRAGMENT);
        bodyProgram    = ShaderLoader.createProgram(ShaderSources.BODY_VERTEX,      ShaderSources.BODY_FRAGMENT);
        moonProgram    = ShaderLoader.createProgram(ShaderSources.MOON_VERTEX,     ShaderSources.MOON_FRAGMENT);
        labelProgram   = ShaderLoader.createProgram(ShaderSources.LABEL_VERTEX,     ShaderSources.LABEL_FRAGMENT);
        horizonProgram = ShaderLoader.createProgram(ShaderSources.HORIZON_VERTEX,   ShaderSources.HORIZON_FRAGMENT);
        ringProgram    = ShaderLoader.createProgram(ShaderSources.RING_VERTEX,      ShaderSources.RING_FRAGMENT);

        skyMvp  = GLES30.glGetUniformLocation(skyProgram,  "uMvpMatrix");
        skyTex  = GLES30.glGetUniformLocation(skyProgram,  "uTexture");

        cardMvp   = GLES30.glGetUniformLocation(cardinalProgram, "uMvpMatrix");
        cardTex   = GLES30.glGetUniformLocation(cardinalProgram, "uTexture");
        cardColor = GLES30.glGetUniformLocation(cardinalProgram, "uColor");

        lineMvp = GLES30.glGetUniformLocation(lineProgram, "uMvpMatrix");
        lineColor = GLES30.glGetUniformLocation(lineProgram, "uColor");

        starMvp = GLES30.glGetUniformLocation(starProgram, "uMvpMatrix");
        starBrightColor = GLES30.glGetUniformLocation(starProgram, "uBrightColor");
        starFaintColor = GLES30.glGetUniformLocation(starProgram, "uFaintColor");
        starGlowColor = GLES30.glGetUniformLocation(starProgram, "uGlowColor");

        bodyMvp = GLES30.glGetUniformLocation(bodyProgram, "uMvpMatrix");
        bodyTex = GLES30.glGetUniformLocation(bodyProgram, "uTexture");

        moonMvp    = GLES30.glGetUniformLocation(moonProgram, "uMvpMatrix");
        moonModel  = GLES30.glGetUniformLocation(moonProgram, "uModelMatrix");
        moonTex    = GLES30.glGetUniformLocation(moonProgram, "uTexture");
        moonSunDir = GLES30.glGetUniformLocation(moonProgram, "uSunDirection");

        labelNdcCenter  = GLES30.glGetUniformLocation(labelProgram, "uNdcCenter");
        labelNdcOffsetY = GLES30.glGetUniformLocation(labelProgram, "uNdcOffsetY");
        labelNdcHalfW   = GLES30.glGetUniformLocation(labelProgram, "uNdcHalfW");
        labelNdcHalfH   = GLES30.glGetUniformLocation(labelProgram, "uNdcHalfH");
        labelRoll       = GLES30.glGetUniformLocation(labelProgram, "uRoll");
        labelAspect     = GLES30.glGetUniformLocation(labelProgram, "uAspect");
        labelTex        = GLES30.glGetUniformLocation(labelProgram, "uTexture");

        horizonMvp   = GLES30.glGetUniformLocation(horizonProgram, "uMvpMatrix");
        horizonColor = GLES30.glGetUniformLocation(horizonProgram, "uColor");

        ringMvp = GLES30.glGetUniformLocation(ringProgram, "uMvpMatrix");
        ringTex = GLES30.glGetUniformLocation(ringProgram, "uTexture");
    }

    }
