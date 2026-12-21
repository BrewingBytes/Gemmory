# January 2027 daily drops

Built-in OpenAI ImageGen produced the five PNG sheets on 2026-12-21. January 1–5 are live from 2026-12-a. This batch covers January 6–31.

The public-domain paintings that were planned as January drops are now gallery collections in `../2026-12-c/`. They
have no dates, so they never take a daily slot.

## Rules followed

- One drop per date, counting what is already published (`publishPictureBatch` refuses a second drop on a date).
- Friday to Sunday drops are Big; Monday to Thursday are Medium (2026-12-a's rhythm).
- **Mystery Friday:** 01-08, 01-15, 01-22 and 01-29 are mystery drops, all from the fantasy sheet.
- No event: an event needs 7 drops on consecutive dates plus an exclusive, and none is planned here (see `../2026-12-c/sheets.md`).
- 30 tiles, 26 used. The 4 reserves are spare subjects with no row: use one if a tile has to be thrown out.
- Every prompt is the fixed text of `../../prompts/sheet-2x3.md` (or `sheet-2x3-mandala.md`) with only the theme,
  the six subjects and the frame filled in, so the provenance rows stay true.

## Calendar

| Date | Day | Id | Title | Size | Sheet, tile | |
|---|---|---|---|---|---|---|
| 2027-01-06 | Wed | `snowflake-mandala` | Snowflake Mandala | `medium-1:1` | `jan-mandalas.png` 1 |  |
| 2027-01-07 | Thu | `pets-corgi-stove` | Corgi by the Stove | `medium-1:1` | `jan-pets.png` 1 |  |
| 2027-01-08 | Fri | `fantasy-sky-whale` | Whale among the Stars | `big-3:4` | `jan-fantasy.png` 1 | mystery |
| 2027-01-09 | Sat | `travel-fishing-village` | Northern Fishing Village | `big-4:3` | `jan-travel.png` 1 |  |
| 2027-01-10 | Sun | `nature-frosted-oak` | Frosted Oak at Sunrise | `big-4:3` | `jan-nature.png` 1 |  |
| 2027-01-11 | Mon | `pets-yarn-kitten` | Kitten in the Yarn Basket | `medium-1:1` | `jan-pets.png` 2 |  |
| 2027-01-12 | Tue | `aurora-mandala` | Aurora Mandala | `medium-1:1` | `jan-mandalas.png` 2 |  |
| 2027-01-13 | Wed | `nature-kingfisher` | Kingfisher on a Frosted Reed | `medium-4:3` | `jan-nature.png` 2 |  |
| 2027-01-14 | Thu | `travel-lantern-canal` | Lantern Canal at Dusk | `medium-4:3` | `jan-travel.png` 2 |  |
| 2027-01-15 | Fri | `fantasy-crystal-cave` | Crystal Cave | `big-3:4` | `jan-fantasy.png` 2 | mystery |
| 2027-01-16 | Sat | `pets-lop-rabbit` | Lop-Eared Rabbit | `big-1:1` | `jan-pets.png` 3 |  |
| 2027-01-17 | Sun | `nature-mountain-lake` | Snowy Mountain Lake | `big-4:3` | `jan-nature.png` 3 |  |
| 2027-01-18 | Mon | `pinecone-mandala` | Pinecone Mandala | `medium-1:1` | `jan-mandalas.png` 3 |  |
| 2027-01-19 | Tue | `travel-desert-caravan` | Desert Caravan | `medium-4:3` | `jan-travel.png` 3 |  |
| 2027-01-20 | Wed | `pets-budgies-window` | Budgies at the Window | `medium-1:1` | `jan-pets.png` 4 |  |
| 2027-01-21 | Thu | `fantasy-mossy-arch` | The Mossy Archway | `medium-3:4` | `jan-fantasy.png` 3 |  |
| 2027-01-22 | Fri | `fantasy-floating-island` | The Floating Island | `big-3:4` | `jan-fantasy.png` 4 | mystery |
| 2027-01-23 | Sat | `travel-balloon-valley` | Balloon over the Valley | `big-4:3` | `jan-travel.png` 4 |  |
| 2027-01-24 | Sun | `travel-carved-gate` | The Carved Wooden Gate | `big-4:3` | `jan-travel.png` 5 |  |
| 2027-01-25 | Mon | `pets-sleepy-pug` | Sleepy Pug | `medium-1:1` | `jan-pets.png` 5 |  |
| 2027-01-26 | Tue | `frost-fern-mandala` | Frost Fern Mandala | `medium-1:1` | `jan-mandalas.png` 4 |  |
| 2027-01-27 | Wed | `nature-birch-shadows` | Birch Forest Shadows | `medium-4:3` | `jan-nature.png` 4 |  |
| 2027-01-28 | Thu | `travel-rice-terraces` | Rice Terraces in Mist | `medium-4:3` | `jan-travel.png` 6 |  |
| 2027-01-29 | Fri | `fantasy-mushroom-cottage` | Mushroom Cottage | `big-3:4` | `jan-fantasy.png` 5 | mystery |
| 2027-01-30 | Sat | `moonlight-mandala` | Moonlight Mandala | `big-1:1` | `jan-mandalas.png` 5 |  |
| 2027-01-31 | Sun | `pets-black-cat-snow` | Black Cat and Snowflakes | `big-1:1` | `jan-pets.png` 6 |  |

## Pending review

1. Founder review remains pending for all 26 review PNGs. Only the founder should approve each row.
2. Publish by **2026-12-29**: the Drop calendar check fails when fewer than 7 days of drops are left (January 5 is the
   last date published now).

## The prompts

### jan-mandalas.png (square tiles, `prompts/sheet-2x3-mandala.md`)

- tile 1: 2027-01-06 `snowflake-mandala`
- tile 2: 2027-01-12 `aurora-mandala`
- tile 3: 2027-01-18 `pinecone-mandala`
- tile 4: 2027-01-26 `frost-fern-mandala`
- tile 5: 2027-01-30 `moonlight-mandala`
- tile 6: reserve (`winter-berry-mandala`, Winter Berry Mandala), no row

```text
Create one 1536×1024 landscape image: a sheet of exactly 6 separate pictures arranged in a grid of 3 columns and 2 rows, with a plain
pure-white gutter about 24 pixels wide between the pictures and around the outside. Every picture fills its own
cell edge to edge; nothing crosses a gutter, and the gutters stay completely empty (no borders, shadows, captions,
numbers or frames).

Theme: "winter mandalas: frost, snow and long nights".
The six pictures, in reading order (left to right, then top to bottom):
1. a snowflake mandala of six-fold icy-blue and white crystal arms on a deep navy background
2. an aurora mandala of flowing green, teal and violet rings on a dark night-blue background
3. a pinecone mandala of overlapping warm brown and amber scales on a deep forest-green background
4. a frost-fern mandala of feathery silver-white frost patterns on a pale steel-blue background
5. a moonlight mandala of soft silver, pearl and lavender petals around a pale moon-like center on a midnight-blue background
6. a winter berry mandala of deep red berries and dark green leaves in rings on a warm golden background

Style for all six: one large, perfectly symmetric decorative mandala centered in each picture, filling most of a square
frame, with bold, clearly separated color areas (petals, rings and rays you can tell apart), smooth gradients inside
each shape and no tiny fine-line detail; a calm, harmonious palette; a full-color background behind each mandala (a
deep or soft color, never white or empty). Purely ornamental pattern for adults to relax with.

Do not include: any text, letters, numbers or script; religious or spiritual symbols or figures of any faith; any
person, face, logo or brand; cartoon mascots, toy or nursery styles, or anything aimed at children; violence, fear,
nudity, alcohol or drugs.
```

### jan-pets.png (square tiles, `prompts/sheet-2x3.md`)

- tile 1: 2027-01-07 `pets-corgi-stove`
- tile 2: 2027-01-11 `pets-yarn-kitten`
- tile 3: 2027-01-16 `pets-lop-rabbit`
- tile 4: 2027-01-20 `pets-budgies-window`
- tile 5: 2027-01-25 `pets-sleepy-pug`
- tile 6: 2027-01-31 `pets-black-cat-snow`

```text
Create one 1536×1024 landscape image: a sheet of exactly 6 separate pictures arranged in a grid of 3 columns and 2 rows, with a plain
pure-white gutter about 24 pixels wide between the pictures and around the outside. Every picture fills its own
cell edge to edge; nothing crosses a gutter, and the gutters stay completely empty (no borders, shadows, captions,
numbers or frames).

Theme: "cozy pets indoors on a winter day".
The six pictures, in reading order (left to right, then top to bottom):
1. a corgi curled up on a plaid blanket beside a warm wood stove
2. a ginger kitten playing with a ball of yarn in a wicker basket
3. a lop-eared rabbit nibbling hay next to a frosty window
4. two budgies perched together on a branch by a sunny winter window
5. a sleepy pug resting on a velvet armchair under a warm lamp
6. a black cat on a windowsill watching snowflakes fall outside at dusk

Style for all six: a painterly, softly lit scene for adults to relax with; a calm, harmonious palette of a few clear
color areas (large shapes, gentle gradients, not busy fine detail); one clear subject per picture; full-color
backgrounds (no white or empty backgrounds inside a picture). Compose each picture for a square frame, keeping the
subject away from the edges.

Do not include: any text, letters or numbers; any real or recognizable person (faces turned away or at a distance are
fine); logos, brands or recognizable products, vehicles or buildings; characters from films, games or books; cartoon
mascots, toy or nursery styles, or anything aimed at children; violence, fear, nudity, alcohol or drugs.
```

### jan-nature.png (landscape 4:3 tiles, `prompts/sheet-2x3.md`)

- tile 1: 2027-01-10 `nature-frosted-oak`
- tile 2: 2027-01-13 `nature-kingfisher`
- tile 3: 2027-01-17 `nature-mountain-lake`
- tile 4: 2027-01-27 `nature-birch-shadows`
- tile 5: reserve (`nature-misty-elk`, Elk in the Mist), no row
- tile 6: reserve (`nature-cardinals`, Cardinals on a Pine Branch), no row

```text
Create one 1024×1024 square image: a sheet of exactly 6 separate pictures arranged in a grid of 2 columns and 3 rows, with a plain
pure-white gutter about 24 pixels wide between the pictures and around the outside. Every picture fills its own
cell edge to edge; nothing crosses a gutter, and the gutters stay completely empty (no borders, shadows, captions,
numbers or frames).

Theme: "quiet wild nature in deep winter".
The six pictures, in reading order (left to right, then top to bottom):
1. a lone oak tree covered in frost in a meadow at sunrise
2. a kingfisher perched on a frosted reed above a dark stream
3. a still mountain lake under fresh snow with pine trees reflected in the water
4. a snowy birch forest with long blue shadows in low afternoon sun
5. an elk standing in a misty winter valley at dawn
6. two red cardinals on a snowy pine branch

Style for all six: a painterly, softly lit scene for adults to relax with; a calm, harmonious palette of a few clear
color areas (large shapes, gentle gradients, not busy fine detail); one clear subject per picture; full-color
backgrounds (no white or empty backgrounds inside a picture). Compose each picture for a landscape 4:3 frame, keeping the
subject away from the edges.

Do not include: any text, letters or numbers; any real or recognizable person (faces turned away or at a distance are
fine); logos, brands or recognizable products, vehicles or buildings; characters from films, games or books; cartoon
mascots, toy or nursery styles, or anything aimed at children; violence, fear, nudity, alcohol or drugs.
```

### jan-travel.png (landscape 4:3 tiles, `prompts/sheet-2x3.md`)

- tile 1: 2027-01-09 `travel-fishing-village`
- tile 2: 2027-01-14 `travel-lantern-canal`
- tile 3: 2027-01-19 `travel-desert-caravan`
- tile 4: 2027-01-23 `travel-balloon-valley`
- tile 5: 2027-01-24 `travel-carved-gate`
- tile 6: 2027-01-28 `travel-rice-terraces`

```text
Create one 1024×1024 square image: a sheet of exactly 6 separate pictures arranged in a grid of 2 columns and 3 rows, with a plain
pure-white gutter about 24 pixels wide between the pictures and around the outside. Every picture fills its own
cell edge to edge; nothing crosses a gutter, and the gutters stay completely empty (no borders, shadows, captions,
numbers or frames).

Theme: "a winter journey to faraway places".
The six pictures, in reading order (left to right, then top to bottom):
1. a colorful fishing village on a rocky northern coast with snow on the roofs
2. a quiet canal lit by paper lanterns with small wooden boats at dusk
3. a caravan of camels crossing golden dunes at sunset, the travelers seen from far away
4. a plain striped hot-air balloon drifting over a quiet valley at dawn
5. a tall carved wooden gate of a mountain village in the snow, in the traditional Maramureș folk style, with no inscriptions
6. terraced rice fields on a green hillside in morning mist

Style for all six: a painterly, softly lit scene for adults to relax with; a calm, harmonious palette of a few clear
color areas (large shapes, gentle gradients, not busy fine detail); one clear subject per picture; full-color
backgrounds (no white or empty backgrounds inside a picture). Compose each picture for a landscape 4:3 frame, keeping the
subject away from the edges.

Do not include: any text, letters or numbers; any real or recognizable person (faces turned away or at a distance are
fine); logos, brands or recognizable products, vehicles or buildings; characters from films, games or books; cartoon
mascots, toy or nursery styles, or anything aimed at children; violence, fear, nudity, alcohol or drugs.
```

### jan-fantasy.png (portrait 3:4 tiles, `prompts/sheet-2x3.md`)

- tile 1: 2027-01-08 `fantasy-sky-whale`
- tile 2: 2027-01-15 `fantasy-crystal-cave`
- tile 3: 2027-01-21 `fantasy-mossy-arch`
- tile 4: 2027-01-22 `fantasy-floating-island`
- tile 5: 2027-01-29 `fantasy-mushroom-cottage`
- tile 6: reserve (`fantasy-sleeping-dragon`, The Sleeping Dragon), no row

```text
Create one 1024×1024 square image: a sheet of exactly 6 separate pictures arranged in a grid of 3 columns and 2 rows, with a plain
pure-white gutter about 24 pixels wide between the pictures and around the outside. Every picture fills its own
cell edge to edge; nothing crosses a gutter, and the gutters stay completely empty (no borders, shadows, captions,
numbers or frames).

Theme: "gentle fantasy worlds, calm and dreamlike".
The six pictures, in reading order (left to right, then top to bottom):
1. a whale swimming gently through a starry night sky above the clouds
2. a glowing crystal cave with a still underground pool
3. a mossy stone archway opening onto a softly glowing forest
4. a floating island with a waterfall pouring down into the clouds
5. a tiny cottage built into a giant mushroom in a moonlit forest
6. a small dragon asleep, curled around a pile of glowing crystals

Style for all six: a painterly, softly lit scene for adults to relax with; a calm, harmonious palette of a few clear
color areas (large shapes, gentle gradients, not busy fine detail); one clear subject per picture; full-color
backgrounds (no white or empty backgrounds inside a picture). Compose each picture for a portrait 3:4 frame, keeping the
subject away from the edges.

Do not include: any text, letters or numbers; any real or recognizable person (faces turned away or at a distance are
fine); logos, brands or recognizable products, vehicles or buildings; characters from films, games or books; cartoon
mascots, toy or nursery styles, or anything aimed at children; violence, fear, nudity, alcohol or drugs.
```
