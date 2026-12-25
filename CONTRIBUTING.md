# Contributing to Braindance

You can help improve Braindance by reporting bugs, suggesting features, and sharing usability feedback. You do not
need to build the app to give feedback; you can use the [web app](https://braindancegg.com/).
Please follow the [Code of Conduct](CODE_OF_CONDUCT.md).

## Report a bug

For security issues, follow the [security policy](SECURITY.md) instead of opening an issue.

Search [existing issues](https://github.com/vladleesi/braindance/issues) first; if someone has reported the same
problem, add any useful details there. Otherwise, [open a bug report](https://github.com/vladleesi/braindance/issues/new?template=bug_report.md)
and describe:

- What you were trying to do, what happened, and what you expected.
- Steps to reproduce the problem, if you know them.
- Your platform and browser or operating system, plus the app version if known.
  For the web app, the page URL and approximate time can help.

Screenshots can help explain a problem. Logs are optional; remove credentials and personal information
from any screenshots, links, or logs before sharing them publicly. Partial reports are welcome if you cannot
reproduce the issue consistently or find the version.

## Suggest a feature or share feedback

Search existing issues, then [share an idea or usability feedback](https://github.com/vladleesi/braindance/issues/new?template=feature_or_feedback.md).
Explain what you wanted to do and what would make it easier. Feedback about confusing navigation, unclear text,
or accessibility is welcome. A proposed solution is optional; you do not need a technical design.

## Code and documentation

Braindance does not take code or documentation contributions at the moment. Its code is published to be read, with
[all rights reserved](LICENSE), and pull requests from outside are closed without a review. A bug report or an idea
helps more than a patch.

## Licensing

The maintainer starts new first-party source files with `SPDX-License-Identifier: LicenseRef-All-Rights-Reserved` in a
comment. Where inline comments are impractical, the [README notice](README.md#-license) applies. Preserve third-party terms, and record
origins, modifications, permissions, and required notices in [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).

After licensing changes, run `python3 .github/scripts/check-licenses.py`. It checks notices, not ownership
or complete dependency compliance.
