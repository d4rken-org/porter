# Porter artwork

Icon, mascot and banner artwork by [Max Patchs](https://x.com/maxpatchs).

This artwork is not covered by the Apache License; see [NOTICE](../../NOTICE).

`icon.svg` is the neutral mascot without arms or legs. `mascot.svg` is the
neutral full-body mascot and `mascot-happy.svg` is the same body with a happy
expression, shown while Porter is running without restricted permissions.
`mascot-unhappy.svg` is the supplied `SVG Normal - Happy - Sad/sad full body.svg`, shown while Porter is
running with restricted permissions. All four preserve the supplied vector
artwork. `background.png` is the solid mint launcher background
(`#dcffee`) used by Porter; `background-compat.png` is the near-black
(`#060d20`) plate that gives the compatibility companion a distinguishable
launcher icon. `banner.png` is the supplied 1026 × 500 banner.

`monochrome.svg` is a derivative of `icon.svg` for themed launcher icons and
notifications. White becomes visible ink; black becomes transparent cutouts.
Keep its geometry in sync when changing the icon. Eyes, collar, hat band,
buttons and the key must remain distinguishable at small sizes.

`icon-compat.svg` is the supplied neutral puzzle mascot without arms or legs
(from the supplied Puzzle artwork: `SVG Normal - Happy - Sad/body no hands.svg`).
The puzzle piece distinguishes Porter Compatibility from Porter's key mascot.
Preserve the supplied vector geometry when updating this source.

`monochrome-compat.svg` derives from that same artwork: the body is white ink;
eyes, collar, hat band and buttons are black cutouts. The puzzle piece is white
with a black outline separating it from the body. Keep the pair in sync.
Apart from the puzzle piece, the mascot body shares its geometry with `icon.svg`
and `monochrome.svg`; a change to the shared body has to be made in both pairs.

Regenerate the checked-in Android and website images from the repository root:

```sh
uv run tools/update-artwork.py
```

The script pins Pillow and CairoSVG. CairoSVG also requires the system Cairo
library (for example, `libcairo2` on Debian/Ubuntu); rendering can vary slightly
between Cairo versions. Review generated images before committing them.

Adaptive layers use a 108dp canvas with the artwork inside the central 66dp
safe circle. The generator also produces legacy launcher icons, notification
artwork and an Android TV banner. The GitHub README and website share
`docs/assets/porter-banner.png` at its original size and aspect ratio.

## In-app mascot

The app draws the mascot from vector layers in `manager/src/main/res/drawable/porter_mascot_*.xml`.
Those files are the source of truth for the in-app mascot; the three mascot SVGs above stay as the
artist's reference. Every layer uses the same 430 × 430 viewport, which is the neutral mascot's
visible bounds centred in a square, and the app stacks them back to front:

1. `body`: head, antennas, suit, legs and the lowered arm, without cap, eyes, key or raised arm
2. `prop_*`: what the raised hand holds, `key` on ordinary days
3. `hand`: the raised arm, in front of the prop's grip around (71, 207)
4. `face_neutral`, `face_happy`, `face_unhappy`: the eyes, aligned to the one body
5. `hat_*`: `cap` on ordinary days, trimmed so its lower edge follows the dome, or a seasonal hat

Seasonal hats and props replace the cap and the key on their occasion days. Every hat, the cap
included, sits tilted over the right antenna. Its outer group turns it 30° about the dome's centre
(231.32, 200.91). Inside, a group scales the upright art about its base point and rests that point
4 units below the dome top (231.32, 70.43) for seasonal hats and 2 below it for the cap, so the
lower edge overlaps the head.
Hats stay inside the viewport and clear of both eyes in every mood, and the mascot keeps its size
on every day. Most hats are adapted from Butler's
(`app-common/src/main/res/drawable/mascot_hat_*.xml` in d4rken/butler) and keep Butler's path data
inside a group that stands them upright. New Year uses only the cone of Butler's party popper. The
April Fools jester cap is drawn for Porter and repeats the jester stick's three points and bells.
The props are drafts drawn for Porter. `tools/ci/test_artwork_assets.py` flattens every layer
through its groups and checks that it stays inside the viewport and that no hat overlaps an eye.
