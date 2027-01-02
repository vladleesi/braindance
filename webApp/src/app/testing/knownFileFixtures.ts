// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// Made-up games in the columns that Backloggd's extension, HowLongToBeat, Grouvee and Playnite's exporter write.

export const BACKLOGGD = (
    "ID,Game Name,Played,Currently Playing,In Backlog,In Wishlist,Liked,Rating,Mastered,Start Date,Finish Date," +
    "Total Hours,Total Minutes,Playthrough Hours,Playthrough Minutes,Playthrough Hours to Finish," +
    "Playthrough Minutes to Finish,Playthrough Hours to Master,Playthrough Minutes to Master,Replay,Review," +
    "Review Contains Spoilers,Backloggd URL"
).split(",");

export const HLTB = (
    "Title,Platform,Playing,Backlog,Replay,Custom Tab,Custom-2,Custom-3,Completed,Retired,Retired Notes,Start Date," +
    "Completion Date,Playthrough,Progress,Main Story,Main Story Notes,Main + Sides,Main + Sides Notes,Completionist," +
    "Completionist Notes,Speed Any%,Speed Any% Notes,Speed 100%,Speed 100% Notes,Co-Op,Multi-Player,General Notes," +
    "Storefront,Review,Review Notes,Added,Updated"
).split(",");

export const GROUVEE = (
    "id,name,shelves,platforms,rating,review_title,review,review_platform,dates,statuses,genres,franchises,series," +
    "developers,publishers,release_date,date_added_to_collection,url,giantbomb_id,igdb_id"
).split(",");

export const PLAYNITE = (
    "Name,Developers,Publishers,Installed,Completion Status,Platforms,Time Played,Sources,User Score,Notes," +
    "Last Played,Added"
).split(",");

type Row = Record<string, string>;

export const quoted = (value: string) => (/[",;\r\n]/.test(value) ? `"${value.replaceAll('"', '""')}"` : value);

export const csvFile = (header: string[], rows: Row[], separator = ",") =>
    [header, ...rows.map((row) => header.map((name) => row[name] ?? ""))]
        .map((cells) => cells.map(quoted).join(separator))
        .join("\r\n");

export const backloggdRow = (id: number, title: string, more: Row = {}): Row => ({
    ID: String(id),
    "Game Name": title,
    Played: "false",
    "Currently Playing": "false",
    "In Backlog": "false",
    "In Wishlist": "false",
    Liked: "false",
    "Total Hours": "0",
    "Total Minutes": "0",
    "Backloggd URL": `https://example.test/games/${id}`,
    ...more,
});
export const backloggd = (...rows: Row[]) => csvFile(BACKLOGGD, rows);

export const hltbRow = (title: string, more: Row = {}): Row => ({
    Title: title,
    Progress: "--",
    "Main Story": "--",
    "Main + Sides": "--",
    Completionist: "--",
    "Speed Any%": "--",
    "Co-Op": "--",
    Review: "0",
    Added: "2026-01-02 10:00:00",
    ...more,
});
export const hltb = (...rows: Row[]) => csvFile(HLTB, rows);

export const shelves = (...names: string[]) =>
    JSON.stringify(Object.fromEntries(names.map((name, order) => [name, { date_added: "2026-01-02", order }])));

export const grouveeRow = (id: number, title: string, more: Row = {}): Row => ({
    id: String(1000 + id),
    name: title,
    shelves: shelves("Played"),
    platforms: "{}",
    rating: "",
    dates: "[]",
    statuses: "[]",
    genres: "{}",
    igdb_id: String(id),
    ...more,
});
export const grouvee = (...rows: Row[]) => csvFile(GROUVEE, rows);

/** The same games as Grouvee's JSON export writes them, with the parts around them that are never read. */
export const grouveeJson = (rows: Row[]) =>
    JSON.stringify({
        export_format_version: 2,
        exported_at: "2026-01-03",
        site: "example.test",
        account: { username: "sentinel-user", email: "sentinel@example.test" },
        collection: rows.map((row) =>
            Object.fromEntries(
                GROUVEE.map((name) => {
                    const value = row[name] ?? "";
                    if (["shelves", "platforms", "dates", "statuses", "genres"].includes(name)) {
                        return [name, JSON.parse(value || "{}")];
                    }
                    if (["id", "igdb_id"].includes(name)) return [name, Number(value)];
                    return [name, name === "rating" ? (value ? Number(value) : null) : value];
                }),
            ),
        ),
        lists: [{ title: "sentinel-list", visibility: "public", games: [{ igdb_id: 1 }] }],
        reviews: [{ igdb_id: 1, text: "" }],
        play_log: [],
        statuses: [],
        comments: [{ text: "sentinel-comment" }],
    });

/** A game as Library Exporter Advanced writes it, never started, in Steam. */
export const playniteRow = (name: string, more: Row = {}): Row => ({
    Name: name,
    Installed: "False",
    "Completion Status": "Not Played",
    Platforms: "PC (Windows)",
    "Time Played": "0",
    Sources: "Steam",
    ...more,
});
export const playnite = (...rows: Row[]) => csvFile(PLAYNITE, rows);
