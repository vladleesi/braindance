# README maintenance
- Keep all badges on one Markdown source line directly below the title, with inline image URLs and links.
  This badge line may exceed 120 characters. Do not use HTML or move badge URLs to bottom reference definitions.
- Use Shields.io badges with `style=flat-square` consistently, including dynamic CI and publication badges.
- Keep the opening description and badges accurate when development status, supported platforms, primary technology,
  licensing, release tags, or validation workflows change. Use descriptive badge alt text and relevant links.
- Keep the badge row concise: development status, platforms, Kotlin Multiplatform, published app release, CI,
  Web publication, and license. Prefer dynamic status badges; avoid static dependency versions.
- Filter the app release badge to `app-v*` so historical mobile and independent backend releases are excluded.
  Keep the CI badge tied to the main validation workflow's `master` push runs (`branch=master&event=push`).
- Keep the license badge linked to the License section so first-party scope and third-party exclusions remain clear.
- Track publication through the validated master Web publication check run on `master`, using Shields.io `nameFilter` with
  its full job name. Reusable calls belong to the validation workflow; standalone publication workflow badges miss
  them. Update filters and links when job names or publication flow change.
