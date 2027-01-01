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
- A JSON file that holds one name twice in an object is refused as `repeated`.
- The numbers of a JSON file are kept as they are written when a number type would change them.

The names of columns, statuses, and stores that a reader knows are in `webApp/src/app/importFile/knownWords.ts`, and the
platforms in `platforms.json` beside it.
