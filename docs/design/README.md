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
  reaches 6 dp, 9 dp on hover, so a smaller gap lets it touch the next button. A full-width one ends 8 dp before the
  column's edge, so the trail stays inside the column.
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

On the web the ring is cyan on a dark surface and Ink on a light one, so the light theme's pages show it in Ink. Home's
and About's banners, the media viewer and what stands on artwork stay dark there and keep cyan. Every text field and
search field on the web has a 1 px edge in `textMuted`. The edge takes `text` under the pointer, grows to 2 px in `text`
with focus and to 2 px in `danger` with a mistake, and nothing inside the field moves.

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

**Two banners are Ink in both themes.** Home's banner on every platform and About's on the web stay dark: `hero`
`#0A0D14`, `heroText` `#F4F6FA`, `heroTextMuted` `#A9B1C2`, `heroLine` `#39414F`, and `heroControl` `#1B202B` are the
same in both themes. The heroes of the game, event and giveaway pages take the theme's own colours everywhere (see Game
hero). Cover art stays in full colour on a plate with hard edges, with no fade or scrim.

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
Headings use −2% to −3% letter spacing. Sentence case everywhere. Styles live in `ProductType` (`Typography.kt`) and are
available as `productType`.

| Style | Desktop | Phone | Use |
| --- | --- | --- | --- |
| `displayLg` | 48 / 1.05 Bold (`gameTitleLong` 40 over 40 characters) | `gameTitleMobile` 26 (`gameTitleMobileLong` 20 over 40) | Game title |
| `display` | 44 / 1.1 Bold | `homeTitleMobile` 30 | Home headline |
| `title` | 32 Bold | `titleMobile` 28 | Page title, and a giveaway's, an event's or a player's name on a phone |
| `h2` | 22 / 1.3 Bold | `h2Mobile` 20 | Section heading |
| `h3` | 17 / 1.4 SemiBold | `h3Mobile` 16 | Card title |
| `body` | 16 / 1.7 | `bodyMobile` 15 / 1.65 | Overview text, at most 720 dp wide |
| `bodySmall` | 14 / 1.6 | 14 / 1.6 | Short supporting text under a title, such as the body of an empty or signed-out block |
| `label` | 14 Medium | 14 | Rows, fact values. Buttons use 15 (16 on phones) |
| `meta` | 13 Medium | 13 | Field labels, notes |
| `strap` | 12 / 20 SemiBold capitals, +16% | 12 | The running head and a settings card's label |
| `numeral` | Bold italic, −3%, line height 1 | same | A count, a rank, a date, a score |
| `poster` | 44 / 0.94 Bold italic capitals, −4% | 44 | Home's headline |
| `caption` | 12 | 12 | Fact labels, badges, cover meta |
| `score` | 28 Bold | `scoreMobile` 24 | A score number, with a caption under it |

**Web only.** The web redesign steps titles by screen class (below) and keeps the apps as they were. A feature page
title (Home, Game, Event and Giveaway details, `--bd-title-feature` in `tokens.css`) is 28 under 600 px, 32 from 600,
40 from 900 and 48 from 1280, at -3%. A working page title (every other page, `--bd-title-working`) is 28 under 600
px and 32 from there up, at -3%. A back bar's title is 20 at -2%, and steps down to 15 (20 for a tab's 28 px title)
under 12em, which only very large text reaches, so "anticipated" and "Library" stay whole. A section heading is 22 (20
on phones), and a feature card's title 17 Bold (16 on phones). Cover titles stay 14 SemiBold. About, Changelog and Roadmap keep their own sizes.
Numbers that stand alone are italic numerals (`.bd-numeral`: Bold italic, -3%, line height 1) in the size of their
place, such as a rank's digits, a count or a date. The slant is the browser's own, since a real italic file would break
the web app's font budget.

## Layout

**Web only: screen classes.** The web has two layouts and one switch: the phone layout (top bar, bottom bar) under 600
px, and the wide layout (header, footer) from 600 px, both in `em` (`37.5em`) so larger text gets the phone layout. The
page's side padding `--bd-gutter` steps with the class and is set only in `tokens.css`: 16 under 600, 24 from 600, 32
from 900 (`56.25em`), 40 from 1280 (`80em`). The column is `--bd-page-width` 1360 px including the padding, so content
is 1280 px wide from 1440 px and a larger window gets more room around it. Content starts 32 px under the header on
every page without a hero.

- **Web scrollbar.** The page always keeps room for its scrollbar (`scrollbar-gutter: stable`), so where scrollbars take
  space a short page does not drop its bar and slide the centred header sideways on a reload.
- **Grid.** `Dimens.pageMaxWidth` is 1920 dp, so content keeps scaling with the window up to that width. Side margin
  is 32 dp on desktop and 16 dp on phones. The Android and iOS app keeps 16 dp at every size (`pageGutter()`).
- **Two page widths.** Browse pages (Home, Discover, Game details) use the full page width. Reading and settings pages
  (Settings, legal) use one `Dimens.readableTextWidth` (720 dp) column, left-aligned to the same grid, so the title and
  back button never jump between pages. Use `Modifier.pageColumn(gutter)`.
- **Spacing steps.** `space1` 4, `space2` 8, `space3` 12, `space4` 16, `space5` 20, `space6` 24, `space8` 32,
  `space10` 40, `space12` 48, `space16` 64, `space18` 72 dp.
- **Rhythm.** 48 dp between sections on desktop, 40 dp on phones. 16 dp from a heading to its content. Cards pad 24 dp
  (20 dp on phones).
- **Chrome.** Phone bar `mobileAppBarHeight` 64 dp and a 5-item bottom bar. Tablets get the navigation rail in its
  place.
- **Web chrome.** From 600 px (37.5em at the default text size), a 72 px header (73 with its line) holds the logo,
  the five links, search, notifications, and the account menu, and a footer below every page holds what Braindance
  is, every page, the community and legal links, and the version. Under 600 px the phone layout has its own top bar and
  the bottom bar. All five links stay as text down to 600 px, and the header gives things up in order: under 1280 the
  side padding is 32, under 1024 the search field becomes a round button (below), under 900 the wordmark becomes the
  mark, the Alpha tag hides and the links' padding is 10 px, and under 640 it is 6 px so the avatar stays inside the
  gutter at 600. The footer's brand takes a full row under 1280, with the four link columns sharing the row under it.
  Sign-in and focused steps, such as deleting the account, keep a minimal header and no footer. While the app is in
  alpha, the wide header has a tag by the logo (WebHeader, WebDevStatus): one small outline tag in `muted`, the text
  colour on hover, that opens the Roadmap page (`AlphaLabel.tsx`). The phone header has no room for it.
- **Web bottom bar, phones.** Under 600 px the five tabs are on every page except Sign in (with focused steps, such as
  deleting the account), Links, and the media viewer (`bottomNav` in `router/pages.ts`). The bar stays at the bottom of
  the screen while the page scrolls, and nothing of the page ends under it. A main page marks its tab, a list opened
  from Home or Discover marks that one, and a detail page, Settings, About and the error pages mark none. Search is in
  Discover and in Home's top bar, and no page gets a search button of its own.
- **Web sheets, phones.** A sheet (`Modal` with `sheet`) covers the bottom bar: its scrim covers the whole screen, and
  the sheet stands on the screen's bottom edge, not on the bar. While it is open the page and the bar are inert. Toasts
  and the cookie box are not sheets. They sit 12 px above the bar and leave it usable.
- **Web touch.** On a touch screen the text of a field is at least 16 px (`--bd-field-text-min`), because Safari on
  iPhone enlarges the page at a smaller one and never puts it back. A quieter numeral takes a colour, never `opacity`,
  because Safari cuts a see-through element at its box and the italic digits lean past theirs. A look that belongs to a
  mouse is behind `@media (hover: hover)`, because a finger that scrolls past leaves `:hover` behind it.
- **Web search in the header.** One field (`SearchField.tsx`), owned by `DesktopHeader`. From 1024 px it is always
  there, with "/" as its key hint. Under 1024 px it is a 44 px round button named "Search games", before the bell.
  Pressed, it opens the field in place of the links, the tag and itself, with focus in the field in the same key
  press. An empty open field shows Close, and one with text shows Clear (the first press clears and keeps focus). Escape
  clears, closes, and returns focus to the button. Focus leaving an empty field closes it without pulling focus back,
  and a field with text stays. A page change puts it away unless that page shows the search's results, where it is
  open. "/" and Ctrl or ⌘ K open and focus it, do nothing while a dialog is open, and do nothing in the minimal header.
  The states are tested in `headerSearch.test.tsx`.
- **Running head.** A page without a picture hero starts with a strap line and a 2 px `line` rule filling the row
  (`RunningHead.tsx`), then the title 24 px below. A main page gives a short kicker that never repeats its title ("From
  your sources"). A deeper page gives the way back: the page above as a link, with 44 px targets, levels split by a
  slash, and its own name as hidden text with `aria-current`. Phones and the apps keep Back in the top bar and draw the
  way back as a running head 8 px under it (`PhoneHead`, `PageHead` in the apps), and a main phone page draws its kicker
  16 px from the top of the screen, right above its 64 px bar. Other main pages get their kicker with their own pages.
  Discover, Releases, News and Library share one head (`TabHead` on the web, `TopLevelTopAppBar` in the apps), so the
  title stands in the same place on each. Buttons and tags beside it never move it, and a tag that does not fit goes
  under it.
  The Library's is "Your collection and lists" on every view, and its opened list has no way back on a computer (the
  side column leads back). The head can hold round buttons between its strap and its rule (`actions`): they are 44 px
  high and add nothing to the row's 20 px. A strap that the buttons change is a polite live region (`live`). The account
  pages take it too. Settings says "Your account and the app" across both of its columns on a computer, and under the
  bar of the phone's list, and each part on a phone has "Settings" as its way back under the bar (a `nav` named
  Breadcrumb). A profile says "Player profile", or "Your public profile" on your own, or "Your profile" while it is
  private, since "public" beside a Private tag would contradict itself. A profile that is private, hidden, unknown or a
  bad link has none, and while one loads there is an empty 20 px row with no words, because whose page it is is not
  known yet. Sign-in and its focused steps say "Your Braindance account" at the top of the column, or first under the
  phone's bar. The words never name an address or a state, and none of these is a heading, a link or a tab stop. The
  error pages are centred and have none.
- **Discover, search results, full lists, Giveaways and Events (web only).** The WebDiscover, WebSearch, WebList,
  WebGiveaways and WebEvents boards and their phone versions. Discover's kicker is "Browse the catalogue", and its
  title, the three filters and the outline tag "Filters coming soon" are one row, 12 px apart, that wraps when it is
  short (the tag wraps at 600 px). Each filter is described by the tag, and presses still say a filter is coming. Phones
  scroll the filters edge to edge with the tag 10 px under them. Top games of the year and Popular of all time come
  before the cards for planned features, as shipped. Search results have the way back "Discover" as the running head,
  the title "Results for ..." (it breaks anywhere) with the count as a `Count` after it, and the filters in a row under
  it. The count line is one `role="status"` element across every phase: "Searching…", "14 games", "100+ games" while
  more are to load, "No games", or nothing after a failure. Leaving the results by the way back, Clear search or a
  phone's Close search puts focus on the h1 "Discover", empties the field and adds no history entry. A phone keeps the
  same field from the first letter on. The empty result panel has its own sizes (40 24 padding, a 56 px tile, a 22 px
  heading, a 44 px button) and Popular of all time under it. A full list's count shows only once every game is loaded,
  as "33 games" or "46 free right now", also on phones, 10 px under the running head. Events headings carry the count as
  a muted 20 px numeral with its word hidden, and none at zero. Someone else's list takes the same head and spaces its
  note, owner row, games and closing line 14 and 32 px apart (28 on phones). Share in a title row is 40 px high with a
  16 px icon on every such page, from one rule (`ShareButton inTitleRow`). A phone's Back bar stops a name someone
  wrote, such as a list's or an owner's, at two lines and breaks it anywhere, and shows a fixed title whole. While
  Giveaways load, their count row holds its place on a phone, so the games do not move. A game list may end without a
  count and shows no row until it is complete, so its first games arrive where the row would be.
- **Library (web only).** The WebLibrary, WebLibraryList and WebLibraryRows boards and their phone versions. A computer
  has the kicker, then the page's `h1` "Library" over a side column of 224 px with the content 48 px beside it, from 900
  px. The column holds the "Collection" and "Lists" straps (36 px rows, "Lists" is also a link, with a 36 px New list
  beside it), 44 px links with an 18 px icon, a name cut with an ellipsis and carrying a `title`, and its count as a 15
  px numeral in the link's colour, then "View your profile" under it: the player's own page, or the Public profile part
  of Settings until Kotlin knows the username. The column stays in view (`useStickyRail`, 24 px under the header) only
  while all of it fits the window. A taller one scrolls with the page, because a stuck column that is taller than the
  window always has links off screen that Tab can still reach. It decides again when the lists arrive, when one is added
  or removed, and when the window or the text size changes. The giveaway's Details card follows the same rule, and the
  game page's rail never sticks. Under 900 px
  it is the full width above the content, static, with its links in one wrapping row 4 px apart and the content 32 px
  below. The content opens with the part's name as a 22 px `h2` and its `Count` in a 44 px row, 24 px above the toolbar
  and the games. An opened list has its name as the `h1`, the Public or Private tag, 40 px Share and Edit, and its
  description 12 px under, over at most 640 px. The covers are three across from 320 px (their 100 px least width is 88
  px under 360 px, in px so that 200% text gives two) and six from 1344 px. A phone has the kicker above its bar, tabs
  and chips whose counts are 15 px numerals at 70% opacity, and its count, sort and view on one line even at 320 px. An
  opened list has Back, the title on up to two lines, Share and Edit, and under them "Library", the way back to the
  lists, 8 px under the bar. The empty, guest and not-found blocks are the surface card on a computer (64 24 padding, a
  64 px tile, a 22 px heading, 48 px buttons) and have no card on a phone, where they stand in the room the page leaves.
  Profile's empty states are the same block. The table's status pill is never trimmed: its narrowest cell, 272 px at 600
  px, holds "Completed". The row menus, the sort list and sheet, the dialogs and the picker are as before.
- **Count.** A number as an italic numeral (20 px, 16 on phones) with its word after it in muted 14 px (13),
  as one phrase of plain text with a real space, so "33 games" reads whole (`Count.tsx`, `CountText` and
  `CountHeading` in the apps).
- **Web info pages.** About, Changelog, and Roadmap follow WebAbout, WebChangelog, WebRoadmap, and their WebM phone
  boards, styled in `components/about/about.css`. Three tabs link them, and each opens with an Ink hero that stays
  dark in both themes, so a primary button on it keeps the dark theme's light fill. Sections open with a spaced
  capitals strap, a rule, and the four colour squares (`Strap`). Numerals are large italic `muted` figures, and tags are
  slanted (`SlantTag`). A release strip draws one bar per release, the shown one yellow. Phones keep the four road
  steps in a row and name the current one under them, and pick a release from a bottom sheet. Android and iOS open
  these pages in an in-app browser. About's Main channel card is a wrapping row with 32 px padding and a 32 px by 56 px
  gap: the channel's words and button, and the newest video of the channel once the API has answered. The video is a
  link, 400 by 225 with square corners and nothing over the still, and one 13 px line under it: "Latest video" in 600
  and then the title. On phones the card has 20 px padding and gap, and the picture is as wide as the card's text in
  16 to 9. With no video, or while it loads, the card is the channel's words and button alone. The page never waits for
  the video: the card asks for it when it comes within a window's height of the window (an `IntersectionObserver` with a
  `100% 0px` margin, so the picture is usually there before the card is), and a visit that stops higher up asks for
  nothing. The card then grows by the picture's row, and the picture keeps its 16 to 9 box while the image loads.
- **Web breadcrumb.** Only a page with a picture hero (Game, Event and Giveaway details) has one: a small trail above
  the title, inside the hero's text column, 13 px in `textMuted` (`Breadcrumb.tsx`, placed by `ArtHero` and
  the game hero). It names the parents only ("Home / Gaming events"), with the page itself as hidden text, and its links
  are 44 px targets that draw 24. Other pages show the way back as the running head. Phones show Back in its place.
- **Game details.** A main column (Overview, Media, Storyline and Related, Similar games) and a side column, the rail.
  In the apps the rail is `detailsRailWidth` 300 dp: Where to buy, Time to beat, About. On the web Time to beat comes
  first, on phones too, and the rail scrolls with the page, always: its height differs by game and grows as it loads, so
  a rail that stuck did so for some games and windows only. From 1360 px (85em) it stands beside the hero's text: 284 px
  wide, 32 px from the text's column, level with the trail and 20 px under the picture. The hero's text keeps its 720 px
  there. From 1012 px (63.25em) it is 300 px wide and starts under the hero. From 600 to 1011 px it is under the main
  column, full width, its cards in a wrapping row of at least 200 px each. The web's phones use one column: Overview,
  Media, Storyline, the rail's cards, Related, Similar games. The apps' narrow layouts keep the rail's cards before
  Storyline. The media thumbnails sit beside the preview when its section is 880 px wide or more, and under it
  otherwise.
- **Control heights.** `controlSm` 36, `controlLg` 48 (regular buttons), `controlXl` 52 (phone primary button),
  `touchMin` 44 minimum for anything tappable. The pills of a game's hero row are 44 tall, the editions 36 (40 on
  phones), and the "+N more" pill 24.

## Shape

`CornerShapes` (`ui/style/CornerShapes.kt`): `thumbnail` 6 dp (`radiusSm`), `small` 8 dp for imagery (covers, media,
icon tiles), `row` 12 dp (`radiusLg`, hover rows, theme previews), `large` 16 dp (`radiusXl`, cards and panels), `pill`
for everything pressable or labelling. Icon buttons and the avatar are circles. A label is never a pill: it is
a slanted tag (Tags), so print reads and round presses.

Cards use a `surface` fill. Tags and badges have a 1 dp `line` border and no fill. Unselected chips use a neutral fill.
A selected chip uses the inverse colors and a checkmark. On the web's game page a choice is an option pill
(`.bd-game-option`) instead: the hero's editions and the kinds under Related. The chosen one is a ring and a heavier
label with no checkmark, because the page's one white fill belongs to its main button. The apps draw the editions so
too, and keep the chip for their Related tabs. The trail marks the primary action of a screen. "Add to collection" is
the game page's one sliced button until the game is in the collection, and the status that replaces it is plain.

## Patterns

**Buttons.** Buttons follow the current theme by default. Use `ButtonPalette.OnDarkBackground` for buttons over
artwork or another surface that stays dark in both themes.

**Game hero.** The same on Android, iOS and the web. The picture (key art) starts at the top, right under the web's
header, and its band places the cover. Its measures follow the hero scaling guide (`RefineHeroSpec`), by window width:

| Width | Band (and never over 58% of the window's height) | Cover | Reach into the band | Title (over 40 characters) | Side padding |
| --- | --- | --- | --- | --- | --- |
| Under 360 | 61.5% of the width, at least 200 | 96 × 128 | 80 | 22 (20) | 16 |
| 360 to the wide layout | 61.5% of the width, up to 300 | 112 × 149 | 80 | 26 (20) | 16 |
| Wide to 899 | 42%, 300 to 380 | 150 × 200 | 100 | 32 (26) | 24 |
| 900 to 1279 | 34%, 340 to 420 | 180 × 240 | 120 | 40 (32) | 32 |
| 1280 and up | 30.56%, 400 to 520 | 204 × 272 | 136 | 48 (40) | 40 |

The wide layout starts at 600 px on the web, where the whole web page leaves its phone layout, and at 600 dp in the
apps. The band's height comes from the window, never the content, so the picture holds still while "+N more" opens a
row, and the pills it opens fade in. The parallax moves the picture by 45% of the band, from the first pixel of
scrolling until the band is gone. Order beside the cover: the web's trail (above the title, without the game's own name,
which stays for screen readers), status tags, the title, "Remake of …", the strap line, the editions, your row, the
lists line, the platforms with the genre tags. The scores sit under the cover from 1280 px and after the genres below
it. Phones put Back and Share over the picture and the tag above the title. Tablets in Android and iOS use the
computer's hero with no trail, Share in the top bar, and one body column.

- **Strap line.** "DATE / DEVELOPER" in 12 px 600 capitals with 0.16em spacing, `textMuted`, at most two lines,
  then a 2 px `line` rule at least 24 px long. Either part alone shows alone, neither shows no line. Screen
  readers get a sentence ("Released Oct 29, 2026, developed by S-Game.").
- **Status tags.** Outline tags (Tags) in the text colour.
- **Editions.** Pills in the hero, one radio group named "Editions and updates": 36 px tall (40 on phones), the chosen
  one a 1.5 px `text` ring that cannot be pressed again, the others `control`. Names cut at 240 with the whole
  name in the tooltip. A name that is not a plain edition has its kind after it ("The Final Draft · Update"), and
  two editions with one name each show their year ("Deluxe Edition 2023").
- **Your row.** Described under Your row below. The apps have no Share in it, since it is in the top bar. While the
  answer is not there, three placeholders keep the row's size.
- **The "+N more" pill.** Platforms, editions, and the lists line share one 24 px outlined control: "+N more", then
  "Show less", opening the rest in place with the focus kept.

**The picture is a plate.** The WebHeroSpec and WebGameHeroV2 boards. The plate has hard edges, no shade, fade or scrim,
and nothing printed on it. Only the cover stands on it, with a 4 px edge in the page's colour, and on phones Back and
Share, each on its own 44 px circle of dark glass. The apps add a short shade behind the status bar, so its light icons
read on any picture. They keep 16 dp at the sides at every width. Every word starts under the plate, on the page's
colour: the text starts half the side padding under it (20, 16, 12, 8) and the cover reaches 136, 120, 100 and 80 px
into it. On a computer the band is also never taller than the window less 349 px (at least 200), so the title and the
buttons stay on the first screen: 1280 × 650 gives 301 and 844 × 390 gives 200. On the web, past 1920 px the band keeps
the shape of 1920 × 520, so a 2560 px window gives 693, or 601 when it is 950 px tall. The picture spans the window up
to 1.5 times its image, 2880 px for a 1920 px one, and past that is centred with hard sides and rounded bottom corners.
The text, the cover and the controls do not grow, and neither does an empty band. A picture always fills the plate, or
the hero has none: it shows when it is enlarged at most 2 times on that screen, judged by its 1080p file, however much
of it is cropped. So a small file can show on a laptop and not on a desktop. There is no framed picture. A picture
between square and 16:9, as old games' 4:3 screenshots are, grows past 1920 px as a 16:9 one of its height does, up to 2
times its own width. Its crop is lower the squarer it is, since old games' characters stand in the lower half: from 30%
down at 16:9 to half the height at 4:3 and 0.59 at 8:7. Without a picture the hero closes up. The title balances its
lines. Status tags are outline Tags in `text` and genres in the Tag's own `textMuted`. The scores are 28 px italic
numerals (26 on phones) with -0.02em, one alone when only one is known.

**Detail heroes follow the theme.** The heroes of Game, Event and Giveaway details stand on the page's own
colour, `canvas`, with `text`, `textMuted`, `control` pills, `line` rules and an `inverse` main button, and end in a 1
px `line` in both themes. The line crosses the whole width, and ends with the text's column where a game's rail stands
beside the hero. In the light theme the plate shows `#E1E5EC` while its picture loads, and the "+N more" outline is
`#BFC6D2` (`--bd-outline`, `#39414F` in the dark theme). What stands on a picture does not turn with the theme: Back and
Share on a phone keep their dark glass, and so does the plate of a game without a cover. The trail, the pink heart and
the yellow tags keep their colours. The heart has 2.9:1 on its light pill, so the words "On wishlist" carry the state.
In the light theme `text` on the page has 18:1, `textMuted` 5.7:1, and 5.2:1 on a pill.

**Overview and Storyline (web only).** One part used twice: Overview is the first section under the game's hero, and
Storyline follows Media when the game has one that does not repeat the overview. Both stand on the hero's two columns:
the heading in the cover's column, and the text from the title's edge, at most 720 px wide. On phones the heading is
above the text. Each is cut to four lines, five on phones, runs as one block while closed, and opens on its own with
Read more. Overview has no tags: the About card names the modes, the perspective and every theme, and Time to beat has
the hours. The apps keep their chips.

**Your row.** Pills 44 tall, 8 apart. "Add to collection" is `inverse` and sliced (the trail at rest, lifting on
hover, pressed flat, 6 px of room for it) before a choice, also while the game is on the wishlist, and for a guest,
where it leads to sign-in. In the collection it is plain and names the status. The Wishlist pill is one button in both
states and toggles in place: an outline heart and "Wishlist", or a pink heart (`trailMagenta`, 4.7:1 on the dark pill)
and "On wishlist" with the pressed state, and no `aria-label` when on, so the visible words are its name. It has no pill
in the collection, and if it had the focus when the game entered it, the first button takes it. Under 600 px it keeps
the width of "On wishlist" in both states, so a press never wraps it. The page reads the game again when the tab comes
back, since another tab may have moved it. "YouTube" over a video's still is an ink Tag 12 px from the bottom left (10
on phones), and the hours of Time to beat are 16 px italic numerals.

**Event and giveaway heroes.** The WebEvent, WebEventLive, WebEventUpcoming, WebGiveaway and WebGiveawayEnded
boards and their phone versions. The apps follow the phone boards, with Share in the top bar, and set a tablet's
picture beside the text. On the web both pages share `ArtHero`: in the theme's colours
with the line at its end, padded 32 px at the top and 48 at the bottom from 600 px (12 and 28 on a phone) with the
page's gutter at the sides, and with nothing clipped, so the Share menu can open below its button over the page and
starts at the button's left edge. The picture is 448 px wide, 16:9 for an event and 460:215 for a giveaway, with an 8 px
radius and a 1 px outline, and stands beside the text, 40 px away, where the text column's 420 px fits (about 972 px)
and above it, left, where it does not. Phones put Back and Share first, then the picture across the width, the tags, the
title, the facts and the one 52 px button, with 6 px free to its right for the trail. The text column reads trail, tags,
title (48, 40 under 1280, 32 under 900, 28 on a phone, at 1.08 and tighter on a phone), facts, then the sliced 48 px
button with Share beside it (48 px, `control` fill). A page with no stream or offer link has Share alone, and one with
neither has no row. Tags: "Live now" in yellow with no dot, an outline "Upcoming" or "Ended", and none for an event that
is not known (it is named "Gaming event", with no facts). A giveaway has a yellow "Ends tomorrow" only when Kotlin
counts one day left, an outline "Ended" once it is over, and its kind as an outline tag, and never "Free", which the
Price fact says. A logo that cannot be shown or an event that is not known has the wide plate, and an event with no logo
has the date plate (see Tags). A giveaway with no picture has the wide plate too. An ended giveaway dims its picture to
55% and has a real disabled button "Giveaway ended" (`control` fill, muted words, full strength, no hover), the link
"See current giveaways" and Share. Under the hero an event has Featured games (a 22 px heading and a 20 px count, a grid
of at least 132 px covers, two across on phones), "Games appear after the show" until it ends, and a failed game list
keeps the hero with Try again in the section. A giveaway has the text at most 720 px wide (About, and How to claim with
its steps numbered "01", "02", "03" as muted 20 px numerals that screen readers skip, a single step being plain text)
and the Details card, which stands beside the text and stays in view from 1012 px (the game page's rail rules), is under
it from 600 and first in the body on a phone, with "View on GamerPower" in it, and last on a phone at 48 px.

**Links (web only).** The WebLinks and WebMLinks boards: `/links`, the page a printed or filmed QR code opens, so most
people arrive on a phone. It is in no header, tab bar or footer. One centred column of at most 560 px starts 32 px under
the header: the running head "Where to find Braindance", the title "Links" (a working page's), a one-line lead, and
eight rows (`LinksPage.tsx`, `links.css`). A row is a round link 64 px high at least, with 16 px corners on `control` and
`control-hover` on hover, 10 18 10 20 padding and 8 px between rows. It holds the name (16 px, 600), the tag if there is
one, the line under them (13 px, `muted`, breaking anywhere) and an 18 px up-right arrow. YouTube has the yellow tag
"Main channel" and Discord the outline tag "Alpha open", and no other row has one. Services open in a new tab with the
hidden words "opens in a new tab", and Email opens the mail app in place. Every address comes from Kotlin's
`ProjectUrls`. Under 600 px the page has no header, tab bar or footer: the running head is 16 px from the top, the title
has the height of a bar (64 px, 28 px type), the lead is 14 px, and the sliced "Open Braindance" (52 px, full width less
6 px for its trail) leads to Home, 20 px above the rows. From 600 px that button is not drawn, since the header already
leads into the app. The QR code is a separate image and not part of the page.

**Cookie box (web only).** The WebConsent and WebConsentStates boards: the box that asks whether visits may be counted
(`components/cookies/`, loaded as a chunk of its own with `cookieBox.css`, and the words in `cookieBoxStrings.ts`). It
is the popover's shell (`surface`, a 1 px `line`, radius 16, the menu shadow) with 24 px of padding, 20 px on phones, and
14 px between its parts. It floats above the page and its bars and under tooltips, toasts, dialogs and sheets, never
blocks the page, and has no scrim. From 600 px it is 440 px wide, 24 px above the bottom edge and on the page's side
padding. Under 600 px it is 12 px from both edges and 12 px above the tab bar, or above the edge on a page without one.
It is never taller than the room between the header (73 px, 64 on phones) and the bottom less 24 px, and then the part
above the buttons scrolls. It fades in and rises 8 px in 0.2 s, and not at all with reduced motion. A toast on phones sits
above it, and in the wide layout it lifts out of a toast's way. The first question has the square V tile and the strap
"From the developer", BD at 64 px in the top right corner (14 px from the top, 18 from the right, 14 on phones, with 72
px kept free for it), the title (20 px, 700), the text (14 px, 1.6, `muted`, the last sentence in `text`), "What gets
stored" (a 44 px text button that opens two groups with outline tags in place), the two inverse buttons (48 px, the same
size and weight, No thanks first, stacked under 360 px), and a 12 px line. It has no close button and takes no focus.
Opened again from Cookie settings (the footer's legal links, and a row in the About group of phone Settings) it shows the
saved answer and its day, a Close button, no BD, and "Turn off" and "Keep on" or "Keep off" and "Allow analytics", takes
the focus, and gives it back to what opened it. While the first question is open every other BD on the page is hidden
and keeps its space (`bd-app--one-bd`).

**Releases and News.** The WebReleases, WebReleaseWeek, WebNews boards and their phone versions. Both have
the running head, then the title with one outline "Coming soon" tag, the filters (40 px chips) and the page's action
(44 px), and the planned panel. Releases' head is the month, for example "December 2026", with two 44 px round buttons
named "Previous month" and "Next month". They change the month one press at a time, counting from the 1st so a press
on the 31st never skips one, and show the week that holds that month's 1st. The current month shows this week, with
today marked, again when it is reached, and the page opens there on every visit and keeps the day it read on
opening. Focus stays on the pressed button, and the month is one polite live region. The week is a named list ("Week in
December 2026") of seven cells, 132 px high and 104 × 112 on phones, read as "Mon 7", with today's cell outlined in the
text colour, `aria-current="date"` and a yellow "Today" tag (under the date, and beside it from 1100 px when it fits).
It is seven equal columns from 760 px. Under 760 px it scrolls sideways, with a thin scrollbar from 600 px, is a tab
stop so the arrow keys scroll it, and opens with today's cell, or the 1st, in view. The panel is an outline, not a
surface, 150 px high (120 on phones): BD beside one title and one line. On a computer BD scans: a film strip of eight
frames and the still pose slides past a window three times, 3.84 s in all, and then rests on the still pose, with
reduced motion too. Phones show the still file.

**Home banner.** The WebHome and WebMHome boards. The apps draw the same banner from the phone's row. It is Ink
in both themes, so the poster headline's echo never sits on a light surface: the banner takes the dark theme's colours
for itself and everything inside it (`hero` colours, a `heroLine` edge, and the hero's own buttons and counts). The
text is on the left: an eyebrow with a rule, the poster headline (below), the lead, Explore games (primary, the page's
only sliced button), See giveaways, the "What is Braindance?" link, then "On Braindance today" with three counts that
open Releases, Giveaways and Events. A count that is zero or unknown is left out, and the row with it. The covers are
on the right, upright 3:4, each lower than the one before, with a yellow rank tag (26 px high, 13 px text, 8 px over
the left edge) and, from 600 px, the title and its shelf under them. Two covers come from Popular right now and one
from Most anticipated, picked by a seed that holds for the page's life, then shown Popular first and each list in rank
order. The number on a cover is the game's real place in the whole list it is named under, counted before games
without a cover were left out, in two digits ("07") or three from 100, and the link's name ends with it ("Grand Theft
Auto VI, Popular right now, Number 1"). With no cover to show the block is left out.

| Width | Layout | Headline | Text padding | Covers | Cover area | Counts' labels |
| --- | --- | --- | --- | --- | --- | --- |
| 1280 and up | two columns, 468+ | 84 | 40 24 36 56 | 176, 20 apart | 620, 52 40 0 0 | beside |
| 1100 to 1279 | two columns, 420+ | 64 | 36 24 32 40 | 140, 16 apart | 500, 44 32 0 0 | beside |
| 900 to 1099 | two columns, 420+ | 64 | 32 20 28 32 | 116, 12 apart | 400, 40 24 0 0 | under until about 966, then beside |
| 760 to 899 | two columns, 420+ | 48 | 32 20 28 32 | 116, 12 apart | 400, 40 24 0 0 | under, 6 px |
| 600 to 759 | stacked, covers first | 48 | 32 32 28 | 116, 12 apart | auto, 28 32 0, left | under, 6 px |
| 360 to 599 | stacked | 44 | 20 | a third, up to 108, 12 apart | 190 high, 20 20 0 | beside, broken after a word |
| under 360 | stacked | 38 | 20 | same | same | under, broken after a word, 4 px |

On phones the two buttons share a line when both fit, which they do from about 355 px, and take a line each below
that. A number with a plus is the least height, which the text can raise. The covers step down 0, 36 and 72 px (0, 12
and 24 on phones). The numbers are 32 px, 22 on phones. No board draws 600 to 759 px, so that band extends the phone's
stack with the tablet's covers, and no board draws 900 to 1099 px, where the banner keeps the 760 to 899 size: with
the 140 px covers the text column was too narrow for its headline. With the poster headline it is 609 px tall at 900
px, 586 at 1000 and 526 from 1050, and 598 at 1440. The labels also go under their numbers while the text column is
under 28rem, which holds up to about 966 px. Its words and buttons need no data, so they show at once, already in Home's
page file before the code arrives (`webApp/home-frame.html`, which a test keeps equal to `HomeHero`). Until its sections
answer, the covers are empty plates and the counts' room is kept unseen, so nothing moves when they arrive, except where
a count is left out. It holds through a refresh. A count whose section failed is left out.

**Poster headline.** The headline of Home, and of About on the web (`PosterHeading.tsx`, `PosterHeading.kt`): Poppins
700 italic capitals, line height 0.94, letter spacing -0.04em, `heroText` white, in three lines broken by hand, the last
with the logo's echo as a text shadow (4, 8 and 12 px in cyan, magenta and yellow, and 2, 4 and 6 px on phones). It
stands only on an Ink plate and is the page's one h1, so the phone's top bar of About is plain text. A screen reader
reads it as one sentence. Sizes: 84 from 1280, 64 (Home) or 68 (About) under 1280, 48 or 52 under 900, 44 on phones and
38 under 360. A line never wraps and a word is never cut: each size is capped at the share of its container that the
widest line takes (Home's "Obsession." is 5.57 times the size, About's "Your backlog" 7.45), which only binds where a
size is wider than its room, such as About from 1280 to 1325 px (81 px at 1280), phones narrower than 400 px (42 px at
390 and 32 at 320 on About) and large text.

**Last scene.** The block that closes Home, and About on the web (`LastScene.tsx`, `LastScene.kt`), the board "The last
scene". It takes nothing from its page: a `surface` panel, 16 px radius, 300 px high at least, with the word PLAY behind
the card (Poppins 700 italic capitals, 340 px, 240 under 820 px of panel, `control` colour, cropped, hidden from screen
readers), and a card of at most 440 px with two lines, one round Explore games button to Discover with an arrow, and BD
standing still on its edge (76 px, 66 px above it, 20 px from the right). On a computer it is the last block of the
page, 72 px under the content and above the footer. On a phone it is the last block above the bar, with the word at 132
px (capped at 41% of the panel's content width so it shows whole under about 365 px, and moved back by 0.14em, since the
slant and the letter spacing push its ink to the right), 18 px from the top, and the card the panel's width. No other
page has it.

**Page not found (web only).** `StatusBlock` with a giant 404 behind it (560 px, 230 on phones, `surface` colour,
cropped by the block, hidden from screen readers): BD, "Error 404", "This page rage-quit.", "It was here a moment ago.
Probably. The link may be broken, or the page may have moved.", Go to Home and Search games. The standalone
`404.html` says the same, and the edge worker replaces its title and h1 for a missing game or giveaway.

**Development note (web only).** One `aside` named "Development status" under the Home banner (`DevelopmentNote.tsx`),
a `surface` panel with a 16 px radius, 24 px under the banner on phones and 32 px from 600. Wide from 760 px, in one
row: BD standing still (112 px, `Mascot` in its still pose), a yellow "In development" tag with "Braindance is still
being built", its line and the links "See the roadmap" and "What's new", a 1 px `line`, then the strap "Android alpha",
"Try the Android app early", its line and an outline "Join the Android alpha" button on one line, 44 px high. Under 760
px it stacks (padding 20, 16 apart, BD 72 px on top, the line across the note, the button full width and 48 high on
phones) with the shorter words. The button's label may wrap on phones, which only large text does, since it would
otherwise leave the button. The close button is 44 px with an 18 px icon, 12 px from the top and right (6 on
phones), named and titled "Hide this note". The note is there from the first frame, also while Home loads, fails or is
offline, so it never appears late. The banner above it keeps the room of its covers and counts until its sections
answer, so the note stays where it is.

Closing it stores the build's stage, `android-alpha` (`braindance.developmentNoteHidden`, a short word, in
`bridge/preferences.ts`), and puts focus on the page's heading without scrolling. The note shows unless the stored word
is the build's stage, so an odd or older value shows it, and a new stage brings it back once with its new words. A
blocked or full store closes it for the page only. A tab that is open keeps what it shows until it loads again, as the
theme does. It is not tied to an account, so another device shows it, and the note goes at version 1.0. The privacy
policy lists the stored word.

**Tags.** One slanted part labels everything Braindance used to label with a rounded badge or an outline
pill: 22 px tall (20 small), 9 px side padding, leaning 12.5 degrees with its words upright in 11 px italic Bold
capitals at 0.05em (12 px for a rank). Yellow (`yellow` fill, Ink words) is for what should stand out: a rank, "Ends
tomorrow", "Live now", "Out today", "New". Outline (a 1.5 px ring in the text colour, `muted`) is a quiet state on a
surface. Ink (Ink fill, a 1 px edge of 30% white) is a quiet label on a picture. Yellow is only ever this fill behind
Ink words. On a picture a tag is 10 px from the top, a yellow one or a lone ink one hangs 6 px over the left edge, and a
second kind tag sits 8 px inside the right edge. Ranks are two digits ("01", "100"), with the place in words for screen
readers. A giveaway card has no "Free" tag, a yellow "Ends tomorrow" only when Kotlin says it ends on the next
calendar day (`GiveawayCard.endsTomorrow`), and its kind as an ink tag. An event card has "Live now" in yellow,
"Ended" in ink, and no tag while it is to come. An event with no logo shows the date plate: a 16:9 Ink surface in both
themes with a 1 px `line` outline, its day as a 64 px italic numeral, then the month as a strap line, a 44 by 2 px rule
and the weekday in 12 px. The plate is only a look, and the card's line says the date. The day comes from Kotlin as an
ISO date in the zone the card's dates are written in (`EventCard.startDateIso`) and is read as that local calendar day.
A logo that fails to load keeps the plate for pictures. A tag is one line while it fits. A column narrower than its
words, such as a long genre on a phone with large text, wraps it and grows its height from 22 px.

**BD.** The apps show the two still files (`Mascot.kt`) in the same places, without the development note and the scan.
The mascot is a picture file, never drawn by the page: `Mascot.tsx` shows the error pose, with the last frame held, on
the not-found and no-longer-available pages (160 px, 132 on phones), and standing still in the development note and in
the panels of Releases and News on phones (72 px), and on the last scene's card (76 px). On a computer the panels use
the scan, one file of nine frames (`scan-dark.svg`, `scan-light.svg`), which the page's own stylesheet slides. The two
themes differ only in the ground shadow. BD shows where something is missing and never twice in view. Home is the one
page with two: the development note at the top and the last scene at the very end, which are in view together only in a
window taller than about 1,500 px, the least distance between them when every shelf failed.

**Card art frames.** Each kind of card art has one fixed frame, so a row lines up: covers 3:4, event logos 16:9 drawn
whole (an off-shape logo sits inside the frame on its plate), and giveaway images 460:215, GamerPower's own shape, so
nothing is cropped. Event logos load at IGDB's original size.

**Long and missing content.** A game's title is cut at three lines, and on a phone at five for a name over 40
characters, with the whole name in the tooltip and for screen readers. The developer wraps to a second line in the
strap line and is cut after it. Platforms show three, then a 24 dp "+N more" pill that expands the list in place. On a
phone a finger may press anywhere on the fact, or on the web a 44 px frame around the pill. Editions and updates fold
by one rule from `core` (`ChoiceFolding.kt`): a phone shows two and a wider layout four, the one in view always among
them, then "+N more", and nothing folds when only one would be hidden. The Related tabs keep their own rule: the
selected tab and "Show N more". On the web Related lists its games in two columns, one on a phone, the first four and
then "Show all N", and a game with one kind of related game has no pills. Missing data is hidden, never "Unknown" or
"—". With one score, show one.

**Sideways scrollers.** Every sideways scroller runs edge to edge on Android, iOS, and phone web: a shelf, the filter
and status chips, the media strip, the library's chips. The row leaves the gutter, takes it back as padding, and its
items slide out at the screen's edge. In Compose use `Modifier.scrollThroughGutter` (`PageColumn.kt`) for a row in a
scrolling column, or a `LazyRow` with the gutter as `contentPadding` (and `bleedPast` under a parent that insets it). On
the web add `bd-edge-scroll`, which does it below 37.5em. From 37.5em the row stays in the page's column: shelves and
the media strip scroll there, filters and chips wrap. Exceptions: the library's segmented tab track, a control that
scrolls inside its own pill, and the full screen media viewers.

**Shelves.** A shelf is one line of cover cards. On Home's desktop layout the row fits as many cards as the page column
holds and never scrolls. On phones, and for Similar games on Game details, a shelf scrolls sideways, edge to edge
through the gutter. A shelf never wraps into a grid. On the web, Similar games is the same shelf as Home's Most
anticipated and stays in the game page's main column, after Related. Any shelf on
the web that is wider than its space gets Previous and Next at the end of its header when a mouse or trackpad is the
pointer (`useSideScroll`). They are 44 px round buttons with an 18 px chevron, fainter at the row's end. Touch screens
swipe instead, and a row that fits shows no buttons. The media strip on Game details is not a shelf: across under the
preview, or down beside it on the widest screens, it shows a thin scrollbar instead of buttons.

**Coming soon is about features, not games.** Keep the control enabled, put a `ComingSoonNote` under it, and show a
short snackbar when it is pressed. Never grey it out and never write "Coming soon" in a game's own facts. List unbuilt
features once, as a note plus tags, or for a whole page as one note at its top (Public profile). On the web (web only)
a whole planned page, Releases or News, says it once as the outline "Coming soon" tag beside its title and has no note
with a clock.

**Expanding content.** Opening a list or text eases its height (`Modifier.smoothResize()`), so what is below glides
instead of jumping. `DisclosureButton` shows a label and chevron. It shares `InlineAction` with See all and the data
credits. These actions have no ripple: the label is underlined while the pointer is over it or it is pressed, and a
disclosure's chevron moves down 2 dp, or up 2 dp when it is open, to point the way it opens. The action keeps a 44 dp
minimum touch target and a keyboard focus ring.

**Forms and settings (sign-in, Settings).** One narrow column (`Dimens.authFormWidth`, 440 dp) for sign-in and its
steps, and the reading column for Settings. Each step names itself in the top bar, so the page does not repeat it in a
heading. On the web the column is 440 px and centred from 600 px, with the running head 24 px over Back and the title
(32 px) and the step 32 px under them. A phone has the 64 px bar, the running head 16 px under it, and the step 24 px
under the head. A step's body never remounts or moves when the window crosses 600 px, so a typed password or code, its
reveal state and its focus stay (`authCrossing.test.tsx`). A field (`AuthTextField`) is a 52 dp `control` fill in the
`row` shape with its label above in muted `label` type and an optional quiet hint under it, and can start with a
decorative "@" that screen readers skip (`leading` on Android and iOS, `prefixText` on the web). Focus draws a 2 dp outline in `text`, an invalid field a 2 dp outline in `danger`, and the problem
sits under the field with an alert icon, in `danger`, announced politely. Passwords have an eye button (44 dp, with a
"Show password" or "Hide password" description). Codes are set large and spaced. A requirement shows a check once it
holds, with a description for screen readers. Creating an account asks for the email chip, then Username (the "@" field
with its rule as the hint), then Password, Create account, and the legal note. Each refusal sits under its own field and
takes focus, the username's first when both are wrong, and a refused username keeps the password as typed. The
username is public but private by default: the hint says so, and nothing about it is sent until the code is accepted.
Then the account claims it, and the screen shows only its waiting line while that runs. A claim that fails leaves the
account on a "Choose a username" step: the intro says the account is ready, the field starts focused and prefilled,
Save is the main button, and "Not now" is a quiet link that leaves for Settings' Public profile. Later steps start focused in their field; the first step does not, so a
phone's keyboard stays down. The chosen address is an `EmailChip` with Change. Providers sit under an `or` hairline as
tonal buttons, except Google's (`GoogleSignInButton`), which follows Google's branding guidelines: the standard "G" in
its own colors, Google's light button in the light theme and its dark button in the dark theme, the same pill and height
as the others, and the app's font. Legal links are underlined inline text. The links that end a step ("Send a new code",
"Use a different email", "Use a recovery code", "Sign in again", Cancel) form one `AuthLinkGroup`: a wrapping row of
`AuthLink`s that sit side by side when they fit and wrap at narrow widths or large text, each keeping its 44 dp target,
focus ring, and underline on hover. The group is shifted left by the links' padding so the first label lines up with the
body text. Forgot password stays on its field's label and Delete account in its own row. A step that can leave someone
with no way through ends with a `SupportNote`: "Lost access to all of these? Email" with the support address as an
underlined `InlineAction`, not a link inside the text, which showed no keyboard focus on the web. It states no recovery
policy. Sign-in and security is a page of titled cards of rows (`SettingsSection`: Sign-in methods, Two-step
verification, which also holds the passkeys, and Devices), each row 76 high: a name, its state under it, and a tonal
pill (`RowAction`) at the end, with a `divider` hairline between rows. Pills that remove something use `danger` for
their label. Sign out of this device lives on the Settings list, not here, and Sign out on all devices is one quiet
tonal pill under the Devices card. Delete account is its own quiet row behind a hairline and opens its own page: what
happens, a checkbox to tick, and a `DangerButton` that stays off until it is ticked, beside a tonal Keep my account. Use
`DangerButton` once per view, only for what cannot be undone, and never with a trail. Passkeys are their own card
(`PasskeysSection`), not rows among the security settings: one row per passkey, newest first, named for the device that
made it ("Chrome on macOS", "Pixel") unless its owner renamed it. Under the name sit its kind (synced passkey, this
device only, security key) with the day it was added, then when it was last used or "Not used yet". Remove is the pill
at the end. The last row adds one, with a hint while there are none, and says so plainly on a device that cannot. While
one is being added the row says what it waits for in words, never a spinner: "Opening…" until the device's sheet
returns, then "Saving…" until the API has verified it, announced politely, with every button off. The new passkey joins
the list at once, newest first. A device that is known to hold one of the account's passkeys does not offer the row at
all, and with exactly one known its row starts with "This device". Web shows Connect on the Google row, since the
browser has no native sheet: it sends the page to Google and back to Sign-in and security, which then says Connected or
why not. Every row of the page is 76 high, passkeys and devices included, so the cards line up. **Opening without
waiting.** A screen that shows an account opens with what it showed last time and reads again behind it (stale while
revalidate): no placeholder, no spinner, and the page is replaced only when the new data arrives. Placeholders
(`shimmerEffect`) are for a first look with nothing to show, and keep the size of what replaces them so nothing jumps. A
failed read behind a page that is showing keeps the page and says so; only a failed first read replaces it with an error
and Try again. The name in Settings never shows a generic word that later turns into a name: it shows the remembered
name, or a bar while it is being read, and "Signed in" only when it cannot be read.

**Settings rows on a phone.** Under 28em a row's words ask for 8em and its control drops under them when that does not
fit, so a long address is never squeezed to a letter a line. A row's switch stays beside its words.

**Status pages (web only).** The centred error and offline pages have one primary button, the way out, and a second plain
one at 48 px high with 15 px text (52 and 16 on phones), as the static 404 draws them.

**Settings.** One page for what a person configures, replacing the Profile and Account pages (WebSettings,
WebMSettings). Three parts: Public profile, Sign-in and security, Appearance. A guest has only Appearance, under an
invitation to sign in. On a computer it is the page's `h1` and the parts as a side column (224 px, the current one on
`control`), and the part at the right in the 720 px reading column: an `h2` with a line under it, then groups whose
titles are 17 px `SemiBold` above a `surface` card of 76 px rows. On a phone it is a list: the account card that opens
the profile, the parts, the theme as a three-segment control (Light, System, Dark), About (the Web app's pages and the
legal pages), Community (YouTube as a wide row, the others as outlined pills), Sign out, and the version, with the
bottom bar. A part is a screen of its own with Back. It keeps the bottom bar on the web and has none in the apps, and
the web phone shows Appearance in the list.
Sign out is in the account menu on a computer and at the foot of the list on a phone, and the footer holds the community
and About links on a computer. The account menu's first row is the signed-in player: avatar, name, email and a chevron,
one link to the profile that fills on hover like every other row. The name is the public profile's display name, else
its username without an @, else the first email address, else "Signed in". It is never the name from sign-up. The email
sits under it and is left out when it is the name. Settings' account card and the apps name the player the same way.
Settings and the theme share a group, so a signed-in
menu has three dividers and a guest's has two. Public profile follows the one field pattern (the label above in muted
type, a counter at the end of its row), a primary Save changes with the trail and Discard, and below them Who can see
it: a card of switches that save right away. Save sends only what changed, is read-only while it saves ("Saving…"), says
"Saved" to a screen reader once, and shows a refusal as the field's own error line with focus moved to that field and
the typed text kept. A switch shows the new state at once, and a refused one goes back with its message under it (a
missing username also moves focus to Username). The photo row keeps its buttons off and says upload is coming soon, and
nothing is ever filled in from a sign-in provider: the display name starts empty.

On the web the page starts 32 px under the header with the running head across both columns, and the title and links
24 px under it. The side column (224 px, 56 px from the part, which is at most 720 px) stays in view under the header
(`useStickyRail`) only while all of it fits the window, since a stuck column taller than the window always has links
off screen that Tab can still reach. Under 900 px it is a wrapping row of 44 px links, 4 px apart, above the part with
12 px under the title and 32 px below the links. A phone's list names its groups (Account, Appearance, About,
Community) as strap lines, still `h2`, and each part has the 64 px bar, 8 px, the way back "Settings", and the part's
blocks 24 px apart (20 px for Public profile). The guest's name is 17 px Bold, 16 on phones. "This device" is the
outline tag. Save changes and the chosen theme card keep the trail, as the board draws them.

**Profile (public).** Someone's profile (WebUser, WebMUser and the boards beside them) is one page for everyone, at
`/u/{handle}`. The picture is the initial of the name on `control` (96 dp, 72 on phones, no photo upload yet). The name
is the page's `h1` in 32 px `Bold` (28 on phones), with `@username · Joined March 2026`
under it in muted type and the bio under that, which is plain text and keeps its line breaks. On the web the header
wraps, with the text at least 360 px wide, 24 px between rows and 28 px between the picture and the text, so the actions
drop under the name when the row is short. Share and More (a circle with three dots, only on other people's profiles)
sit at the end on a computer and in a bar with Back on a phone. Your own profile has Edit profile, which opens Settings:
a button before Share on a computer, and on a phone a round pencil of 44 dp in the bar, before Share and 8 dp from it
(WebMUser draws the owner's bar as Back, then the pencil and Share). It also has a Public or Private outline
tag, the word alone at every width. The tabs are pills on `control`, the current one filled inverse with a check, each
with its count, and they scroll sideways where they do not fit. A count on a tab or a status chip is a 15 px
italic numeral, quieter than its label. On the web a tab's text runs "Games60" together, and
its accessible name is "Games 60". On the web
the tabs are one page: a tab changes only what is under it, the header, the scroll and the focus stay, and a tab shown
again has its games at once. Overview
shows Playing now, Recently completed, Lists, and Wishlist, each leaving the page when its part is off or empty. Games
is a grid of seven covers with status chips as a radio group, Sort, "Showing N of M" and Load more, and the Wishlist is
the same grid without chips. Someone else's list is a page of its own (WebListUser, WebMListUser), with no profile
header, tabs or Sort: on a computer a running head with the owner's name, which leads to the profile, the title with its
game count and Share at the right, the note, an owner row (initial, "List by Owner" linking to the profile, "· Updated
Dec 12, 2026"), the games, Load more and the read-only note. On a phone (web, Android, iOS) a bar with Back, the title
and a round Share (the web adds the owner's name as a running head under it), then the note, the owner row "List by
Owner · N games · Updated Dec 12, 2026", a grid of three and the note. Nothing private is ever drawn: a profile that is
private, unknown, or hidden answers with the same page that is not available, which names nothing, and only the owner's
own private profile shows their header with a notice and the way to Settings. First loads hold placeholders the size of
the covers, a failed first read says why with Try again, and a failed read behind a page that is showing keeps the page.
A list card on a profile is its own: a card in a grid of 300 px columns (one column on phones) with the covers stacked
on top, 84 x 112 px offset 56 (60 x 80 offset 44 on phones), then the name and the count. The Sort control is the
Library's. On a phone Share is always in the toolbar (owner decision D22a), and the Lists section of the overview has no
See all there, as WebMUser draws it. On Android and iOS the screens follow the phone boards on every width, in the page
column. The profile's pills are 40 px tall with the current one at weight 600 and the others 500, its covers' names take
one line (13 px on a phone, 14 px on a computer) 10 px under the cover, and the page's blocks sit 40 px apart on a
computer and 28 px on a phone. On Android Playing now has covers of 140 by 187 dp, Recently completed and the Wishlist
covers of 116 by 155 dp, each rail with the next one peeking, the toolbar's round buttons are 44 dp inside 48 dp targets
in a 64 dp bar with the picture 8 dp under it, the blocks are 28 dp apart, the tabs are 40 dp, and See all is muted. The
Lists heading ends 19 dp above its first card, as a shelf's does above its covers. Settings and Public profile use the
same 64 dp bar and start 8 dp under it, and the guest and account cards have a 52 dp picture. A list's covers are the
library's stack on every platform, at the profile's size.

**List visibility.** A list is private until its owner says otherwise. The New list and Edit list dialogs end with a
switch, "Show on my public profile", and a list shows a Public or Private tag. The choice is saved with the list and
works offline like its name.

**Edit list on the web.** The dialog stays open while it saves: Save reads "Saving…", the text is read-only and the
switch and Delete are off, and Cancel and Close still close it, with a toast telling how the save ended. It closes by
itself only when the server holds what was typed, or at once when nothing was touched. Otherwise it keeps every typed
character and says why in a line above the buttons, announced again each time, in the words of the state: the list
changed ("Not saved, because this list changed since you opened it. Check it, then save again.", and "The list is
private now. The rest is not saved, …" when the switch was turned off first), the answer was lost ("We can't tell if
this was saved. Check your connection, then save again."), the server asked to wait or could not, or the list is gone.
Under each field that differs from what the dialog showed, tied to it, a line says "Saved now: …" with the value the
server holds ("Saved now: no description", "Saved now: Public" for the switch). "Delete list?" asks inside the same
dialog, so Cancel brings back the form with its text, the browser's Back returns from the question to the form, and a
second Back closes the form. A form of one account is closed, with its text, when another account signs in or this one
signs out. A long value in a "Saved now" line wraps inside the dialog, and a dialog taller than the window scrolls inside
with its buttons within reach (checked at 320 by 568, 375 by 667 and 844 by 390, and at 200% text). It uses the dialog's
existing classes, and the dialog's scrolling is a few lines on `.bd-list-form`.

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
(`ComingSoonToastHost`), centered and clear of the bottom bar. On the web's phones it is 12 px above the bar.

**Toasts with an action.** The library's toast is the same inverse pill with one underlined action at its end, such as
Undo or View list, with a 44 dp target. It stays 6 seconds, or 4 without an action, on every platform (`ToastTimes`).
In the apps it waits while a sheet or dialog covers the page (`LibraryNoticeHost`, `Toast`).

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

**Game log.** A game in the collection has one pill under its buttons with up to two of the verdict, the hours and the
platform, or a dashed "Add verdict, time, platform" (`GameLogLine.tsx`, `GameLogLine.kt`). It keeps its height while the
page's details load, and a page whose details failed has none. It opens the editor (`GameLogEditor.tsx`,
`GameLogEditor.kt`): a dialog at most 560 wide on a wide screen and a sheet on a phone, with the game's name kept at the
top and Cancel and Save at the bottom, unless the window is too short for both and the fields. Nothing is saved before
Save, and leaving with changes asks first: Cancel, the close button, Back and a tap outside. With changes made the sheet
in the apps takes no swipe. When the game has left the collection on another device, the editor keeps the typed text and
only Close is left. Fields have the edges of the app's text fields. They are 48 tall in two columns, or one where a
column would be too narrow (9.5rem on the web). A choice opens its list under the field, or as a sheet over the editor
on phones (`EditorSelect.tsx`, `GameLogChoiceField.kt`), and "Not set" clears a copy or a platform. Dates use the
platform's own control with a Clear link: the browser's date field, the Material date picker on Android, and the system
date picker in its own sheet on iOS. The achievements switch shows an empty box when off, and turns yellow with a check
when on. The focus ring of the line and the editor is Ink on the light theme. In the apps a save closes the editor and
shows "Saved", also without a connection, and a date the server refuses is taken back with a notice.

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

**Links.** In running text, links use underlined `text`. Data credits use `InlineAction`, which underlines on hover and
press. External destinations carry an arrow.

## Motion

All transitions take `Dimens.MOTION_MILLIS` (120 ms). The primary button lifts 1 dp on hover and slides 2 dp when
pressed. Cover cards lift 3 dp on hover. The theme switch's selected circle glides. Nothing flashes or pulses, and
nothing loops, except the web's BD scan, which runs three times and rests (BD).
With reduced motion on (`prefersReducedMotion()`), keep every state and drop the movement.

## Accessibility

- Touch targets are at least 44 dp. Every clickable shows hover, press, and keyboard feedback through the theme ripple
  (`LocalIndication`), except `InlineAction`, which underlines its label instead; keyboard focus draws the 2 dp cyan
  ring with a 3 dp offset (`focusRing`).
- Use real semantics: radio roles for pickers, tab roles for Related, a selected state on the current navigation
  item, and a description on every icon-only button.
- Never use color alone for state. A chip's selection shows a checkmark, an option pill shows a ring and a heavier
  label (and says it in its radio state), and radios show a dot.

## Writing

Sentence case. Buttons start with a verb ("Add to collection", "Sign in"). Dates as "Oct 29, 2026". Durations as
"~18 h". Counts follow the label ("DLC and expansions 8"), except on the web, where a Count beside a title is the
number first ("33 games"). No exclamation marks and no "please".

## Components

| Component | Source |
| --- | --- |
| Primary, secondary, text, and icon buttons | [`Buttons.kt`](../../shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/components/Buttons.kt) |
| Chip (selectable) | [`Chip.kt`](../../shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/components/Chip.kt) |
| Tag (static, outlined) | [`Tag.kt`](../../shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/components/Tag.kt) |
| Slanted tag (hero status) | [`SlantedTag.kt`](../../shared/src/commonMain/kotlin/dev/vladleesi/braindanceapp/ui/components/SlantedTag.kt) |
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
| Tag: yellow, outline or ink, slanted, optionally a rank or small (web only, replaces every badge and pill used as a label) | [`Tag.tsx`](../../webApp/src/app/components/ui/Tag.tsx) |
| Running head | [`RunningHead.tsx`](../../webApp/src/app/components/ui/RunningHead.tsx) |
| Count beside a title (web only) | [`Count.tsx`](../../webApp/src/app/components/ui/Count.tsx), stories in [`Count.stories.tsx`](../../webApp/src/app/components/ui/Count.stories.tsx) |
| Library's side column, title row and phone tabs (web only) | [`LibraryNav.tsx`](../../webApp/src/app/components/library/LibraryNav.tsx), [`EmptyBlock.tsx`](../../webApp/src/app/components/library/EmptyBlock.tsx), stories in [`Library.stories.tsx`](../../webApp/src/app/components/library/Library.stories.tsx) |
| BD, the mascot, as a picture (web only) | [`Mascot.tsx`](../../webApp/src/app/components/ui/Mascot.tsx), files in [`docs/branding/mascot`](../branding/mascot) |
| Cover card and its tags, the date plate | [`CoverCard.tsx`](../../webApp/src/app/components/ui/CoverCard.tsx), [`cards.tsx`](../../webApp/src/app/components/browse/cards.tsx) |
| Poster headline and last scene (web only) | [`PosterHeading.tsx`](../../webApp/src/app/components/ui/PosterHeading.tsx), [`LastScene.tsx`](../../webApp/src/app/components/ui/LastScene.tsx), stories beside them |
| Home banner (web only) | [`HomeHero.tsx`](../../webApp/src/app/components/browse/HomeHero.tsx), [`heroModel.ts`](../../webApp/src/app/components/browse/heroModel.ts) |
| Development note on Home (web only) | [`DevelopmentNote.tsx`](../../webApp/src/app/components/browse/DevelopmentNote.tsx), [`developmentNoteStrings.ts`](../../webApp/src/app/components/browse/developmentNoteStrings.ts) |
| Text links and external links | [`TextLink.tsx`](../../webApp/src/app/components/ui/TextLink.tsx) |
| Event and giveaway heroes (web only) | [`DetailParts.tsx`](../../webApp/src/app/components/detail/DetailParts.tsx), stories in [`ArtHeroes.stories.tsx`](../../webApp/src/app/components/detail/ArtHeroes.stories.tsx) |
| Links page (web only) | [`LinksPage.tsx`](../../webApp/src/app/pages/LinksPage.tsx), [`links.css`](../../webApp/src/app/components/browse/links.css) |
| Releases' week and the planned panel (web only) | [`WeekList.tsx`](../../webApp/src/app/components/browse/WeekList.tsx), [`PlannedPanel.tsx`](../../webApp/src/app/components/browse/PlannedPanel.tsx), [`PlannedParts.tsx`](../../webApp/src/app/pages/PlannedParts.tsx), stories in [`PlannedPages.stories.tsx`](../../webApp/src/app/components/browse/PlannedPages.stories.tsx) |
| Hero breadcrumb and section header | [`Breadcrumb.tsx`](../../webApp/src/app/components/ui/Breadcrumb.tsx), [`SectionHeader.tsx`](../../webApp/src/app/components/ui/SectionHeader.tsx) |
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
| Outline static tags and mark current selections with a checkmark. On the web a label is a slanted Tag: yellow for what stands out, outline for a quiet state, Ink on a picture | A selection chip with a trail, or a rounded badge as a label on the web |
| Detail heroes in the theme's own colours, art in color | Desaturate or wash out the art |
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
