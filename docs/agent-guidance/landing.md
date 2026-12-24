# Braindance landing

- Write the landing site for players without technical knowledge: the product, its status, and open source in plain
  language, without build steps, framework names, or developer guides. Write the README and `docs` for
  developers.
- When visible landing content in `landing/index.html` changes, set `lastmod` in `landing/sitemap.xml` to that UTC
  date.
  Keep the page's structured data (descriptions and FAQ answers) identical to its visible text, and add no
  hand-maintained version or date that can go stale.
- Keep the landing site current in the same change as the work it describes, using only verified project facts:
  - When finalizing a weekly release or hotfix with user-visible changes, refresh Updates with the three latest notable entries from
    `CHANGELOG.md`, newest first, in short plain language. Never invent features, announcements, or dates.
  - When a platform's availability changes, update its status in Features, the hero's fine print, the FAQ, and the
    structured data together.
  - When features change, update the Features titles and lines and the structured data's `featureList`.
  - When work moves to the next roadmap milestone, move `class="now"` and "In progress" to it. Keep milestones
    without completion marks or dates.
- The privacy policy (`landing/privacy/index.html`), its services list (`landing/privacy/services/index.html`) and the
  terms (`landing/terms/index.html`) exist twice: in `landing/`, and as the web app's static files
  `webApp/src/jsMain/resources/privacy/index.html`, `privacy/services/index.html` and `terms/index.html`. Their text
  is identical, except the header image (`/mark.svg` in the landing, `/favicon.svg` in the web app) and the head,
  where the web app's copies carry a content security policy and `/legal.css` instead of a style block. Until
  `braindancegg.com` is served by the web app, change both copies in the same change, so the way back never serves old
  text. From that switch `landing/` is frozen until it is removed: change only the web app's copies. Going back to the
  landing restores its DNS records first, and then, in one change, brings the text of each landing page up to the web
  app's copy, keeping the landing's own head, style block, and header image. The web app's sitemap lists the policy and
  the terms only for a site at `https://braindancegg.com`, without dates.
- Keep the privacy policy and its services list current in the same change as the work they describe, in both
  repositories:
  - When the apps or the API start or stop collecting, storing, sending, or deleting personal data, or change how
    long they keep it, update the policy's matching sections.
  - When a service that handles personal data is added, removed, or replaced, or where it runs changes, update the
    services list. The policy names such services only by category and links to the list. Services people use
    directly, such as sign-in providers, YouTube, and crash reports, stay named in the policy.
  - Set "Last updated" on each changed page to the UTC date of the change, and, until `landing/` is frozen, `lastmod`
    for the policy in `landing/sitemap.xml`. The services list stays `noindex` and out of the sitemap and `robots.txt`.
  - Describe only what the code does. A planned feature reads as planned, never as available.
- The landing site keeps square imagery.
