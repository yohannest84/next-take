# Next Take LUT catalog

[Download all 105 tables](https://github.com/yohannest84/next-take/releases/download/v1.4.1/NextTake-LUTs-1.4.1.zip) · [User guide](guide.md) · [Back to Next Take](../README.md)

## On your phone

1. Tap **LUT** on the camera. Swipe the category row to reveal more groups.
2. Tap a portrait to apply a look. Hold a portrait to save it in **Favorites**, or hold it again to remove it.
3. Drag vertically on the LUT readout to browse looks or sideways to change strength. Hold the readout to reset to **Clean** at 100%.
4. Check the recording mode before filming. **Record look** writes the grade into the video. **Preview only** shows it in the viewfinder while keeping the saved recording free of the LUT.

Favorite names and recording mode persist between app launches. The active LUT and its strength reset when the camera activity is recreated. Hold a portrait to bookmark it for later.

## Compare looks

Each image uses the same fictional AI-generated presenter at 100% strength. These thumbnails are rendered from the camera tables. Lighting, white balance, exposure and your display will change the result.

[Originals](#originals) · [Portrait](#portrait) · [Studio](#studio) · [Cinema](#cinema) · [Film](#film) · [Daylight](#daylight) · [Coast](#coast) · [Night](#night) · [Pastel](#pastel) · [Bold](#bold) · [Mono](#mono)

### Originals

The first five tables. Clean is the reference for comparisons.

![Clean, Honey, Fjord, Silver, Print](grades/Originals.png)

### Portrait

Soft contrast and restrained shifts for faces. Try Soft Key at half strength for talking-head footage.

![Soft Key, Close Up, Velvet, Day Room, Porcelain, Cocoa, Bloom, Canvas, Natural, Bronze](grades/Portrait.png)

### Studio

Choose High Key for brighter midtones or Hard Key for deeper shadows.

![High Key, Crisp, Steel, Gallery, Strobe, Slate, Prime, Pearl, Hard Key, Ink](grades/Studio.png)

### Cinema

Split tones range from cool shadows and warm highlights in Scope to violet shadows in Nocturne.

![Scope, Dusk, Thriller, Block, Metro, Nocturne, Drama, Border, Horizon, Epic](grades/Cinema.png)

### Film

Faded blacks, shifted hues and nostalgic color. These tables change color and tone only. They do not add grain or optical effects.

![Negative, Slide, Super 8, Archive, Matinee, Classic, Expired, Lab, Memory, Halation](grades/Film.png)

### Daylight

Compare the warmer Sunbeam with the cooler, less saturated Overcast.

![Dawn, Noon, Sunbeam, Overcast, Orchard, Desert, Meadow, Sienna, Daybreak, Clear Air](grades/Daylight.png)

### Coast

Cool blues and greens, from subdued Salt to vivid Reef.

![Marine, Sea Foam, Lagoon, Arctic, Surf, Salt, Cove, Pacific, Drift, Reef](grades/Coast.png)

### Night

Strong color separation for mixed lighting. These looks can exaggerate noise in dark scenes.

![Neon, Violet, Aurora, Cobalt, Alley, Laser, Rose Bar, Afterglow, City, Midnight](grades/Night.png)

### Pastel

Lifted shadows, soft contrast and gentle tints.

![Lilac, Sorbet, Cloud, Peach, Petal, Powder, Pistachio, Silk, Candy, Haze](grades/Pastel.png)

### Bold

High saturation and pronounced hue shifts. Lower the strength for a subtler result.

![Pop, Electric, Cherry, Fire, Acid, Crush, Royal, Jungle, Cross, Punch](grades/Bold.png)

### Mono

Grayscale and tinted monochrome. Compare Graphite, Charcoal and Sepia on the same face.

![Graphite, Charcoal, Newsprint, Platinum, Sepia, Cyanotype, Selenium, Infrared, Carbon, Fog](grades/Mono.png)

## On desktop

Unzip the pack, then select the matching `.cube` file in a compatible editor. The folder and file names match the category and look names in Next Take. If you recorded with **Record look**, applying the same table again will double the effect.

The files are 17 × 17 × 17 creative 3D LUTs for normalized, display-referred SDR RGB. Red changes fastest. Convert log or HDR footage to the intended SDR space before applying a look. The tables are available under [CC0 1.0](../looks/README.txt).

## Import your own table

Tap **LUT → Import 3D .cube file** and select a UTF-8 file with 2–64 samples per dimension. The app also understands `DOMAIN_MIN` and `DOMAIN_MAX`. The custom entry lasts for the current session.
