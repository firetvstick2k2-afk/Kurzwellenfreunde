The HF Bandmonitor Android port is based on the HF Bandmonitor implementation in:
https://github.com/firetvstick2k2-afk/ats-mini-dev

The upstream project is distributed under the MIT License. The original copyright
notice and license terms are reproduced below.

MIT License

Copyright (c) 2025 ESP32-SI4732 Radio

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.


## VHF / UHF / UKW DX data
- WSPR.live / WSPRnet, https://wspr.live/ — noncommercial free-access research/projects only; aggregated six-hour European spot counts, not guaranteed propagation.
- Andrew Rodland KC2G, GIRO participating ionosondes and INGV/eSWua, https://prop.kc2g.com/acknowledgments/ — live ionosonde soundings; derived illustrative 2000-km Es MUF estimates; noncommercial use with attribution; source credits retained.
- Open-Meteo (https://open-meteo.com/), weather model data CC BY 4.0 (https://creativecommons.org/licenses/by/4.0/); free API noncommercial, see https://open-meteo.com/en/terms. Derived radio refractivity and gradients are our calculations, not a forecast supplied by Open-Meteo.
- Scientific references: ITU-R P.453-14 https://www.itu.int/rec/R-REC-P.453/en and ANFR PROPEX https://data.anfr.fr/propex_documentation_en.

## Natural Earth – Offline-Weltkarte
Made with Natural Earth. 1:110m Land polygons from the official [v5.1.2 repository export](https://github.com/nvkelso/natural-earth-vector/blob/v5.1.2/geojson/ne_110m_land.geojson), source SHA-256 `9e0729ee253ca7d7a5c4ae9395fb1902264c5377c52e224d13dd85010e2835d9`. [Public-domain terms](https://www.naturalearthdata.com/about/terms-of-use/). The app uses coordinate quantization to tenths of degrees and exterior rings only (127 rings, 5,070 points); no third-party tile requests, logos or political boundaries. Credit displayed in map.
