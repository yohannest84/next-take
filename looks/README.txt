Next Take 17-point 3D color tables
SPDX-License-Identifier: CC0-1.0

These original .cube files are dedicated to the public domain under CC0 1.0.
https://creativecommons.org/publicdomain/zero/1.0/

Clean is the neutral table. Honey warms the image, Fjord cools the
shadows, Silver is monochrome, and Print reduces contrast.

The complete 105-table release pack contains Originals plus 10 looks each
in Portrait, Studio, Cinema, Film, Daylight, Coast, Night, Pastel, Bold
and Mono. The repository keeps the first five tables here. All 105 can
be regenerated with tests/ExportLooks.java and the camera source.

They use normalized, display-referred SDR RGB, red changing fastest.
These are creative looks, not log conversion or HDR transforms.
They match the tables used by the camera. To avoid double grading,
use Clean while recording if you plan to apply a look in post.
