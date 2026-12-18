# Astronomical catalog data

The Android sample bundles an 8,870-star naked-eye subset and definitions for
all 88 IAU constellations. Data files are in `api/src/main/assets/`; calculations
and coordinate conversions stay in the API/engine modules, not the renderer.

## Stars

`bright-stars.tsv` is a filtered subset of HYG v4.4
([catalog home](https://codeberg.org/astronexus/hyg), source file
`data/hyg/CURRENT/hyg_v44.csv.gz`). It keeps rows with a Hipparcos identifier and
apparent visual magnitude `V <= 6.5`, and includes the HIP identifier, proper or
Bayer/Flamsteed name, ICRS coordinates, proper motion, and apparent V magnitude.
HYG stores right ascension in hours; the bundled TSV converts it to degrees.
HYG documents its coordinates as epoch/equinox J2000.0 and proper motions in
milliarcseconds per year. The subset contains **8,870 stars**. Proper motions
that are blank in the source remain unavailable; the engine applies zero motion
only for that missing component.

HYG v4.4 combines Hipparcos, Yale Bright Star, and Gliese catalog data and
includes post-release astrometric corrections documented by its maintainer.
The source dataset is licensed CC BY-SA 4.0. The filtered TSV remains under that
license; attribution and license terms are included here and in the project
distribution. This data license applies to the dataset, not to the surrounding
Apache-2.0 source code.

Gaia DR3 was not bundled. Its astrometry is referenced to J2016.0 and Gaia
provides much broader coverage, but ESA Space Science Archive data are
distributed under CC BY-NC 3.0 IGO; ESA requires a separate licence request
before commercial use. Hipparcos is likewise CC BY-NC 3.0 IGO. HYG v4.4 is the
redistributable alternative selected for this release. In consequence, the
bundled subset is not a Gaia DR3 catalog, is limited to HIP-identified stars,
and does not include every very bright source or a complete astrometric error
model. The HYG v4.4 source gzip object has SHA-256
`00b349893b9a53106dd488d8371e8d2fa586043e500bb3cdb8bff3931682197d`.

## Constellations

`constellations.tsv`, `constellation-boundaries.tsv`, and
`constellation-lines.tsv` are derived from the d3-celestial constellation
GeoJSON data at commit
[`7e720a3de062059d4c5400a379146a601d9010e0`](https://github.com/ofrohn/d3-celestial/tree/7e720a3de062059d4c5400a379146a601d9010e0/data).
The data provides the 88 IAU names, J2000 boundary polygons, label anchors, and
traditional line figures as separate geometries. Serpens' two disjoint regions
are retained as two polygons under its single IAU abbreviation. The boundary
reference is Delporte's IAU system and Roman's CDS catalog VI/42 (1987); the CDS
table is expressed in B1875 coordinates, while the bundled polygons are in
J2000 coordinates. Boundaries identify the IAU constellation area; the line
figures are traditional chart patterns, not official IAU definitions.

The d3-celestial data is distributed under the BSD 3-Clause license. Its
complete copyright notice, conditions, and disclaimer are included in the
Android asset bundle as `D3-CELESTIAL-LICENSE.txt`. HYG's license notice is
included as `HYG-LICENSE.txt`; both attributions are in
`THIRD_PARTY_NOTICES.txt`.

The official IAU list recognizes 88 constellations but does not define one
mandatory stick figure for each. The app preserves the separate line data
source and does not infer constellation membership from those figures.

## Coordinate and rendering notes

HYG positions are propagated from their catalog epoch using the supplied
proper-motion components, then precessed to the mean equator of date with the
IAU 1976 precession model. Horizontal coordinates use local sidereal time with
the supplied TT Julian date as an approximation to UT1; no atmospheric
refraction or observer parallax is applied to distant stars. These limits
matter most for high-precision work and near the horizon.

The engine classifies stars against the J2000 constellation boundary polygons.
The Android renderer batches star symbols into one mesh and maps apparent
magnitude to symbol diameter with the astronomical flux relation
`diameter proportional to 10^(-0.2 V)`, with a small minimum symbol size for
screen visibility. Line figures and names are projected by the engine and
consumed by the renderer as snapshot data.

## Attribution

* HYG v4.4, CC BY-SA 4.0: David Nash / Astronexus, incorporating Hipparcos,
  Yale Bright Star Catalog, and Gliese catalog material. The bundled subset is
  filtered to HIP entries with `V <= 6.5`.
* d3-celestial constellation geometry, BSD 3-Clause: Olaf Frohn, commit
  `7e720a3de062059d4c5400a379146a601d9010e0`.
* IAU constellation names and boundary reference: IAU; Delporte (1930);
  Roman, N. G. (1987), CDS/VizieR VI/42,
  [catalog record](https://vizier.cfa.harvard.edu/viz-bin/cat/VI/42).
* Gaia DR3 reference documentation and ESA archive terms were reviewed, but
  Gaia measurements are not redistributed in this release.
