# Report template

Fill every part. Delete none, and write "none" where there is nothing. Put no visitor number, address, account or key in it.

```markdown
# Analytics check: <change or release>

**Answer:** <one sentence: can this ship, and what is still open>
**Tested:** <commit, build, environment, browser or device, date in UTC>

| What | Platform | Result | Evidence |
| --- | --- | --- | --- |
| `search` is sent once, with `results` | Web | Confirmed | webE2e, journey V2 |
| `search` reached Google Analytics | Web, staging | Late | Sent at 14:05 UTC, look again after 2026-01-02 |
| `search` | Android | Not applicable | The app counts nothing yet |

**Before Allow, after No thanks and after Turn off:** <what was sent, and how that was seen>
**Private data:** <what the checker looked for and found>
**Sent twice:** <result, or why the capture could not show it>
**Same on every platform:** <captures compared, and the differences>
**Errors, logs and metrics:** <what was looked at, in which environment and time range>
**Failures:** <steps, expected, seen>
**Not verified:** <what, why, and what would settle it>
**Look again:** <what, where, and when>
**Test data left behind:** <where, and in which environment>
```
