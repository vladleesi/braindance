# Braindance product design

**Plain type, one echo.** Braindance is a game tracker for Android, iOS, and Web. The covers carry the color. Plain
Poppins, neutral surfaces, and spacing carry the hierarchy. The three-color trail marks the main action and the thing
you picked, and nothing else. This guide covers the app. The brand kit (logo, palette, usage) is in
[branding](../branding/README.md).

Follow this guide for any UI work. Token names below are the names in code: change a value in
`shared/.../ui/style` first, never in a screen. The web app is built with React and has a copy of the tokens as CSS
custom properties in `webApp/src/app/styles/tokens.css`. Change both together.

## Principles

1. **The covers are the colour.** Game art is loud. The interface stays neutral so it never competes.
2. **The trail is a signal.** It answers "what do I press?" or "what did I pick?". If it answers neither, remove it.
3. **Type carries the structure.** Size, weight, and space make the hierarchy, not color, boxes, or effects.
4. **One pattern per job.** One button family, one cover card, one list row, one way to say "coming soon". To add
   another, change this guide first.
5. **The same app everywhere.** Desktop, phone, dark, and light share components and rules. Only sizes change.
6. **Be honest about the product.** An unfinished feature says so next to its control. It is never greyed out.

## The trail

Three flat copies behind an element: cyan, magenta, yellow, in that order, each shifted down and right by the same
step. No blur, glow, gradient, or gap. Draw it with `Modifier.echoTrail(step, radius)` (`EchoTrail.kt`), which uses
`drawBehind`. Never use `shadow()`.

| Token | Offsets | Used for |
| --- | --- | --- |
| `Dimens.trailSm` | 2 / 4 / 6 dp | Primary button at rest |
| `Dimens.trailMd` | 3 / 6 / 9 dp | Hover: primary button (lifts 1 dp), cover card (lifts 3 dp). Selected theme preview |

**Where it lives**

- The primary button, one per screen or hero. Pressed, it slides 2 dp into the trail and the trail disappears. Leave
  `Dimens.buttonGap` (12 dp, `--bd-button-gap` on the web) between it and a button below or beside it: the trail
  reaches 6 dp, 9 dp on hover, so a smaller gap lets it touch the next button.
- The chosen theme. Static, with no hover change.
- Cover cards on hover and keyboard focus, desktop only. Never at rest, never on touch.
- The active navigation item: a three-stripe mark (`NavMarker`, 7 × 3 dp bars). The parent tab stays selected when
  a child screen opens. In the web header the mark spans the item: a 3 px bar in the text colour that ends in
  three 6 px blocks of cyan, magenta, and yellow. The web's bottom bar draws the short form under the label: 14 px of
  the text colour, then three 5 px blocks, with no gaps. The Android and iOS bottom bar keeps its three stripes.
- The logo.

The web header's avatar does not use the brand colours. While the account menu is open, and on Settings, it wears a
plain 2 px ring in the text colour with a 2 px gap, as the header design draws it. The keyboard focus ring then moves
out to 6 px so the two stay apart. The state is also in `aria-expanded` and `aria-current`.

**Where it never goes:** headings and text, secondary buttons, cards, tags, badges, data (bars, scores), icons, a
carousel's current item (use a 2 dp outline in the text color).

## Color

Neutrals do the work. Cyan alone is reserved for the keyboard focus ring (`focus`). Read colors through
`ui/style/Colors.kt` and pass them into draw code; do not hard-code them.

| Token | Dark | Light | Use |
| --- | --- | --- | --- |
| `canvas` | `#0A0D14` | `#F4F6FA` | Page background |
| `chrome` | `#070A10` | `#FFFFFF` | Bottom bar, rail |
| `chromeLine` | `#070A10` | `#E1E5EC` | The 1 dp edge of the chrome |
| `surface` | `#12161F` | `#FFFFFF` | Cards, panels. Filled, never outlined |
| `control` | `#1B202B` | `#E8EBF1` | Secondary buttons, chips, fields, tracks, hover rows |
| `line` | `#262C39` | `#D5DAE3` | Outlines of tags and badges |
| `divider` | `#38404E` | `#C2C8D4` | Hairlines between rows and sections, a step stronger than `line` |
| `text` | `#F4F6FA` | `#0A0D14` | Text, icons, data bars |
| `textMuted` | `#A9B1C2` | `#586174` | Labels, meta |
| `inverse` / `inverseText` | `#F4F6FA` / `#0A0D14` | `#0A0D14` / `#F4F6FA` | Primary button, selected chip |
| `danger` / `onDanger` | `#FF7A7A` / `#0A0D14` | `#C42B3A` / `#FFFFFF` | Errors and destructive actions: field outline and message text, the Remove and Delete labels, the `DangerButton` fill and its label. The design's red, lighter on dark and deeper on light |
| `success` / `onSuccess` | `#009F6B` / `#0A0D14` | `#009F6B` / `#0A0D14` | What worked: a confirmation message with its check icon, a completed step, a success fill and its label. Digital green, the same in both themes |

**The hero is always Ink.** `hero` `#0A0D14`, `heroText` `#F4F6FA`, `heroTextMuted` `#A9B1C2`, `heroLine`
`#39414F`, and `heroControl` `#1B202B` are the same in both themes. Cover art stays in full color under an Ink
fade: on a computer a game's picture fades into Ink on its left (Ink at the edge, 85% at a quarter, 40% at half, clear
from 70%) and at its foot (clear to half its height, 70% at 80%, then Ink). On phones the picture fades into Ink from
the top down behind the title block (clear, 80% Ink 112 px down, then Ink), over the picture's own scrims. For hairlines inside the hero, `heroDivider` uses the
dark theme's `line`. In the light theme, the page below the hero uses the light palette. The web's Home banner is the
one exception: it follows the theme, as the Home banner pattern below describes.

**Status colors.** Error uses the design's red, `#FF7A7A` on dark and `#C42B3A` on light, and success uses digital
green `#009F6B` in both themes. Use no other red or green. Red passes 4.5:1 as text in both themes: 7.7 on Ink and 7.2
on `surface`, and 5.2 on the light page and 5.6 on white. Green passes on Ink and `surface` (5.7) but reaches only 3.1
on the light page, so there it needs an icon beside the text and belongs to messages, icons, outlines, and fills, not
long runs of body text. Labels on a fill are Ink on dark red (7.7) and white on light red (5.6), and Ink on green
(5.7). Never tell the states apart by color alone.

Trail colors: `trailCyan` `#22E4FF`, `trailMagenta` `#FF2E88`, `trailYellow` `#FFEE0A`. Never use one alone.
Body text is at least 4.5:1 on its ground in both themes; large text, icons, outlines, and the focus ring at least 3:1.

## Typography

Poppins only: Bold for headings, SemiBold for primary buttons and card titles, Medium for labels, Regular for body.
Headings use −2% to −3% letter spacing. Sentence case everywhere. Styles live in `ProductType` (`Typography.kt`) and are available as `productType`.

| Style | Desktop | Phone | Use |
| --- | --- | --- | --- |
| `displayLg` | 48 / 1.05 Bold (`gameTitleLong` 40 over 40 characters) | `gameTitleMobile` 26 (`gameTitleMobileLong` 20 over 40) | Game title |
| `display` | 44 / 1.1 Bold | `homeTitleMobile` 30 | Home headline |
| `title` | 32 Bold | `pageTitleMobile` 22 | Page title without a hero |
| `h2` | 22 / 1.3 Bold | `h2Mobile` 20 | Section heading |
| `h3` | 17 / 1.4 SemiBold | `h3Mobile` 16 | Card title |
| `body` | 16 / 1.7 | `bodyMobile` 15 / 1.65 | Overview text, at most 720 dp wide |
| `bodySmall` | 14 / 1.6 | 14 / 1.6 | Short supporting text under a title, such as the body of an empty or signed-out block |
| `label` | 14 Medium | 14 | Rows, fact values. Buttons use 15 (16 on phones) |
| `meta` | 13 Medium | 13 | Field labels, notes |
| `caption` | 12 | 12 | Fact labels, badges, cover meta |
| `score` | 28 Bold | `scoreMobile` 24 | A score number, with a caption under it |

## Layout

- **Grid.** `Dimens.pageMaxWidth` is 1920 dp, so content keeps scaling with the window up to that width. Side margin
  is 32 dp on desktop and 16 dp on phones. The Android and iOS app keeps 16 dp at every size (`pageGutter()`).
- **Two page widths.** Browse pages (Home, Discover, Game details) use the full page width. Reading and settings pages
  (Settings, legal) use one `Dimens.readableTextWidth` (720 dp) column, left-aligned to the same grid, so the title and
  back button never jump between pages. Use `Modifier.pageColumn(gutter)`.
- **Spacing steps.** `space1` 4, `space2` 8, `space3` 12, `space4` 16, `space5` 20, `space6` 24, `space8` 32,
  `space10` 40, `space12` 48, `space16` 64, `space18` 72 dp.
- **Home.** The banner puts its text and covers beside each other when they fit. The two widgets use columns below
  the banner on medium widths, stack on narrow widths, and sit beside the banner when the full desktop layout fits.
  Tablet widgets use the compact card row. Desktop widgets size to their description.
- **Rhythm.** 48 dp between sections on desktop, 40 dp on phones. 16 dp from a heading to its content. Cards pad 24 dp
  (20 dp on phones).
- **Chrome.** Phone bar `mobileAppBarHeight` 64 dp and a 5-item bottom bar. Tablets get the navigation rail in its
  place.
- **Web chrome.** From 768 px (48em at the default text size), a 72 px header holds the logo, the navigation, the
  search field, and the account menu, and a footer below every page holds what Braindance is, every
  page, the community and legal links, and the version. Narrower windows get a compact header and the bottom bar.
  Sign-in and focused steps, such as deleting the account, keep a minimal header and no footer. While the app is in
  alpha, the desktop header has a tag by the logo (WebHeader, WebDevStatus): one outlined, slanted word in `muted`,
  the text colour on hover, that opens the Roadmap page (`AlphaLabel.tsx`). The phone header has no room for it.
- **Web info pages.** About, Changelog, and Roadmap follow WebAbout, WebChangelog, WebRoadmap, and their WebM phone
  boards, styled in `components/about/about.css`. Three tabs link them, and each opens with an Ink hero that stays
  dark in both themes, so a primary button on it keeps the dark theme's light fill. Sections open with a spaced
  capitals strap, a rule, and the four colour squares (`Strap`). Numerals are large italic `muted` figures, and tags are
  slanted (`SlantTag`). A release strip draws one bar per release, the shown one yellow. Phones keep the four road
  steps in a row and name the current one under them, and pick a release from a bottom sheet. Android and iOS open
  these pages in an in-app browser.
- **Web breadcrumb.** A desktop page below the top level shows its trail in the same spot on every page: the first row
  of the page, 20 px under the header (`--bd-crumb-top`), at the page's left edge, 44 px tall. Render it only through
  `CrumbRow` in `Breadcrumb.tsx`, with any action for the row, such as Share, at its end. `CrumbRow` takes the
  page's top padding into account and a hero's padding is the same 20 px. Don't place a bare `Breadcrumb` or add
  spacing above the row. Phones show Back in its place.
- **Game details.** A main column (Overview, Media, Storyline and Related, Similar games) and a `detailsRailWidth`
  300 dp rail: Where to buy, Time to beat, About. On the web the rail stays in view while the main column scrolls: 24
  px under the header when it fits the window, and otherwise with its end 24 px above the window's bottom edge, once
  the page has scrolled it into view. Phones and the apps
  use one column: Overview, Media, Where to buy, Time to beat, About, Storyline and Related, Similar games. The media
  thumbnails sit beside the preview when its section is 880 px wide or more, and under it otherwise.
- **Control heights.** `controlSm` 36, `controlLg` 48 (regular buttons), `controlXl` 52 (phone primary button),
  `touchMin` 44 minimum for anything tappable. The pills of a game's hero row are 44 tall, the editions 36 (40 on
  phones), and the "+N more" pill 24.

## Shape

`CornerShapes` (`ui/style/CornerShapes.kt`): `thumbnail` 6 dp (`radiusSm`), `small` 8 dp for imagery (covers, media,
icon tiles), `row` 12 dp (`radiusLg`, hover rows, theme previews), `large` 16 dp (`radiusXl`, cards and panels), `pill`
for everything pressable or labelling. Icon buttons and the avatar are circles.

Cards use a `surface` fill. Tags and badges have a 1 dp `line` border and no fill. Unselected chips use a neutral fill.
The selected Related tab uses the inverse colors and a checkmark. The current edition is a ring and a heavier label on
the game page's hero. The trail marks the primary action of a screen, never the game page's white button.

## Patterns

**Buttons.** Buttons follow the current theme by default. Use `ButtonPalette.OnDarkBackground` for buttons over
artwork or another surface that stays dark in both themes.

**Game hero.** Ink in both themes. The picture (key art) starts right under the header, and its band places the cover
and the title. Its measures follow the hero scaling guide (`RefineHeroSpec`), by window width:

| Width | Band (and never over 58% of the window's height) | Cover | Reach into the band | Title (over 40 characters) | Side padding |
| --- | --- | --- | --- | --- | --- |
| Under 360 | 61.5% of the width, at least 200 | 96 × 128 | 80 | 22 (20) | 16 |
| 360 to the wide layout | 61.5% of the width, up to 300 | 112 × 149 | 80 | 26 (20) | 16 |
| Wide to 899 | 42%, 300 to 380 | 150 × 200 | 100 | 32 (26) | 24 |
| 900 to 1279 | 34%, 340 to 420 | 180 × 240 | 120 | 40 (32) | 32 |
| 1280 and up | 30.56%, 400 to 520 | 204 × 272 | 136 | 48 (40) | 40 |

The wide layout starts at 768 px on the web, where the whole web page leaves its phone layout, and at 600 dp in the
apps. The picture spans the band's width, up to 1920 px, when at least a third of it stays in view and it is enlarged
no more than 1.5 times, judged from the loaded file. Otherwise a wide layout shows it as a 16:9 picture against the
right edge, fading in over 200 px, and otherwise the hero closes up on plain Ink, as it does for a game without key art
or whose art fails to load: the cover is never the picture. Past 1920 px the picture is centred and fades out over
120 px at both ends. Cropped, its subject is taken to sit a third of the way down and centred, and goes 30% down the
band (35% on phones) and 60% across a full picture. The band's height comes from the window, never the content, so the
picture holds still while "+N more" opens a row, and the pills it opens fade in. No word sits on the bare picture. On a
wide layout the title block sits on a shade tied to its text: clear 80, 96 or 112 px above its first line (by the
classes above), 80% Ink at it, and Ink 16 px past its last, and the band's last 32 px fade to Ink under it. Phones keep
the picture's own scrim, and their title starts 8 px below the band. The parallax moves the picture by 45% of the band.
Order beside the cover: the web's trail (above the title, without the game's own name, which stays for screen readers),
status tags, the title, "Remake of …", the strap line, the editions, your row, the lists line, the platforms with the
genre chips. The scores sit under the cover from 1280 px and after the genres below it. Phones put Back and Share over the
picture and the tag above the title. Tablets in Android and iOS use the computer's hero with no trail, Share in the top
bar, and one body column.

- **Strap line.** "DATE / DEVELOPER" in 12 px 600 capitals with 0.16em spacing, `heroTextMuted`, at most two lines,
  then a 2 px `heroDivider` rule at least 24 px long. Either part alone shows alone, neither shows no line. Screen
  readers get a sentence ("Released Oct 29, 2026, developed by S-Game.").
- **Status tags.** Slanted outlined tags (`bd-slant`, `SlantedTag`): skewed 12.5 degrees, 22 px tall, a 1.5 px ring
  in `heroText`, 11 px italic 700 capitals.
- **Editions.** Pills in the hero, one radio group named "Editions and updates": 36 px tall (40 on phones), the chosen
  one a 1.5 px `heroText` ring that cannot be pressed again, the others `heroControl`. Names cut at 240 with the whole
  name in the tooltip. A name that is not a plain edition has its kind after it ("The Final Draft · Update"), and
  two editions with one name each show their year ("Deluxe Edition 2023").
- **Your row.** Pills 44 tall, 8 apart, with no trail. One white pill (`heroText` fill): "Add to collection" before a
  choice, then the status with its icon, or "On wishlist". It opens the picker's statuses. Tonal pills (`heroControl`):
  "Wishlist" only before a choice, "Add to list", and Share on a computer. A guest's pills lead to sign-in, with "Signed
  out. Sign in to save it." under them. While the answer is not there, two placeholders keep the row's size.
- **The "+N more" pill.** Platforms, editions, and the lists line share one 24 px outlined control: "+N more", then
  "Show less", opening the rest in place with the focus kept.

**Event hero.** Ink in both themes, under the top bar. Order: the logo (450 dp wide beside the text from 720 dp of page
width, otherwise across the width above it), the status tag, the title, the facts (Date and Time), and Watch with its
trail. The time reads "your time" only beside the logo. Phones set the facts in a row between hairlines and Watch
spans the width. Featured games follow on the page ground, with their count beside the heading.

**Home banner (web).** The WebHome and WebMHome boards. It follows the theme: the page ground with a `surface` edge in
the dark theme, a white `surface` in the light. On a computer it is 468 px tall: on the left an eyebrow with a rule, the
title, the lead, Explore games (primary), See giveaways, and the "What is Braindance?" link, then "On Braindance today"
with three counts (two digits, italic) that open Releases, Giveaways, and Events. On the right, three upright 3:4 covers
step down 36 px each, numbered 01 to 03 on the yellow slanted tag, with the title and its row under each. Two come from
Popular right now and one from Most anticipated, picked by a seed that holds for the page's life. Phones put the covers
on top without titles, the two buttons side by side, and the link under them. Until its sections answer, the banner is
one placeholder of its size. A count whose section failed is left out. The Android and iOS Home keeps its Ink hero
(MobileHome).

**Card art frames.** Each kind of card art has one fixed frame, so a row lines up: covers 3:4, event logos 16:9 drawn
whole (an off-shape logo sits inside the frame on its plate), and giveaway images 460:215, GamerPower's own shape, so
nothing is cropped. Event logos load at IGDB's original size.

**Long and missing content.** A game's title is cut at three lines, and on a phone at five for a name over 40
characters, with the whole name in the tooltip and for screen readers. The developer wraps to a second line in the
strap line and is cut after it. Platforms show three, then a 24 dp "+N more" pill that expands the list in place. On a
phone a finger may press anywhere on the fact, or on the web a 44 px frame around the pill. Editions and updates fold
by one rule from `core` (`ChoiceFolding.kt`): a phone shows two and a wider layout four, the one in view always among
them, then "+N more", and nothing folds when only one would be hidden. The Related tabs keep their own rule: the
selected tab and "Show N more". Missing data is hidden, never "Unknown" or "—". With one score, show one.

**Sideways scrollers.** Every sideways scroller runs edge to edge on Android, iOS, and phone web: a shelf, the
filter and status chips, the media strip, the library's chips. The row leaves the gutter, takes it back as padding, and
its items slide out at the screen's edge. In Compose use `Modifier.scrollThroughGutter` (`PageColumn.kt`) for a row in
a scrolling column, or a `LazyRow` with the gutter as `contentPadding` (and `bleedPast` under a parent that insets it).
On the web add `bd-edge-scroll`, which does it below 48em. From 48em the row stays in the page's column: shelves and the
media strip scroll there, filters and chips wrap. Exceptions: the library's segmented tab track, a control that scrolls
inside its own pill, and the full screen media viewers.

**Shelves.** A shelf is one line of cover cards. On Home's desktop layout the row fits as many cards as the page column
holds and never scrolls. On phones, and for Similar games on Game details, a shelf scrolls sideways, edge to edge
through the gutter. A shelf never wraps into a grid. On the web, Similar games is the same shelf as Home's Most
anticipated and runs across the page below the main column and the side rail, never inside the main column. Any shelf on
the web that is wider than its space gets Previous and Next at the end of its header when a mouse or trackpad is the
pointer (`useSideScroll`). They are 44 px round buttons with an 18 px chevron, fainter at the row's end. Touch screens
swipe instead, and a row that fits shows no buttons. The media strip on Game details is not a shelf: across under the
preview, or down beside it on the widest screens, it shows a thin scrollbar instead of buttons.

**Coming soon is about features, not games.** Keep the control enabled, put a `ComingSoonNote` under it, and show a
short snackbar when it is pressed. Never grey it out and never write "Coming soon" in a game's own facts. List unbuilt
features once, as a note plus tags, or for a whole page as one note at its top (Public profile).

**Expanding content.** Opening a list or text eases its height (`Modifier.smoothResize()`), so what is below glides
instead of jumping. `DisclosureButton` shows a label and chevron. It shares `InlineAction` with See all and the data
credits. These actions have no ripple: the label is underlined while the pointer is over it or it is pressed, and a
disclosure's chevron moves down 2 dp, or up 2 dp when it is open, to point the way it opens. The action keeps a 44 dp
minimum touch target and a keyboard focus ring.

**Forms and settings (sign-in, Settings).** One narrow column (`Dimens.authFormWidth`, 440 dp) for sign-in and its
steps, and the reading column for Settings. Each step names itself in the top bar, so the page does not repeat it in a
heading. A field (`AuthTextField`) is a 52 dp `control` fill in the `row` shape with its label above in muted `label`
type, an "(optional)" after the label when it is, and an optional quiet hint under it. Focus draws a 2 dp outline in
`text`, an invalid field a 2 dp outline in `danger`, and the problem sits under the field with an alert icon, in
`danger`, announced politely. Passwords have an eye button (44 dp, with a "Show password" or "Hide password"
description). Codes are set large and spaced. A requirement shows a check once it holds, with a description for screen
readers. Later steps start focused in their field; the first step does not, so a phone's keyboard stays down. The chosen
address is an `EmailChip` with Change. Providers sit under an `or` hairline as tonal buttons, except Google's
(`GoogleSignInButton`), which follows Google's branding guidelines: the standard "G" in its own colors, Google's light
button in the light theme and its dark button in the dark theme, the same pill and height as the others, and the app's
font. Legal links are underlined inline text. The links that end a step ("Send a new code", "Use a different email",
"Use a recovery code", "Sign in again", Cancel) form one `AuthLinkGroup`: a wrapping row of `AuthLink`s that sit side by
side when they fit and wrap at narrow widths or large text, each keeping its 44 dp target, focus ring, and underline on
hover. The group is shifted left by the links' padding so the first label lines up with the body text. Forgot password
stays on its field's label and Delete account in its own row. A step that can leave someone with no way through ends
with a `SupportNote`: "Lost access to all of these? Email" with the support address as an underlined `InlineAction`, not
a link inside the text, which showed no keyboard focus on the web. It states no recovery policy. Sign-in and security is
a page of titled cards of rows (`SettingsSection`: Sign-in methods, Two-step verification, which also holds the
passkeys, and Devices), each row 76 high: a name, its state under it, and a tonal pill (`RowAction`) at the end, with a
`divider` hairline between rows. Pills that remove something use `danger` for their label. Sign out of this device lives
on the Settings list, not here, and Sign out on all devices is one quiet tonal pill under the Devices card. Delete
account is its own quiet row behind a hairline and opens its own page: what happens, a checkbox to tick, and a
`DangerButton` that stays off until it is ticked, beside a tonal Keep my account. Use `DangerButton` once per view, only
for what cannot be undone, and never with a trail. Passkeys are their own card (`PasskeysSection`), not rows among the
security settings: one row per passkey, newest first, named for the device that made it ("Chrome on macOS", "Pixel")
unless its owner renamed it. Under the name sit its kind (synced passkey, this device only, security key) with the day
it was added, then when it was last used or "Not used yet". Remove is the pill at the end. The last row adds one, with a
hint while there are none, and says so plainly on a device that cannot. While one is being added the row says what it
waits for in words, never a spinner: "Opening…" until the device's sheet returns, then "Saving…" until the API has
verified it, announced politely, with every button off. The new passkey joins the list at once, newest first. A device
that is known to hold one of the account's passkeys does not offer the row at all, and with exactly one known its row
starts with "This device". Web shows Connect on the Google row, since the browser has no native sheet: it sends the page
to Google and back to Sign-in and security, which then says Connected or why not. Every row of the page is 76 high,
passkeys and devices included, so the cards line up. **Opening without waiting.** A screen that shows an account opens
with what it showed last time and reads again behind it (stale while revalidate): no placeholder, no spinner, and the
page is replaced only when the new data arrives. Placeholders (`shimmerEffect`) are for a first look with nothing to
show, and keep the size of what replaces them so nothing jumps. A failed read behind a page that is showing keeps the
page and says so; only a failed first read replaces it with an error and Try again. The name in Settings never shows a
generic word that later turns into a name: it shows the remembered name, or a bar while it is being read, and "Signed
in" only when it cannot be read.

**Settings.** One page for what a person configures, replacing the Profile and Account pages (WebSettings,
WebMSettings). Three parts: Public profile, Sign-in and security, Appearance. A guest has only Appearance, under an
invitation to sign in. On a computer it is the page's `h1` and the parts as a side column (224 px, the current one on
`control`), and the part at the right in the 720 px reading column: an `h2` with a line under it, then groups whose
titles are 17 px `SemiBold` above a `surface` card of 76 px rows. On a phone it is a list: the account card that opens
the profile, the parts, the theme as a three-segment control (Light, System, Dark), About (the Web app's pages and the
legal pages), Community (YouTube as a wide row, the others as outlined pills), Sign out, and the version, with the
bottom bar. A part is a screen of its own with Back and no bottom bar, and the web phone shows Appearance in the list.
Sign out is in the account menu on a computer and at the foot of the list on a phone, and the footer holds the community
and About links on a computer. Public profile follows the one field pattern (the label above in muted type, a counter at
the end of its row), a primary Save changes with the trail and Discard, and below them Who can see it: a card of
switches that save right away. Save sends only what changed, is read-only while it saves ("Saving…"), says "Saved" to a
screen reader once, and shows a refusal as the field's own error line with focus moved to that field and the typed text
kept. A switch shows the new state at once, and a refused one goes back with its message under it (a missing username
also moves focus to Username). The photo row keeps its buttons off and says upload is coming soon, and nothing is ever
filled in from a sign-in provider: the display name starts empty.

**Profile (public).** Someone's profile (WebUser, WebMUser and the boards beside them) is one page for everyone, at
`/u/{handle}`. The picture is the initial of the name on `control` (96 dp, 72 on phones, no photo upload yet). The name
is the page's `h1` in 32 px `Bold` (24 on phones), with `@username · Joined March 2026` under it in muted type and the
bio under that, which is plain text and keeps its line breaks. Share and More (a circle with three dots, only on other
people's profiles) sit at the end on a computer and in a bar with Back on a phone. Your own profile has Edit profile,
which opens Settings: a button before Share on a computer, and on a phone a round pencil of 44 dp in the bar, before
Share and 8 dp from it (WebMUser draws the owner's bar as Back, then the pencil and Share). It also has a Public tag in
muted type with an eye, or a Private tag with a lock, and on a phone the word alone. The tabs are pills on `control`,
the current one filled inverse with a check, each with its count, and they scroll sideways where they do not fit.
Overview shows Playing now, Recently completed, Lists, and Wishlist, each leaving the page when its part is off or
empty. Games is a grid of seven covers with status chips as a radio group, Sort, "Showing N of M" and Load more, and the
Wishlist is the same grid without chips. Someone else's list is a page of its own (WebListUser, WebMListUser), with no
profile header, tabs, back link or Sort: on a computer a trail "Owner / List", the title with its game count and Share
at the right, the note, an owner row (initial, "List by Owner" linking to the profile, "· Updated Dec 12, 2026"), the
games, Load more and the read-only note. On a phone (web, Android, iOS) a bar with Back, the title and a round Share,
then the note, the owner row "List by Owner · N games · Updated Dec 12, 2026", a grid of three and the note. Nothing
private is ever drawn: a profile that is private, unknown, or hidden answers with the same page that is not available,
which names nothing, and only the owner's own private profile shows their header with a notice and the way to Settings.
First loads hold placeholders the size of the covers, a failed first read says why with Try again, and a failed read
behind a page that is showing keeps the page. A list card on a profile is its own: a card in a grid of 300 px columns
(one column on phones) with the covers stacked on top, 84 x 112 px offset 56 (60 x 80 offset 44 on phones), then the
name and the count. The Sort control is the Library's. On a phone Share is always in the toolbar (owner decision D22a),
and the Lists section of the overview has no See all there, as WebMUser draws it. On Android and iOS the screens follow
the phone boards on every width, in the page column. The profile's pills are 40 px tall with the current one at weight
600 and the others 500, its covers' names take one line (13 px on a phone, 14 px on a computer) 10 px under the cover,
and the page's blocks sit 40 px apart on a computer and 28 px on a phone. On Android Playing now has covers of 140 by
187 dp, Recently completed and the Wishlist covers of 116 by 155 dp, each rail with the next one peeking, the toolbar's
round buttons are 44 dp inside 48 dp targets in a 64 dp bar with the picture 8 dp under it, the blocks are 28 dp apart,
the tabs are 40 dp, and See all is muted. The Lists heading ends 19 dp above its first card, as a shelf's does above its
covers. Settings and Public profile use the same 64 dp bar and start 8 dp under it, and the guest and account cards have
a 52 dp picture. A list's covers are the library's stack on every platform, at the profile's size.

**List visibility.** A list is private until its owner says otherwise. The New list and Edit list dialogs end with a
switch, "Show on my public profile", and a list shows a Public or Private tag. The choice is saved with the list and
works offline like its name.

**Switch.** A 52 by 32 switch (`Switch.kt`, `Switch.tsx`) with a 26 px thumb in a 3 px frame, for a setting that applies
at once. On is the inverse fill with the thumb at the end, off is the `control` fill with the thumb at the start, so
the position says the state as well as the colour. The caller owns the state, so a switch whose save fails goes back. It
is a switch to a screen reader, named by what it turns on, with a press area at least 44 px high and the focus ring.

**QR codes (authenticator setup).** On Android and iOS, brand ink modules on brand white, in a `large` card, in both
themes, since scanners expect dark on light. Data modules round only the outer corners where they stand alone, and the
three position markers are rounded rings, so every part a scanner relies on keeps the standard's proportions. Keep what
makes a code readable: error correction level M and no logo inside the code, a quiet zone of 4 modules, no color but ink
on white, and at least 5 dp per module (the code grows from 240 to at most 320 dp for a denser link). Only an
`otpauth://` link of at most 512 characters becomes a code, on every platform, and a longer one shows the key alone. The
web draws the same size in CSS pixels, with each module a whole number of device pixels so that no edge blurs: the next
whole number up from 5 CSS pixels a module when the code still fits in 320 CSS pixels, and the number below when it does
not, so a denser link can be drawn a little smaller than a usual one (279 against 285 CSS pixels). It keeps square black
modules on white: a rounded drawing of the apps' style was decoded against the plain square in 0.40, and in 2 and 3 of
588 cells in two runs, at a blur of half a module, the square decoded and the rounded one did not, so it was not
shipped. A smaller rounding (0.2 and 0.1 of a module, with and without the apps' finder rounding, in brand colors and in
black and white) was decoded the same way and also lost cells, so the web keeps squares. Authenticator setup lays itself
out by width. From about 640 dp the code and a collapsed "Can't scan? Enter the key by hand" sit in the left column, and
two numbered steps with the code field and Verify in the right, so the whole task shows without scrolling. Narrower, and
so on phones, it is one column that starts with the key to copy (a code on the same screen cannot be scanned) and keeps
the code behind "Show the QR code for another device". It has no "open in app" link, since a custom scheme such as
`otpauth://` can be claimed by any installed app, which would then receive the secret. The key is always reachable,
since it is the accessible alternative to the code. Recovery codes share the card with Copy and sit two to a row when
two of the widest fit at the current font size, measured, not guessed. Copy is the same tonal pill as the other row
actions. Before changing the style, decode it with two decoders (CoreImage and Vision) under blur, a quarter of the
resolution, rotation, tilt, low contrast, noise, and heavy JPEG, next to a plain square render of the same link: it must
decode everywhere the square one does.

**Dialogs.** A modal card (`AppDialog`) in the `surface` fill and `large` corners, at most `Dimens.authFormWidth` wide,
for a question the person must answer before anything goes on, such as signing out while changes have not been saved.
Order: a heading, the words, a reason line when something failed, then the buttons stacked at full width, `buttonGap`
apart. The primary action is the way to fix it (Try again), the `DangerButton` is the one that gives something up, and
Cancel is the quiet way out. Back is Cancel. A tap outside does nothing, and no button has focus until the person picks
one, so a screen reader starts at the heading. The whole card scrolls at large text. A reason line has the alert icon in
`danger`, and says "Saving…" in plain text while another try runs. A form dialog, such as a list's name and its
description or deleting a list (`ListDialogs.kt`), is the same card with a close X in the header and its fields as the
words. Use a dialog only when the page cannot go on without an answer, or for a short form that needs the whole person's
attention. Nothing else in the app asks this way.

**Messages.** A short message, such as the coming-soon note a pressed control shows, is a pill in the inverse colors
(`ComingSoonToastHost`), centered and clear of the bottom bar.

**Toasts with an action.** The library's toast is the same inverse pill with one underlined action at its end, such as
Undo or View list, with a 44 dp target. It stays 6 seconds, or 4 without an action, and waits while a sheet or dialog
covers the page (`LibraryNoticeHost`, `Toast`).

**Collection picker.** One picker adds a game to the collection and the lists, everywhere: the game page's row,
a cover's "…", a row's status pill and "…", and the phone's sheet. It opens ready from where the screen shows the game,
so its statuses work at once, and only the list boxes wait while the game's lists are read, keeping their rows. It is a
bottom sheet with a grabber on phones (`CollectionPickerSheet`), a popover under the button on computers that flips
above and scrolls only its lists (a list row's scrolls whole, under its footer), or a centred dialog when no side has
room (`PickerParts.tsx`). Choices save as they
are made. Statuses are 48 px rows with a 28 px round mark holding the status's icon: a line around a muted icon, or
filled with the inverse colour on a tinted row with a 600 label when chosen. Lists are 18 px boxes centred in the same
28 px column, and New list and a removal line up with the marks. A popover is 340 px wide.

**Picker parts.** A web list row on a computer opens the picker under the button pressed (`RowPicker` in
`PickerParts.tsx`), never a second menu. The status pill opens the picker's statuses alone: 240 px, the five rows, no
hints, heading or footer, and a choice closes it. "…" opens the picker without its statuses where the pill shows them,
the whole picker with the wishlist's note on the wishlist, and the whole picker starting with "Remove from" the list on
a list, as the phone's sheet does there. A list row's picker hangs 6 px under its button (the pill's from its left edge,
"…"'s from its right) and opens upward near the window's bottom.

**Picker parts on the game page.** The white pill opens the statuses (240 px), and "Add to list" the lists with their
footer (340 px, the removal and Done in one row). Each hangs 8 px under the left edge of its own button, and a press on
the same button closes it. A part is always under its button at its full size, never flipped above it and never capped
to the window: the page scrolls to the rest (LIB-065). It stays where it opened even when its button moves, as it does
when removing a game from the collection changes the row. The statuses on the wishlist carry the note that a pick moves
the game into the collection. On phones the white pill opens a sheet of the statuses alone, which closes on a pick (even
the status already chosen, which changes nothing), and Add to list a sheet of the lists, both under the game's header.
Android and iOS open the same parts in their sheet. Removal confirms with the Undo toast, never a question. Do not add a
second dialog, menu, or component for a job an existing one already does.

**Sort.** The sort opens its own list on a computer, 272 px under the pill and lined up on its right, with a check on
the current sort, and a "Sort by" sheet on a phone (`SortControl.tsx`). Android and iOS always use the sheet
(`LibraryToolbar.kt`), in the app's sheet frame (`AppBottomSheet.kt`), which the picker shares. A choice closes either.

**View.** Grid and List end the count and sort line as an 80 by 42 pill in the control colour holding two 36 dp
circles 2 apart, 3 in from its ends, the chosen one in the inverse colour with a 16 dp icon, in both themes
(`LibraryViewToggle.kt`). Each circle's press area is the platform's touch square, wider than the pill.

**Placeholders.** A placeholder has the size of what replaces it, so nothing moves when data arrives: the game count
beside the title, the statuses and three list rows in the side column, list cards on the Lists page, covers with two
title lines in the grid, and table rows. While the next page loads, six covers or four rows hold its first games'
places. A new sort or search on the web shows the page's top-edge bar, which takes no room, and the game page's sweep
of light over each game still shown, in its place, until the new order arrives (`shimmer.css`). A background reload
shows the bar alone. Android and iOS sort on the device at once and need neither.

**Sign-out dialogs.** Signing out with unsaved changes, and a session that ends with changes lost, ask in the dialog
above (`SignOutDialogs`).

**Links.** In running text, links use underlined `text`. Data credits use `InlineAction`, which underlines on hover and press.
External destinations carry an arrow.

## Motion

All transitions take `Dimens.MOTION_MILLIS` (120 ms). The primary button lifts 1 dp on hover and slides 2 dp when
pressed. Cover cards lift 3 dp on hover. The theme switch's selected circle glides. Nothing flashes, pulses, or loops.
With reduced motion on (`prefersReducedMotion()`), keep every state and drop the movement.

## Accessibility

- Touch targets are at least 44 dp. Every clickable shows hover, press, and keyboard feedback through the theme ripple
  (`LocalIndication`), except `InlineAction`, which underlines its label instead; keyboard focus draws the 2 dp cyan ring
  with a 3 dp offset (`focusRing`).
- Use real semantics: radio roles for pickers, tab roles for Related, a selected state on the current navigation
  item, and a description on every icon-only button.
- Never use color alone for state. A Related selection shows a checkmark, an edition pill shows a ring and a heavier
  label (and says it in its radio state), and radios show a dot.

## Writing

Sentence case. Buttons start with a verb ("Add to collection", "Sign in"). Dates as "Oct 29, 2026". Durations as
"~18 h". Counts follow the label ("DLC and expansions 8"). No exclamation marks and no "please".

## Components

| Component | Source |
| --- | --- |
| Primary, secondary, text, and icon buttons | [`Buttons.kt`](../../shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/components/Buttons.kt) |
| Chip (selectable) | [`Chip.kt`](../../shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/components/Chip.kt) |
| Tag (static, outlined) | [`Tag.kt`](../../shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/components/Tag.kt) |
| Slanted tag (hero status) | [`SlantedTag.kt`](../../shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/components/SlantedTag.kt), `.bd-slant` in `ui.css` |
| "+N more" pill | [`MorePill.kt`](../../shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/components/MorePill.kt), [`MoreToggle.tsx`](../../webApp/src/app/components/detail/MoreToggle.tsx) |
| Game hero, strap line, editions, and your row | [`GameDetailsHero.kt`](../../shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/game/GameDetailsHero.kt), [`StrapLine.kt`](../../shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/game/StrapLine.kt), [`HeroEditions.kt`](../../shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/game/HeroEditions.kt), [`LibraryActions.kt`](../../shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/library/LibraryActions.kt), [`GameHero.tsx`](../../webApp/src/app/components/detail/GameHero.tsx), [`GameRow.tsx`](../../webApp/src/app/components/detail/GameRow.tsx) |
| Status badge | [`StatusBadge.kt`](../../shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/components/StatusBadge.kt) |
| Coming-soon note, card, and snackbar | [`ComingSoon.kt`](../../shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/components/ComingSoon.kt) |
| Cover card | [`GameCard.kt`](../../shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/components/GameCard.kt), [`CardCover.kt`](../../shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/components/CardCover.kt) |
| Shelf and "See all" | [`CarouselSection.kt`](../../shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/components/CarouselSection.kt) |
| Home hero | [`HomeHero.kt`](../../shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/home/HomeHero.kt) |
| Releasing this week (day timeline) | [`ReleaseWeekSection.kt`](../../shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/home/ReleaseWeekSection.kt), [`ReleasingThisWeek.tsx`](../../webApp/src/app/components/browse/ReleasingThisWeek.tsx) |
| Hero platforms and scores | [`HeroFacts.kt`](../../shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/game/HeroFacts.kt), [`GameRatings.kt`](../../shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/game/GameRatings.kt) |
| Info card and link pill | [`InfoCard.kt`](../../shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/components/InfoCard.kt) |
| Action row | [`ActionRow.kt`](../../shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/components/ActionRow.kt), [`GameRelationsSection.kt`](../../shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/game/GameRelationsSection.kt) |
| Disclosure button | [`DisclosureButton.kt`](../../shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/components/DisclosureButton.kt) |
| Switch | [`Switch.kt`](../../shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/components/Switch.kt) |
| Theme segments (Settings on phones) | [`ThemeSegments.kt`](../../shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/components/ThemeSegments.kt) |
| Theme picker (Appearance) | [`ThemePicker.kt`](../../shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/components/ThemePicker.kt) |
| Navigation | [`BottomBar.kt`](../../shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/components/BottomBar.kt) |
| Collection picker (sheet, popover, and dialog) | [`CollectionPickerSheet.kt`](../../shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/library/CollectionPickerSheet.kt), [`PickerParts.tsx`](../../webApp/src/app/components/library/PickerParts.tsx) |
| Sort (list and sheet) | [`SortControl.tsx`](../../webApp/src/app/components/library/SortControl.tsx), [`LibraryToolbar.kt`](../../shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/library/LibraryToolbar.kt) |
| Bottom sheet frame | [`AppBottomSheet.kt`](../../shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/components/AppBottomSheet.kt) |
| Alpha tag (desktop web header) | [`AlphaLabel.tsx`](../../webApp/src/app/components/ui/AlphaLabel.tsx) |
| Toast with an action | [`LibraryNoticeHost.kt`](../../shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/library/LibraryNoticeHost.kt), [`Toast.tsx`](../../webApp/src/app/components/shell/Toast.tsx) |
| Dialog | [`AppDialog.kt`](../../shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/components/AppDialog.kt), used by [`SignOutDialogs.kt`](../../shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/account/SignOutDialogs.kt) and [`ListDialogs.kt`](../../shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/library/ListDialogs.kt) |
| Danger button | [`Buttons.kt`](../../shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/components/Buttons.kt) (`DangerButton`) |
| Sign-in and account fields, chips, links, and notices | [`AuthFields.kt`](../../shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/auth/AuthFields.kt), [`AuthComponents.kt`](../../shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/auth/AuthComponents.kt) |
| Sign in with Google | [`GoogleSignInButton.kt`](../../shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/auth/GoogleSignInButton.kt) |
| Settings (list, Public profile) | [`SettingsScreen.kt`](../../shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/profile/SettingsScreen.kt), [`ProfileSettingsScreen.kt`](../../shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/profile/ProfileSettingsScreen.kt), [`UserScreen.kt`](../../shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/user/UserScreen.kt), [`SettingsPage.tsx`](../../webApp/src/app/pages/SettingsPage.tsx) |
| Account sections and rows | [`AccountSections.kt`](../../shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/account/AccountSections.kt), [`AccountPanels.kt`](../../shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/account/AccountPanels.kt) |
| The trail | [`EchoTrail.kt`](../../shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/components/EchoTrail.kt) |

The web app's shared components are in `webApp/src/app/components/ui`. Pages build their controls from them and never
copy their classes into page markup, so a change to a component reaches every page and its story at once. Run
`./gradlew :webApp:webStorybook` to see each one with its states in both themes. When you add or change a component,
add or update its story in the same change. A component the app does not use yet can stay in Storybook for later.

| Component | Source |
| --- | --- |
| Buttons: primary, secondary, ink, ghost, outline, text, icon, and links that look like them | [`Button.tsx`](../../webApp/src/app/components/ui/Button.tsx) |
| Chip, radio chip, and tab chip | [`Chip.tsx`](../../webApp/src/app/components/ui/Chip.tsx) |
| Tag (static, outlined) | [`Tag.tsx`](../../webApp/src/app/components/ui/Tag.tsx) |
| Cover card and its badges | [`CoverCard.tsx`](../../webApp/src/app/components/ui/CoverCard.tsx) |
| Home banner | [`HomeHero.tsx`](../../webApp/src/app/components/browse/HomeHero.tsx), [`heroModel.ts`](../../webApp/src/app/components/browse/heroModel.ts) |
| Text links and external links | [`TextLink.tsx`](../../webApp/src/app/components/ui/TextLink.tsx) |
| Breadcrumb (`CrumbRow`) and section header | [`Breadcrumb.tsx`](../../webApp/src/app/components/ui/Breadcrumb.tsx), [`SectionHeader.tsx`](../../webApp/src/app/components/ui/SectionHeader.tsx) |
| Empty and failed notices | [`SectionNotice.tsx`](../../webApp/src/app/components/ui/SectionNotice.tsx) |
| Loader, page progress, and placeholders | [`Loader.tsx`](../../webApp/src/app/components/ui/Loader.tsx), [`Skeleton.tsx`](../../webApp/src/app/components/ui/Skeleton.tsx), [`CardSkeleton.tsx`](../../webApp/src/app/components/ui/CardSkeleton.tsx) |
| Text field | [`Field.tsx`](../../webApp/src/app/components/ui/Field.tsx) |
| Switch | [`Switch.tsx`](../../webApp/src/app/components/ui/Switch.tsx) |
| Tooltip | [`Tooltip.tsx`](../../webApp/src/app/components/ui/Tooltip.tsx) |
| Icons | [`Icon.tsx`](../../webApp/src/app/components/ui/Icon.tsx) |
| Initial avatar (an account's picture) | [`InitialAvatar.tsx`](../../webApp/src/app/components/ui/InitialAvatar.tsx) |
| Public profile (header, tabs, shelves, list card, list page) | [`UserHeader.tsx`](../../webApp/src/app/components/profile/UserHeader.tsx), [`UserBody.tsx`](../../webApp/src/app/components/profile/UserBody.tsx), [`UserListPage.tsx`](../../webApp/src/app/components/profile/UserListPage.tsx), stories in [`Profile.stories.tsx`](../../webApp/src/app/components/profile/Profile.stories.tsx) |
| Settings, Public profile, and the account menu | [`ProfileSection.tsx`](../../webApp/src/app/components/settings/ProfileSection.tsx), [`AccountMenu.tsx`](../../webApp/src/app/components/shell/AccountMenu.tsx), stories in [`Settings.stories.tsx`](../../webApp/src/app/components/settings/Settings.stories.tsx) |

## Do and don't

| Do | Don't |
| --- | --- |
| One trail-marked primary action per screen | A trail on headings, cards, or secondary buttons |
| Outline static tags and mark current selections with a checkmark | A selection chip with a trail |
| Ink game and event heroes in both themes, art in color | Desaturate or wash out the art |
| Keep shelves on one line | Let cover rows wrap into a grid |
| A coming-soon note under an enabled control | A disabled grey button |
| Hide missing facts | "Unknown", "—", "N/A" |
| Neutral bars and plain score numbers | Colored data or gradient rings |

**What's new tag.** What's new in Settings (WebMSettings) and in the web's account menu (WebAccountMenu) wears the
yellow slanted New tag, 20 dp tall with Ink words in italic capitals, after the version and 4 dp before the chevron, and
a screen reader adds ", new release". The boards draw both states and give no rule for when each shows, so it shows
until What's new has been opened for the version you have, kept on the device (`braindance.changelogSeen`, the version),
and an update brings it back. The web marks it when the Changelog page opens at any address. The apps mark it when the
row is tapped, since the page opens in the in-app browser.
