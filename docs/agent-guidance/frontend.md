# Web frontend

- Prefer semantic HTML and native controls. Verify accessible names, focus,
  keyboard use, and relevant loading, empty, invalid, and failure states.
  Exercise assistive technology when semantics or announcements change. Run the
  project's accessibility checks when configured; they find only some barriers.
- Lay out by available space and content; check text zoom, contrast, reduced motion,
  themes, and input methods. Preserve essential content/links without JavaScript
  where progressive enhancement is supported. Reuse existing design tokens and
  components.
- Where visual regression tests exist, cover the supported themes, viewport
  widths, and zoom levels for changed shared components or pages. Update
  baselines only for intended changes after reviewing the image diffs.
- Clean up listeners, observers, timers, and obsolete requests; prevent duplicate
  subscriptions and stale responses overwriting new state. Isolate storage/network
  failures from unrelated interactions.
- Preserve history, reloadable deep links, and URL/base-path contracts; persist
  navigation information needed after reload.
- Measure production output before optimizing. Reserve media dimensions, size/
  compress assets, and defer noncritical work; avoid speculative preloading/caching.
  Use immutable caching only for URLs whose contents never change. Set HTML
  freshness and asset retention so supported clients can load the URLs they receive.
- For public indexable pages, keep titles, descriptions, canonicals, structured
  data, feeds, and sitemaps accurate and consistent with visible content.
