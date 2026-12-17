# Security and dependencies

- Match browser defenses to threats: safe DOM sinks, restricted content policy,
  secure cookie attributes, CSRF protection, and deliberate authenticated-response
  caching. Browser storage is not a secret vault.
- Record provenance, licenses, and required notices for copied code, fonts, icons,
  assets, and data using existing project mechanisms. Verify intended use and
  redistribution permissions; the project license need not cover third-party work.
- Prioritize exploitable vulnerabilities and affected deployment paths; scope,
  justify, and revisit exceptions. Accept a scanner finding only with the user's
  approval, as an entry for that one finding with its reason and an expiry the
  scanner enforces. State the last day it covers. Reuse checks; propose scanners only for concrete
  risks or coverage gaps without overlapping checks/config noise.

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
