# 2026-12-c: painting collections (Winter Light, Romanian Painters and three more)

28 public-domain paintings in five gallery collections, each with one keepsake. **They are not daily drops:** no row
has an `availableFrom`, so none of them takes a January date. Every January daily drop is an AI picture (01-01 to 01-05
published by 2026-12-a, 01-06 to 01-31 prepared in `../2026-12-d/`). Sources, reproduction rights and crops are in
[SOURCES.md](SOURCES.md). Nothing here is published or signed; every row is `contentChecked=no`.

| Collection | Id | Members (first one free) | Keepsake |
|---|---|---|---|
| Winter Light | `winter-light` | Sisley, Koekkoek, Caillebotte, van den Berghe, Pissarro (Montmartre), van der Neer, Pelouse | Durrie, *Red Schoolhouse in Snow* |
| Romanian Painters | `romanian-painters` | Luchian (*Anemones*), Luchian (*Cornflowers*), Andreescu, Luchian (*Chiajna*), Grigorescu, Luchian (*Tuzla*) | Luchian, *Carnations* |
| Flowers and Fruit | `flowers-and-fruit` | Heade (*Magnolias*), Fantin-Latour, Redon, Heade (*Apple Blossoms*) | Gauguin, *Teapot and Fruit* |
| Painted Animals | `painted-animals` | Bonheur, Degas, Cuyp | Dürer, *Young Hare* |
| Harbors and Gardens | `harbors-and-gardens` | Jongkind, Monet (*Antibes*), Pissarro (*Tuileries*) | Aivazovsky, *Ship by Moonlight* |

The first member of each collection is free (`locked=false`) and the rest are locked, as in 2026-12-b. Every title and
collection title has all 11 translations.

## What the app allows, and what that means here

- **No painting event.** A weekly event needs 7 drops on 7 consecutive dates plus one exclusive. Dating the Winter Light
  paintings would take seven daily slots from the AI drops, so Winter Light is a normal collection now, with the
  same keepsake (Durrie).
- **No mystery paintings.** A mystery picture must be a dated drop, so *Ship by Moonlight* and *Young Hare* lost the
  flag.
- **No scheduled release.** A picture without a date shows as soon as its catalog is published. Publishing is the only
  way to time a collection: for example, publish Romanian Painters on its own run before January 24 (Union Day).
- **Only two collection rows show in the gallery.** With no event running, the gallery shows a pinned glint, then the
  newest unfinished collection, then those completed in the last 7 days. The others are under "All collections". The
  order of `collections.csv` is the catalog order, so its last line (Winter Light) is the newest. Publishing all five
  at once leaves four of them in "All collections"; publishing them a week or so apart gives each one its turn.
- **Ids.** The 13 paintings that were `jan-*` are now `art-*` (the prefix of the published `art-*` paintings). Ids
  can't be changed after publishing, and these are no longer January drops. The `wl-*` and `ro-*` ids stay.

## Sheets

Montages of six scans with 24 px white gutters, so `publishPictureBatch` splits them the usual way. Tiles are
640×480 (4:3, 2 × 3), 560×560 (1:1, 3 × 2) and 480×640 (3:4, 3 × 2). Reserves are cleared works with no row
(listed in SOURCES.md).

| Sheet | Tiles |
|---|---|
| `january-1.png` (4:3) | Gauguin, Durrie, Heade, Aivazovsky, Jongkind, Bonheur |
| `winter-light-1.png` (4:3) | Koekkoek, Sisley, van der Neer, Caillebotte, Pelouse, van den Berghe |
| `january-2.png` (4:3) | Pissarro, *reserve: Inness*, Degas, Cuyp, Monet, *reserve: Andreescu, A Peeled Orange* |
| `romanian-painters.png` (4:3) | Andreescu, Luchian ×3, Grigorescu, Luchian (keepsake) |
| `squares.png` (1:1) | Luchian, Fantin-Latour, Dürer, *reserve: Luchian*, *reserve: Andreescu*, Pissarro |
| `tall.png` (3:4) | Redon, Heade, *reserves: Grigorescu, Luchian, Bosschaert, Monet* |

## Before publishing

1. Confirm the source, artist and license fields against SOURCES.md.
2. Look at every `shared/build/picture-batch/2026-12-c/<id>.review.png` and set `contentChecked=yes` row by row.
3. Publish the AI daily batch (`2026-12-d`) first: it has the 2026-12-29 deadline. The paintings have no deadline.
