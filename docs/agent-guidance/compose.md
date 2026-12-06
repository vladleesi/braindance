# Compose UI

- Render state and emit events; hoist state to the lowest owner needing control.
  Pass values/callbacks to reusable components rather than ViewModels or screen
  dependencies.
- Keep external side effects out of composable bodies. Key effects by restart
  inputs; dispose listeners/resources and use updated callbacks without restarting.
- Match state lifetime: `remember` for composition, saveable state for suitable
  recreation needs, scoped holders for screen/business work. Collect with lifecycle
  awareness where supported. Preserve back navigation, restoration, and deep links.
- Reuse theme tokens (including spacing/shapes), resources, and components. Lay
  out by available constraints; account for text scaling, localization, input
  methods, and window insets rather than device labels/assumed sizes.
- Verify affected semantics, actions, focus, and interaction targets. Exercise
  relevant input methods and assistive technology when semantics or announcements change.
- Use lazy layouts where collections need virtualization. Use stable unique keys
  for moving items and content types for heterogeneous structures. Scope opt-ins narrowly.
- Move costly repeated work out of composition or cache it with correct inputs.
  Check compiler settings before adding memoization. Honor stability contracts.
- Defer scroll/animation/pointer reads to layout/draw lambdas (`Modifier.offset { }`,
  `graphicsLayer { }`, `drawBehind { }`) when composition does not need them. Use
  derived state when composition decisions change less often than inputs:
  `derivedStateOf`, or `computedStateOf` (Compose Runtime 1.13+) for cheap derivations.
- When simplifying layouts, keep containers that provide semantics, clipping,
  insets, or touch targets. Size image requests for the display and preserve the
  loader's variant, freshness, and cache key contracts.
- Prefer existing modifiers; implement custom behavior with `Modifier.Node` over
  `Modifier.composed`. Avoid unnecessary offscreen rendering in scrolling content
  (large translucent layers, blur, shadows, `CompositingStrategy.Offscreen`).
- During Android rendering investigations, use matched runs and traces to attribute
  slow frames. Use overdraw as a diagnostic. Remove redundant fills only when visual
  coverage remains correct through startup, transitions, and insets.
- When a changed application journey affects the existing Baseline Profile
  workflow, update its coverage and regenerate the profile in its own commit, or
  report the gap.
- Where screenshot tests exist, cover the supported themes, font scales, and
  window size classes for changed shared components or screens. Update baselines
  only for intended changes after reviewing the image diffs.

## Braindance

- Keep reusable loading placeholders in the same file as the components they
  represent. Share the placeholder composable across callers so component-specific
  sizes and aspect ratios can stay private. Keep screen-specific loading layouts
  with their screens.
- Use `Dimens.space*` for general Compose padding and spacing. Keep named dimensions for component sizes and other
  specific roles. Add a shared dimension only when it represents a reusable design-system value.
- Name `Modifier` parameters `modifier`. Put an optional `modifier` after required parameters and before other
  optional parameters. A trailing lambda can come last. Use layout slots or data parameters for child elements.
- Keep `BraindanceTheme` focused on applying the theme. Put typography and color definitions in their style files and
  reusable calculations such as line-height conversion in `utils`.
- Lay out screen content in the page column (`ui/components/PageColumn.kt`) with `pageGutter()` instead of fixed side
  padding, and give the top bar the same `maxContentWidth`. Follow `docs/development.md#page-layout` for widths.
- In the Web desktop layout, every screen fills the page column with a feed, a supporting pane, section columns, or
  full-width blocks, while text keeps the readable width. Reuse `SupportingPaneLayout`, `SectionColumns`, the card
  grids, and `ComingSoonCard`'s `maxWidth` before writing a new layout, and keep phone and tablet layouts as they
  are. Follow `docs/development.md#desktop-layout`.
- Keep the Web desktop header (`DesktopHeader`) to what applies on every screen: game search, notifications, and the
  account button. A screen's title, back button, and own actions belong in its top bar below the header. Add no second
  search field or account button to desktop screens, and keep the header's field and Discover on the shared
  `SearchQueryState`. Start searches with `Navigator.openSearch`, and keep the "/" and Ctrl/⌘+K shortcuts working.
- Use `TopAppBar(showBackButton = true)` for screen Back. Match Game Details with `pageGutter()` and
  `Dimens.backTopBarHeight`. Use `Dimens.backTopBarHeightWithInsets` when reserving space under the bar and status
  bar. See `docs/development.md#header-and-sidebar`.
- Keep top-level screen bars compact on desktop. On screens of titles and lists, give the bar
  `ScrollAwayBarLayout` or a place inside the scrolling column, so it scrolls away with the content, and never let
  content scroll under a title that stays. Game, giveaway, and event pages keep their bar over the hero on screen,
  filling as the page scrolls. `ScrollAwayBarLayout` keeps the bar on screen on phones and tablets.
- Keep decorative motion, such as parallax and layout transitions, still when `prefersReducedMotion()` is true, and
  shift scroll-driven effects while drawing or placing, never through recomposition.
- Keep legal links, support, and the data credits in the sidebar's help menu and in Profile's About. Do not add a
  footer bar to the app. A bar that stays on screen needs live state worth watching. The collapsed sidebar shows the
  small mark (`BraindanceMark`) and the expanded one the wordmark. See
  `docs/development.md#header-and-sidebar`.
- Follow the product design rules in `docs/design/README.md`. In the app, use `CornerShapes`
  (`ui/style/CornerShapes.kt`): `small` for imagery, tiles, and rows, `large` for cards and panels, `pill` for
  buttons, chips, and tags, and `CircleShape` for icon buttons. Do not create `RoundedCornerShape` in composables.
  Fill cards with `surface`; use the neutral roles in `Colors.kt` and cyan (`accent`) as the only functional accent.
- Read colors only through the theme roles in `ui/style/Colors.kt` (`foreground`, `background`, `surface`,
  `secondaryText`, `accent`, and the others), so a light theme needs no component changes. Use the fixed colors only
  for brand artwork and for content on photos or video. Add no color literals in components. A new color is a new
  role in `AppColors`. Read roles in composition and pass them into draw code, or read `LocalAppColors` from a
  `Modifier.Node`. See `docs/development.md#theme-colors`.
- Use `PrimaryButton` for the one main action of a view and `TonalButton` for secondary actions
  (`ui/components/Buttons.kt`) instead of styling Material buttons in place.
- Add a `@Preview` for every new UI component, in the same file: an `internal fun <Name>Preview()` wrapped in
  `BraindanceTheme` with static sample data and no-op callbacks. Pass navigation and data in as parameters so the
  component previews without a `Navigator` or ViewModel.

## Compose rendering
- `NavigationScaffold` owns the app background, and `MainActivity` removes the redundant Android window background;
  keep both when changing the root composable or the hosts.
- Every screen shows the canvas color (`background`), which `NavigationScaffold` paints once. The chrome (bottom bar,
  rail, desktop sidebar, system bars) uses the darker `navBar`. Screens and their loading and error states never
  paint a background of their own. Previews, which have no scaffold, may.
- The cache-window helper is `rememberLazyCacheWindow()` in `utils/LazyListStateExtensions.kt`. Pass it as a lazy
  list's or grid's `cacheWindow`; it works on every target. The image loader is `rememberCachedImagePainter`.
- Measure Android rendering with the `benchmarkRelease` build or a release build. Baseline Profile coverage lives in
  `BaselineProfileGenerator` (`baselineprofile`). Regenerate the profile on a connected device with the backend
  reachable: `./gradlew :androidApp:generateReleaseBaselineProfile`.
- Investigate material jank regressions.
