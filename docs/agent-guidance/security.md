# Security and dependencies

- Use safe DOM sinks, a restrictive content security policy, secure cookie
  attributes and CSRF defenses where appropriate. Decide whether and where
  authenticated responses may be cached. Never rely on browser storage to
  protect secrets.
- Verify rights to use and redistribute copied code, assets and data separately
  from the project license. Record provenance, licenses and required notices
  through project mechanisms.
- Generate data derived from external standards with a checked-in script from
  a pinned, hash-verified source, and check it for drift in the project's
  automated checks where it has them.
- Prioritize exploitable vulnerabilities and affected deployments. Reuse
  existing checks. Propose a new scanner only for a specific risk or coverage
  gap. Avoid duplicate checks and unnecessary configuration.

## Braindance licensing and future development
- First-party code uses MPL-2.0. Add appropriate SPDX notices to new eligible source files; use the README's
  alternative notice for formats where inline comments are impractical. Do not modify the official license text.
- Verify contribution rights, including employer/client rights, before relicensing code. Preserve historical
  licenses and previously granted rights; never rewrite releases or history to change their licensing.
- Use `THIRD_PARTY_NOTICES.md` for third-party provenance, permissions, and notices, including dependencies.
  Never claim MPL coverage for external API data, trademarks, or assets with unverified rights. Review native
  and transitive components before distribution.
- When adding, renaming, or removing a file with a third-party license header, such as an adapted icon in
  `ui/style/icons`, update its record in `.github/scripts/check-licenses.py` (for example `LUCIDE_ICONS`) and
  `THIRD_PARTY_NOTICES.md` in the same change. Otherwise CI's license check fails and blocks validation and publication.
- Distributed applications and Web executables need corresponding-source disclosures for the
  shipped revision and their required third-party notices. Executable EULAs must preserve MPL source rights.
- Keep audit reports, ownership confirmations, verification history, and commercial risk assessments in the
  local `no commit` changelist. Public documentation should contain concise contribution/distribution guidance
  and necessary license scope, terms, and attributions. CI must not depend on private audit files.
- MPL permits commercial forks and paid services; publishing source does not require free hosting or API access.
  Verify API commercial permissions and attribution before monetizing third-party data. Add payment or
  authentication functionality only on request; future subscription access must validate store purchases.
