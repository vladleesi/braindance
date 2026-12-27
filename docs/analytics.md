# Analytics events

Every event Braindance counts, when it is sent, what it holds, and which question it answers. The web app counts with
Google Analytics for the people who allow it. The Android and iOS apps count nothing yet. How the script loads, how a
build switches counting off, and error reports are in
[Visit counting and error reports](development.md#visit-counting-and-error-reports). The settings Google Analytics
needs are in [Releases](releases.md#repository-setup-and-first-transition).

## One event for every platform

- An event is one class in `core`'s `analytics/AnalyticsEvent.kt`, with one name, one set of parameters, and one
  meaning. Android, iOS, and the web send that same event for the same action. There is no `web_share` or `ios_share`:
  Google Analytics already says which platform a visit came from.
- Shared code that knows the outcome reports the event. An action that only the screen knows, such as sharing or opening
  a link, is reported by the screen through that same class.
- An event is finished when every platform that counts sends it. A platform that starts counting sends all of them.
- Before you add an event, look for one below that already covers the action, and add a value to it instead.

## Events

| Event | Sent when | Parameters | Question it answers |
| --- | --- | --- | --- |
| `page_view` | A page is opened. Menus, dialogs, and the picture viewer are not pages. | `page_location`, `page_title`, `page_referrer` | Which pages do people use, and where do they come from? |
| `sign_up` | A sign-in that created an account succeeded. | `method` | How many visitors make an account, and how? |
| `login` | A sign-in to an existing account succeeded. | `method` | Do people come back to their account? |
| `search` | Braindance answered a search. | `results` | Do searches find something? |
| `library_add` | The server confirmed that a game entered the library because of a press. | `status` | Do people start a library, and with what? |
| `list_create` | The server confirmed a new list. | none | Do people make their own lists? |
| `make_public` | The server confirmed that a profile or a list became public. | `content_type` | Do people want to show what they play? |
| `share` | The share sheet took a link, a link was copied, or an entry of the Share menu was opened. | `content_type`, `method` | What do people pass on, and where? |
| `open_link` | A link out of Braindance was opened. | `destination` | Do people claim giveaways, visit stores, and join the community? |

Google Analytics adds `first_visit`, `session_start`, and `user_engagement` itself. Enhanced measurement stays off, since
its events would hold raw addresses and would count some actions twice.

### Parameters

| Parameter | Values |
| --- | --- |
| `page_location` | The site and the page's path. A username is `:handle` and a list's ID is `:id`. The first page of a visit also has its campaign. |
| `page_title` | The kind of page, such as `Game`, never the title on screen. |
| `page_referrer` | The page before in Braindance, or only the site that linked here. |
| `method` of `sign_up` and `login` | `google`, `apple`, `email`, `passkey` |
| `method` of `share` | `sheet`, `copy`, `email`, `x`, `bluesky`, `reddit` |
| `results` | `0`, `1-9`, `10+` |
| `status` | `playing`, `completed`, `backlog`, `paused`, `dropped`, `wishlist` |
| `content_type` of `share` | `game`, `giveaway`, `event`, `games` (a full list, such as Popular), `events`, `list`, `profile` |
| `content_type` of `make_public` | `profile`, `list` |
| `destination` | `giveaway`, `store`, `game_site`, `event`, `youtube`, `discord`, `reddit`, `x`, `bluesky`, `threads`, `github`, `email`. `youtube` covers the channel link and the newest video on About. |

`results` is a range because the exact number says little more. Many answers of `0` mean that games or spellings are
missing, which is worth fixing.

### What an event does not count

- `sign_up`: a new account made with Google in a browser counts as `login` when the backend is older than 0.27.0, whose
  first refresh does not say that the account is new, or when the account was made more than a minute before the browser
  came back. The number of accounts in the backend is exact.
- `library_add`: a change of status, a removal, Undo, a game that another device had added, and an add whose answer was
  lost.
- `make_public`: turning something off, and something that was public already. The switches for games and the wishlist.
- `share`: a share sheet that was closed, and a copy that failed. A sheet never says whether the message was sent.
- `open_link`: the legal pages, licences, the credits to IGDB and GamerPower, share targets, which are `share`, links
  inside Braindance, a right click, a click that a handler cancelled, and the links that name no destination above, such
  as Watch on YouTube in the picture viewer and View on GamerPower.
- All of them: people who said no, did not answer, or block Google Analytics. Compare shares and trends, not totals.

## What is never sent

The words of a search, a username, a display name, a list's name or ID, an email address, an account ID, a token, or the
query of an address, except the campaign. The parameters are enums, so other text does not compile. Never set a user ID.

## Links with a campaign

A link to Braindance can say where it was posted, and Google Analytics then shows those visits on their own:

```text
https://braindancegg.com/?utm_source=youtube&utm_medium=video&utm_campaign=launch
```

Only our own fixed codes pass, each name with its own list:

| Part | Meaning | Codes |
| --- | --- | --- |
| `utm_source` | The site or app the link is on | `youtube`, `discord`, `reddit`, `x`, `bluesky`, `threads`, `github`, `habr`, `devto`, `medium`, `hackernews`, `producthunt`, `press_kit`, `newsletter`, `email`, `support`, `sticker`, `card`, `android_app`, `ios_app` |
| `utm_medium` | The kind of place | `video`, `social`, `email`, `referral`, `offline`, `app` |
| `utm_campaign` | What it is for | `launch`, `evergreen`, `release_0_41`, `video_anticipated_2027`, `article_building_braindance` |
| `utm_content` | The exact spot of the link | `description`, `pinned_comment`, `qr`, `end_screen`, `channel`, `announcement`, `welcome`, `pinned`, `post`, `comment`, `sidebar`, `bio`, `readme`, `release_notes`, `about`, `body`, `footer`, `author_bio`, `button`, `signature` |

- `utm_term` is not read.
- The page takes every `utm_*` part out of the address bar once the visit is counted, so a copied link does not carry it
  on and count other people under it. After No thanks, or when Google's script cannot load, it goes at once. While the
  box waits for an answer it stays, so a reload keeps the campaign.
- Write a code in lowercase, exactly as listed. A code that is not on its name's list is dropped, even when it is on
  another name's list, and the other codes of the link still count. This keeps a name, an email address, or a phone
  number in a link from reaching Google. The first of a repeated name decides.
- A link with an unknown code still counts as a visit, with the site it came from when the browser says so, and without
  that code.
- To add a code, add it to `CAMPAIGN_CODES` in `webApp/src/app/analytics/arrival.ts`, to `CODES` in
  `webApp/src/app/test/arrival.test.ts`, and to the table above. It needs a web release, so choose the name of a
  video or an article before that release. Until it ships, a link with the new code counts without it.
- `utm_medium` decides the channel in the reports. A medium with `video` in it counts as Organic Video and `social` as
  Organic Social. Other words can end in Unassigned.
- It works on every page, such as `https://braindancegg.com/links?utm_source=youtube&utm_medium=video&utm_campaign=launch`.
- Never use campaign links inside Braindance, because they would replace where the visit really came from.

## When people are asked

The box shows on the first visit and stays, on every page but the legal ones, until it gets an answer. Then it is quiet:

| After | It asks again |
| --- | --- |
| No thanks, Turn off, or Undo | after 6 months |
| Allow analytics | after 12 months |
| No answer | on the next page or visit |

It also asks when `AnalyticsChoice.TEXT_VERSION` was raised, in another browser or device, in a private window, and
when the browser's data was deleted. Safari may delete it by itself after 7 days without a visit. Anyone can change the
answer under Cookie settings. The answer belongs to the browser and not to the account.

## Add or change an event

1. Write down the question it answers and what you would do with the answer. Without one, leave the event out.
2. Add the class and an enum for each parameter to `AnalyticsEvent`, with a row in `AnalyticsEventTest`.
3. Report it once the outcome is known, on every platform that counts, with a test for success and for failure.
4. Add its rows here. Register a new parameter as an event-scoped custom dimension in both Google Analytics properties.
   `method` and `content_type` are built in. `results`, `status`, and `destination` are registered by hand.
5. Update the box's words (`cookieBoxStrings.ts`) and the privacy policy when it collects something they do not name, and
   raise `AnalyticsChoice.TEXT_VERSION` in the same change, so everyone is asked again.
