# Shared import cases

What a reader of an imported file must give. The web reader (`webApp/src/app/importFile`) runs every case in
`webApp/src/app/test/importCases.test.ts`, and a Kotlin reader has to pass the same ones. All data here is made up.

A case is a folder with one input, `input.csv` or `input.json` for a file and `input.txt` for a pasted list, and an
`expected.json`. Inputs are bytes: some are UTF-16 or Windows-1252 and some end their lines with CR LF, so no tool
should rewrite them (`.gitattributes` keeps git from it). Every case is read as if today were 2026-12-30.

Instead of an input, a case at a limit has a `recipe.json`: `input` is the name the file would have, and `parts` are
pairs of a text and how often it stands, in order, with `{n}` counting from 1 in each part.

`expected.json` holds either `problem`, or `opens` with the number of rows and columns for a file that is only meant
to open, or these, in the shapes of `importFile/messages.ts`:

- `opened`: the `choices` and `questions` that opening the input gives, before the player answered anything. Both are
  exact: a guess or a question more or less is a failure.
- `summary`: what opening the input gives.
- `choices`: the reader's guesses with every open question answered. Wherever the reader guessed something, it is the
  same here.
- `rows`, `leftOut`, `changed`: what `choices` gives.
- `download`, only where the file of left-out rows is checked: the `rows` asked for, and the `text` it must be.
- `splitCommas`, only for a list of one line with commas: the player's answer, given when the list is opened.

Order matters everywhere. Words, stores, and platforms are listed by how many rows have them, then in the file's order,
with the empty status after words of as many rows. Changes are listed in the order of `ChangeKind`.

What a reader does with a value, in every case: it reads it right, asks about it, or lists it in `changed`. So:

- A cell that only says that there is nothing (`-`, `N/A`, `?`, `null`, and the like) is empty, except as a title, a
  status, or notes.
- A cell over 10,000 characters is cut. Only titles and notes are read from it, any other use of it is listed or asked
  about, with `…` behind what was kept.
- Status words and store names are compared whole. Where two are shown the same, the later one gets ` (2)`, and the
  choices name each as it is shown.
- More than 20 different names in one cell of stores are one unknown name.
- A word for nothing says nothing only as a whole part of a cell of stores: in `Steam N/A GOG` it is part of one name.
- A column named for both hours and minutes, as `Hours:Minutes`, gives no unit: only a playtime that says its own is
  taken, and a plain number is listed.
- `Ubisoft Connect`, `EA app`, and `Battle.net` are another digital store, in every file.
- A JSON file that holds one name twice in an object is refused as `repeated`.
- The numbers of a JSON file are kept as they are written when a number type would change them.

A reader also knows the files of Backloggd (as the extension Toolkittd writes them), HowLongToBeat, Grouvee (CSV
and JSON), and Playnite (as the add-on Library Exporter Advanced writes them), by all the column names it needs, each
exactly once, in any order. Playnite's are `Name`, `Platforms`, and `Sources`, with at least one of `Completion Status`,
`Time Played`, and `Installed`, in English. Their cases start with `known-`. In such a file:

- `summary.from` names the tracker, and `summary.columns` are the columns as read: `Status` and the other columns made
  from the file's own first, then the rest under the file's names. The download keeps the file's own columns.
- Every name and value a reader takes from these columns, notes aside, is cleaned as a cell is before anything compares
  it, so that a control character never turns a shelf of the player's own into a status. Which shelves are Grouvee's own
  is told by the name exactly as written: one that only looks like `Playing` once clean is the player's.
- A column is made only of what the file has, so Playnite's file without `User Score` has no `Rating` column.
- The status is the first of Playing, Completed, Paused, Dropped, Played, Backlog, and Wishlist that the game is on, and
  the others are listed as `statusPicked`. Playing beside Completed, Retired, or Played is one word, such as
  `Playing and Played`, which is asked and never shares its answer with other words. "Played and mastered" is completed
  in these files only.
- A list that is no status is asked where it is alone, and listed as `shelfDropped` beside a status. Such are a shelf or
  a tab of the player's own and Backloggd's `Replay`, a column a file may be without.
- A tab of HowLongToBeat, or a shelf of Grouvee other than its `Played`, `Playing`, `Backlog`, and `Wish List`, is never
  read as a status. One named like a status goes by its name with ` (tab)` or ` (shelf)` behind it.
- Two rows of one game get the word of the lists of both. A game is one by its number, where it is one the import takes,
  and for HowLongToBeat and Playnite, which have none, by its title. A row that is joined with no other keeps its own
  lists. A question about statuses counts games, not rows, and names a title once for one game.
- A game on no list is a played one when any of its rows has hours, and every row of it takes that answer. Those rows
  are not among the ones without a status, which are counted and answered apart.
- A score is out of the tracker's best: 10 for Backloggd, 100 for HowLongToBeat, 5 for Grouvee. 0 is none.
- The hours of HowLongToBeat are the longest of its four times, of Backloggd its two total columns, and of Grouvee the
  seconds of all plays. A `unit` of `none` saves no hours from any of them.
- Grouvee's plays give the first start and the last finish, and several are listed as `playsJoined`. Each play and each
  day of one is checked by itself, and what cannot be taken is listed. The platform is the names of all plays and of the
  `platforms` cell together, each once: one name is read, several are listed as `platformList`.
- Playnite's statuses are `Not Played` and `Plan to Play` (backlog), `Playing`, `Beaten` and `Completed` (completed),
  `On Hold` (paused), `Abandoned` (dropped), and `Played`, which is asked. Any other is the player's own and is asked by
  its name, also where another file's reader would know the word. Each status that is not kept is `statusPicked`. A
  status of the player's own also stands before `Not Played` and `Plan to Play`, and so does an empty status with
  playtime, which is then asked about as a game played under no status.
- Playnite's `Time Played` is whole seconds, and 0 is none. `User Score` is out of 100. `Last Played` and `Added` are no
  start or finish day.
- Playnite's `Sources` are the stores. Its platforms stand in one cell, joined by `, `. Of several, PC is taken where it
  is among them and the store sells for PC only (Steam, GOG, Epic, Ubisoft Connect, EA app, Battle.net), and the others
  are listed as `platformDropped`. Otherwise none is taken and the cell is listed as `platformList`.
  `PC (Linux)` is Linux, `Microsoft Xbox` the first Xbox, and `Sony PlayStation` the first PlayStation.
- One game is made of the rows of one title. Their playtimes are added up and given to one of them, since Kotlin drops
  a row that is like another. A copy listed twice counts once: rows of one store and platform, where an unknown or
  missing platform may be any platform of its store. The longer playtime stays, and the other is listed as
  `hoursRepeated`. No store is a store of its own, and GOG and GOG.com are one. A note that two rows share is taken
  once.
- The platform of such a game is that of the row played longest. Where that row names several, it is the one of them
  that the rows naming a single platform name, if they all name the same. A longest played row that gives no platform
  this way leaves the game without one. Where none was played, it is that of the row whose status says more, then of the
  first, among those that name a single known platform. A row with another platform keeps none and is listed as
  `platformDropped`. A row whose several platforms hold the game's is not listed.
- A JSON file is Grouvee's when it has `export_format_version`, an `account` object, and a `collection` whose games all
  have `shelves`. Only that list is read then, with an object inside a game as one cell. A game without `igdb_id` is a
  row without a number. Any other file with a `collection` is read as every JSON file is.

The names of columns, statuses, and stores that a reader knows are in `webApp/src/app/importFile/knownWords.ts`, and the
platforms in `platforms.json` beside it.
