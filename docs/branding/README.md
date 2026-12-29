# Brand assets

The Braindance brand kit: the "bd" mark, the wordmark, and their exports for every platform. SVGs are outlined, so no
font is needed. The kit was supplied by the repository owner as `braindance-brand.zip`.

| Folder | Contents | Used in |
| --- | --- | --- |
| `logo/svg`, `logo/png` | The mark and the wordmark, with and without the trail, and the lockups: compact (icon and name), masthead, and poster. The masthead and the poster are PNG only | `webApp`, README |
| `android/res`, `android/*.svg` | Adaptive launcher icons (foreground, monochrome, legacy) for every density | `androidApp` |
| `android/play-store` | Store icon (512) and feature graphic (1024 × 500) | Google Play |
| `ios` | App icon at 1024: standard, dark, and tinted | `iosApp` |
| `web` | Favicons, touch and app icons, maskable icon, link-preview image, and `site.webmanifest` | `webApp` |
| `social` | Avatars, with and without the d-pad backdrop, the X and Bluesky cover, the Reddit banners, and the YouTube banner | Social profiles |
| `marketing` | Banner without avatar space, and the GitHub social preview (1280 × 640) | README, repository settings |
| `banner` | Cover-wall social headers (3000 × 1000), straight and angled | Social profiles |
| `mascot/svg` | BD, the mascot, standing still and in its error pose with the last frame held, for the dark and the light theme, and `scan-dark.svg` and `scan-light.svg`, a film strip of eight scan frames and then the still pose, for the web only. The themes differ only in the ground shadow. Drawn from the design canvas's Mascot board | `webApp`'s not-found pages, Home's development note and the panels of Releases and News |

### BD, the mascot

BD, short for Braindance, is a small field unit, half handheld console and half camcorder, with its feelings on a screen
for a face. It uses only the brand colors, flat, with one Ink outline, and works on Ink and on light surfaces. The web
app shows it where something is waiting, missing or new, and never twice on a screen: in the development note on Home,
in the panels of Releases and News, and on the not-found pages. In the app it never sits in a list, a button, a toast,
or over a cover. On a banner it stands on one, as [the print kit](#the-print-kit) says. Home's note can be closed, and
the panels leave when their pages get real content. The Android and iOS apps do not use it. The design guide lists its
poses and sizes under BD in [the product design guide](../design/README.md).

### BD's scan strip (web only)

`scan-*.svg` is one picture of nine frames side by side (the viewBox is 2160 × 265 for frames of 240 × 265), with no
style, script, id, link or animation inside, so every browser draws it as a still. The page shows it as an `<img>`
864 × 106 inside a 96 × 106 window with `overflow: hidden` and a top margin of -10 px, which leaves room for the signal
rings above the 96 px of layout, and slides it with its own stylesheet: eight steps in 1.28 s, three times, then it rests
on the ninth frame, the still pose, at `translateX(-768px)`. That is also where it stands with reduced motion, since the
page removes the animation. A phone shows `still-*.svg` instead and never fetches the strip. Keep the nine frames the
same width: a frame that moves the others breaks the 96 px step.

## Color

The brand is dark. Cyan, magenta, and yellow appear together only as the trail, in that order. Alone, yellow is only a
tag. On a light page, such as the app's light theme, the wordmark is the ink one, without the trail. The app's red and
digital green are status colors for the app's errors and successes. They never appear in the logo or its artwork.

| Name | Hex | Use |
| --- | --- | --- |
| Ink | `#0A0D14` | The ground of the logo and of every piece |
| White | `#F4F6FA` | Letters and main text |
| Cyan | `#22E4FF` | Trail, first step |
| Magenta | `#FF2E88` | Trail, second step |
| Yellow | `#FFEE0A` | Trail, third step, and tags |
| Grey | `#A9B1C2` | Secondary text and strap lines |
| Navy | `#202A45` | The avatar's d-pad and button, and BD's shadow |
| Surface | `#12161F` | Cards |
| Control | `#1B202B` | Icon tiles and buttons |
| Line | `#262C39` | Rules, outlines, and the halftone corner |
| App red | `#FF7A7A` dark, `#C42B3A` light | Errors and destructive actions in the app |
| Digital green | `#009F6B` | Success in the app, in both themes |

## Type and the Echo trail

Everything is set in Poppins.

| Part | Style |
| --- | --- |
| Poster headline | Bold italic capitals, letter spacing −4%, line height 0.94 |
| Title and heading | Bold, letter spacing −3% |
| Strap line | SemiBold 12, capitals, letter spacing 16% |
| Tag and numeral | Bold italic. Tags are capitals at 11 |
| Body | Regular 15, line height 1.6 |

The trail is three flat copies behind the white letters: cyan, then magenta, then yellow, each moved down and right by
1/24 of the font size. On a poster headline the step is 1/21. No blur, glow, gradient, or gaps.

The trail belongs to the logo and to the last line of a poster headline. A piece has one of them, never both.

## Using the logo

- The logo is upright Poppins Bold. Never slant it or set it in italic.
- Keep clear space of half the mark's height on every side.
- Smallest sizes: mark 24 px wide, wordmark 120 px wide. At 48 px and under, `mark-small-on-ink` has a deeper trail that
  survives small sizes. The favicons and the web app's narrow header use the regular trail on an Ink tile, like the
  touch and app icons, so the holes in the letters stay open.
- Place the logo on Ink or a very dark, flat color. On light or busy backgrounds, put it on an Ink tile, or use
  `wordmark-ink`.
- Where only one color is possible, use `mark-white` / `wordmark-white` or `mark-ink` / `wordmark-ink`, without the
  trail. Do not show the logo in white where the trail is possible.
- The d-pad and button backdrop is for the social avatar only. In app icons the mark is 72% of the visible icon.
- Do not reorder or recolor the trail, split it, add effects, rotate, skew, or stretch the logo, or retype the wordmark.
- Do not set the logo beside an echoed headline. There the name line is the address, braindancegg.com, in plain white.
- Do not stand BD beside the logo or lock them up together.

## The print kit

Banners, previews, and lockups are built from the app's own parts.

- **Strap line and rule:** opens a piece and says in a few words what it is.
- **Poster headline:** the tagline, "Find what to play next." Two lines on wide pieces, three on taller ones, with the
  trail on the last line only.
- **Tags:** slanted 12.5 degrees. Yellow stands out, an outline is quiet, and Ink sits on pictures.
- **Numerals:** a number that stands alone is bold italic. Ranks have two digits.
- **Staircase:** covers at their full ratio with 8 px corners and a rank tag, each lower than the one before. At 176 px
  wide they are 20 px apart and step down 36 px. Scale the three numbers together. Covers are never lifted.
- **Halftone corner:** dots in the line color that fade out from one corner, behind the covers. One in a piece.
- **Masthead:** the wordmark with its trail as the hero, under the tagline as a strap line. No echoed headline with it.
- **BD:** stands on the top edge of a cover, mid-hop, with a tick on the screen. One in a piece.

## Banners and previews

A banner opens with the strap line "Game tracker". The poster headline follows, then the staircase with BD on a whole
cover. The foot holds braindancegg.com in white and the platforms as outline tags. The files differ in these ways:

| File | Layout |
| --- | --- |
| `social/cover-1500x500.png` | Covers on the left, above the profile picture. Keep what matters inside x 165 to 1335 and y 60 to 440, because X shows only the middle 1,250 px |
| `marketing/banner-1600x500.png` | Headline on the left, no space for an avatar |
| `social/youtube-banner-2560x1440.png` | One picture for three screens. A desktop shows the middle 2560 × 423 and a phone the middle 1546 × 423, so "Play next.", the address, the platforms, and the first cover sit there. Only a TV shows the strap line, "Find what to", and the shelf of nine covers |
| `web/og-image-1200x630.png` | Headline on three lines |
| `android/play-store/feature-graphic-1024x500.png` | Headline on three lines. No platform tags, because a store graphic should not name other platforms |
| `marketing/github-social-preview-1280x640.png` | Masthead with the staircase and the repository's address |
| `social/cover-1080×128-reddit.png`, `social/cover-1080×128-mobile-reddit.png` | Wordmark with a row of covers |

`cover-3000x1000` and `banner-3200x1000` are the same pictures at twice the size, and the two Reddit files are stored at
twice the size in their names. The link preview is also `webApp/src/jsMain/resources/og-image.png`. Keep the two files
the same.

## In the product

The kit sets the identity, and the app translates it for everyday use, so it stays calm: neutral surfaces, plain
Poppins, covers in full color, and the trail only on a view's main action, on what you picked, and, on the web, on a
cover while you point at it. The rules, tokens, and components are in the [product design guide](../design/README.md).

Source and permissions are recorded in [artwork and branding notices](../../THIRD_PARTY_NOTICES.md#artwork-and-branding).
