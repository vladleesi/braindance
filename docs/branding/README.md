# Brand assets

The Braindance brand kit: the "bd" mark, the wordmark, and their exports for every platform. SVGs are outlined, so no
font is needed. The kit was supplied by the repository owner as `braindance-brand.zip`.

| Folder | Contents | Used in |
| --- | --- | --- |
| `logo/svg`, `logo/png` | The mark, the wordmark, and the lockups, with and without the trail | `webApp`, README |
| `android/res`, `android/*.svg` | Adaptive launcher icons (foreground, monochrome, legacy) for every density | `androidApp` |
| `android/play-store` | Store icon (512) and feature graphic (1024 × 500) | Google Play |
| `ios` | App icon at 1024: standard, dark, and tinted | `iosApp` |
| `web` | Favicons, touch and app icons, maskable icon, link-preview image, and `site.webmanifest` | `webApp` |
| `social` | Avatars, with and without the d-pad backdrop, and the X / Bluesky cover | Social profiles |
| `marketing` | Banner without avatar space, and the GitHub social preview (1280 × 640) | README, repository settings |
| `banner` | Cover-wall social headers (3000 × 1000), straight and angled | Social profiles |
| `mascot/svg` | BD, the mascot, standing still and in its error pose with the last frame held, for the dark and the light theme, and `scan-dark.svg` and `scan-light.svg`, a film strip of eight scan frames and then the still pose, for the web only. The themes differ only in the ground shadow. Drawn from the design canvas's Mascot board | `webApp`'s not-found pages, Home's development note and the panels of Releases and News |

### BD, the mascot (web only)

BD, short for Braindance, is a small field unit, half handheld console and half camcorder, with its feelings on a screen
for a face. It uses only the brand colors, flat, with one Ink outline, and works on Ink and on light surfaces. The web
app shows it where something is waiting, missing or new, and never twice on a screen: in the development note on Home,
in the panels of Releases and News, and on the not-found pages. It never sits in a list, a button, a toast, or over a
cover. Home's note can be closed, and the panels leave when their pages get real content. The Android and iOS apps do
not use it. The design guide lists its poses and sizes under BD in [the product design guide](../design/README.md).

### BD's scan strip (web only)

`scan-*.svg` is one picture of nine frames side by side (the viewBox is 2160 × 265 for frames of 240 × 265), with no
style, script, id, link or animation inside, so every browser draws it as a still. The page shows it as an `<img>`
864 × 106 inside a 96 × 106 window with `overflow: hidden` and a top margin of -10 px, which leaves room for the signal
rings above the 96 px of layout, and slides it with its own stylesheet: eight steps in 1.28 s, three times, then it rests
on the ninth frame, the still pose, at `translateX(-768px)`. That is also where it stands with reduced motion, since the
page removes the animation. A phone shows `still-*.svg` instead and never fetches the strip. Keep the nine frames the
same width: a frame that moves the others breaks the 96 px step.

## Color

The brand is dark only. Cyan, magenta, and yellow always appear together, in that order, as the trail. The app's red and
digital green are status colors for the app's errors and successes. They never appear in the logo or its artwork.

| Name | Hex | Use |
| --- | --- | --- |
| Ink | `#0A0D14` | Backgrounds |
| White | `#F4F6FA` | Letters and main text |
| Cyan | `#22E4FF` | Trail, first step |
| Magenta | `#FF2E88` | Trail, second step |
| Yellow | `#FFEE0A` | Trail, third step |
| Grey | `#A9B1C2` | Secondary text |
| Navy | `#202A45` | Background symbols |
| App red | `#FF7A7A` dark, `#C42B3A` light | Errors and destructive actions in the app |
| Digital green | `#009F6B` | Success in the app, in both themes |

## Type and the Echo trail

Poppins: Bold for the wordmark, logo, and headings (letter spacing about −3%), Medium for the tagline, Regular for
body text. Behind the white letters sit three flat copies, cyan, then magenta, then yellow, each moved down and right
by 1/24 of the font size. No blur, glow, gradient, or gaps.

## Using the logo

- Keep clear space of half the mark's height on every side.
- Smallest sizes: mark 24 px wide, wordmark 120 px wide. At 48 px and under, `mark-small-on-ink` has a deeper trail that
  survives small sizes. The favicons use the regular
  trail on an Ink tile, like the touch and app icons, so the letters' counters stay open. The app's collapsed desktop
  sidebar shows `mark-echo-on-ink` at 40 dp.
- Place the logo on Ink or a very dark, flat color. On light or busy backgrounds, put it on an Ink tile.
- Where only one color is possible, use `mark-white` / `wordmark-white` or `mark-ink` / `wordmark-ink`, without the
  trail.
- The d-pad and button backdrop is for the social avatar only. In app icons the mark is 72% of the visible icon.
- Do not reorder or recolor the trail, split it, add effects, rotate or stretch the logo, or retype the wordmark.

## In the product

The kit sets the identity, and the app translates it for everyday use, so it stays calm: neutral surfaces, plain Poppins, covers in
full color, and the trail only on a view's main action, on what you picked, and, on the web, on a cover while you
point at it. The rules, tokens, and components are in the [product design guide](../design/README.md).

Source and permissions are recorded in [artwork and branding notices](../../THIRD_PARTY_NOTICES.md#artwork-and-branding).
