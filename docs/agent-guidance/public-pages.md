# Braindance public pages

- Write About, Links, Roadmap and the changelog for players without technical knowledge: the product, and its
  status in plain language, without build steps, framework names, or developer guides. Write the README and `docs`
  for developers.
- Keep these pages current in the same change as the work they describe, using only verified project facts. Never invent
  features, announcements, or dates:
  - When a platform's availability changes, update its status and the FAQ answers in
    `webApp/src/app/components/about/aboutStrings.ts`, and its row on Links.
  - When features change, update the lines on About that describe them.
  - When work moves to the next roadmap milestone, move `current` in `webApp/src/app/components/about/roadmap.ts`. Keep
    milestones without dates.
- The privacy policy, its services list and the terms are static files in `webApp/src/jsMain/resources` (`privacy/`,
  `privacy/services/` and `terms/`). Keep them current in the same change as the work they describe, in both
  repositories:
  - When the apps or the API start or stop collecting, storing, sending, or deleting personal data, or change how
    long they keep it, update the policy's matching sections.
  - When a service that handles personal data is added, removed, or replaced, or where it runs changes, update the
    services list. The policy names such services only by category and links to the list. Services people use
    directly, such as sign-in providers, YouTube, and crash reports, stay named in the policy.
  - Set "Last updated" on each changed page to the UTC date of the change. The services list stays `noindex` and out of
    the sitemap and `robots.txt`. The sitemap lists the policy and the terms only for a site at
    `https://braindancegg.com`, without dates.
  - Describe only what the code does. A planned feature reads as planned, never as available.
