# Analytics events

Every event Braindance counts, when it is sent, what it holds, and which question it answers. The web app counts with
Google Analytics for the people who allow it. The Android and iOS apps send nothing yet: their shared code is ready to
report each action below, as [Where each action is reported](#where-each-action-is-reported) says, and no host has
registered a counting service. How the script loads, how a build switches counting off, and error reports are in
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

## Where each action is reported

The same shared class reports an action on every platform, and the table of scenarios in `core`'s test support
(`CountedScenarios.kt`) holds the web's online path and the phones' offline path to the same events. A part that counts
more adds its actions and rows there.

| Action | Event | Web | Android and iOS |
| --- | --- | --- | --- |
| Sign in or sign up | `login`, `sign_up` | `AuthRepository`, when the session is stored | The same class. The graph gives it the app's one `AnalyticsGate`, as it does every reporter below |
| Search | `search` | `GameSearchViewModel`, when the answer is shown | The same class |
| Make the profile public | `make_public` | `ProfileSettingsViewModel`, when the backend confirmed it | The same class |
| Add a game, make a list, make a list public | `library_add`, `list_create`, `make_public` | `RemoteLibraryRepository`, when the server answered the press | `SyncEngine` of the offline library, when the server answered the sync and the device committed the answer |
| Import games | `library_import` | `ImportViewModel`, once for each import, when its result shows | The apps have no import yet |
| Page, link, share | `page_view`, `open_link`, `share` | The page | Not reported yet |

On the phones the offline library reports once, after the transaction that holds the server's answer committed. An add
made offline is reported when the server confirms it, also after a restart, and is lost, not repeated, if the app ends
between the commit and the report. It counts what the server's `applied` answer made new, judged by what the device
knew when the request was read:

- A game is an add when the device did not know the game on the server and the answer says the change made it: its
  `version` is 1, or its `added_at` is the change's own time. A game that another device had added is at version 1
  with an older `added_at`, so a change of it from here answers above version 1 and counts nothing. A retry whose first
  answer was lost is answered `ignored`, or with an older `added_at` and a higher version when the player changed the
  game meanwhile, so it is not counted either. If the player instead moves that game between the wishlist and the
  collection before the device has heard of it, the move starts `added_at` again at its own time and counts once, with
  the new status. If the feed delivered the game first, nothing counts.
- A list is made when the answer is its version 1, and made public when the device knew it as private.
- Undo of a removal is not an add when the phone knew that the server held the game: its last answer said so when the
  removal was pressed, or the server answered the removal as applied, which may come after the Undo. The phone keeps in
  memory, for the game, that the server held it and that Undo put it back. A status change, a move, a removal and
  another Undo leave both as they are, so removing and putting back again is still no add, before or after the next
  sync. Both are read when the request is built, so a press made while it is on its way changes nothing about it. Only
  the player's own add by hand, a press from outside the library, ends the second. An Undo that takes back the removal
  of an add the server has not made yet, such as one made offline, counts like that add.

It also leaves out a status change of a game that was in the library, what another device did, a list made private, and
a rename. A counting service that fails never fails the sync, the sign-in or the search it counts.

## Events

| Event | Sent when | Parameters | Question it answers |
| --- | --- | --- | --- |
| `page_view` | A page is opened. Menus, dialogs, and the picture viewer are not pages. | `page_location`, `page_title`, `page_referrer` | Which pages do people use, and where do they come from? |
| `sign_up` | A sign-in that created an account succeeded. | `method` | How many visitors make an account, and how? |
| `login` | A sign-in to an existing account succeeded. | `method` | Do people come back to their account? |
| `search` | Braindance answered a search. | `results` | Do searches find something? |
| `library_add` | The server confirmed that a game entered the library because of a press. | `status` | Do people start a library, and with what? |
| `library_import` | An import added, moved or updated games. | `import_source`, `games` | Do people bring their library with them, and how much of it? |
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
| `import_source` | `picks` (chosen by their covers), `paste` (a pasted list of titles), `file` (a CSV or JSON file) |
| `games` | `1-9`, `10-99`, `100-999`, `1000+` |
| `content_type` of `share` | `game`, `giveaway`, `event`, `games` (a full list, such as Popular), `events`, `list`, `profile` |
| `content_type` of `make_public` | `profile`, `list` |
| `destination` | `giveaway`, `store`, `game_site`, `event`, `youtube`, `discord`, `reddit`, `x`, `bluesky`, `threads`, `github`, `email`. `youtube` covers the channel link and the newest video on About. |

`games` is how many games the server says the import added, moved or updated. It is a range, and which games they
were is never sent.

`results` is a range because the exact number says little more. Many answers of `0` mean that games or spellings are
missing, which is worth fixing.

### What an event does not count

- `sign_up`: a new account made with Google in a browser counts as `login` when the backend is older than 0.27.0, whose
  first refresh does not say that the account is new, or when the account was made more than a minute before the browser
  came back. The number of accounts in the backend is exact.
- `library_add`: a change of status, a removal, Undo, a game that another device had added, and an add whose answer was
  lost, except that moving it between the wishlist and the collection before the phone has heard of it counts once, as
  the section above says. Adding a game again after its removal is not counted on a phone whose clock is still ahead of
  the server's when the change is sent: the server revives the entry at a version above 1 and dates it by its own
  clock. Three cases on the phones count too much:
  - A removal that was sent, taken back with Undo, and not sent again before the app ended counts as an add after the
    restart, because Undo is remembered in memory only.
  - A game that another device had added and this one had not pulled, and that is moved here between the wishlist and
    the collection, counts as an add, because that move starts `added_at` again at the change's own time.
  - A change of status, a move, or an Undo of either can count as an add when another device removed the game and the
    phone learned it before the change was sent, because the server then makes the game again.
- `library_import`: an import that changed nothing, and one whose page was closed or reloaded before its result
  showed. Games that arrive after it was counted, by trying a put-off game again, add nothing. An import counts no
  `library_add`. When the answer to a saved batch was lost and the rest went in under a new import, the games found in
  the library count as added.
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
   `method` and `content_type` are built in. `results`, `status`, `destination`, `import_source`, and `games` are
   registered by hand.
5. Update the box's words (`cookieBoxStrings.ts`) and the privacy policy when it collects something they do not name, and
   raise `AnalyticsChoice.TEXT_VERSION` in the same change, so everyone is asked again.
