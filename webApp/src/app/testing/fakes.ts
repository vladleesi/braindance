// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// Stand-ins for the Kotlin facade in tests. Enum values come from the real library, so identity and names match what
// the app gets in a browser; holders and views are plain objects with the same shape.

import {
    type AboutScreen,
    AccountPhase,
    type AccountScreen,
    type AccountView,
    type AuthProblemCode,
    type AuthProblemView,
    type AuthRules,
    BadgeKind,
    type BraindanceWeb,
    CardLabelKind,
    DetailPhase,
    type DiscoverScreen,
    type DiscoverView,
    type ErrorKind,
    type EventCard,
    EventDateKind,
    EventPhase,
    type EventScreen,
    EventStatusKey,
    type EventsScreen,
    type EventsView,
    type EventView,
    FieldKind,
    type GameCard,
    GameKindKey,
    type GamePage,
    type GameScreen,
    type GameView,
    type GiveawayCard,
    GiveawayEndingKind,
    type GiveawayPage,
    type GiveawayScreen,
    type GiveawayView,
    type HomeScreen,
    type HomeView,
    ImageSize,
    type ImageSources,
    type LatestVideoView,
    LibrarySection,
    type ListKind,
    type ListScreen,
    type ListView,
    LoadStatus,
    type MediaItem,
    MediaKind,
    MoreKind,
    PageKind,
    type PageRef,
    PlatformKey,
    type ProfileSettingsView,
    ProviderKind,
    type ReleaseDayView,
    SearchPhase,
    type SearchView,
    type SessionView,
    type Shelf,
    type SignInScreen,
    SignInStageKind,
    type SignInView,
    UserPart,
    type UserView,
} from "braindance";
import { vi } from "vitest";
import {
    accountInfo,
    accountView,
    deviceRow,
    methodRow,
    methodRows,
    panelView,
    passkeyRow,
    securityRows,
} from "./accountViews";

export { accountInfo, accountView, deviceRow, methodRow, methodRows, panelView, passkeyRow, securityRows };

import { type Preferences, ThemeKind, type ThemeView } from "../bridge/preferences";
import type { RouteTable } from "../router/router";
import { type FakeImport, fakeImport } from "./importFakes";
import { type FakeLibrary, type FakeLibraryList, fakeGameLibrary, fakeLibraryParts } from "./libraryFakes";
import { type FakeProfileSettings, type FakeUser, fakeProfileParts } from "./profileFakes";

export { FakeObservable } from "./observable";

import { FakeObservable } from "./observable";

export function pageRef(
    kind: PageKind,
    id: number | null = null,
    extra: {
        section?: LibrarySection;
        listId?: string;
        version?: string;
        settings?: string;
        handle?: string;
        userPart?: UserPart;
    } = {},
): PageRef {
    return {
        kind,
        id,
        section: null,
        listId: null,
        version: null,
        settings: null,
        handle: null,
        userPart: null,
        ...extra,
    } as unknown as PageRef;
}

const fixed: Record<string, PageKind> = {
    "/": PageKind.Home,
    "/discover": PageKind.Discover,
    "/popular": PageKind.Popular,
    "/anticipated": PageKind.Anticipated,
    "/giveaways": PageKind.Giveaways,
    "/all-time": PageKind.AllTime,
    "/events": PageKind.Events,
    "/releases": PageKind.Releases,
    "/news": PageKind.News,
    "/library": PageKind.Library,
    "/library/playing": PageKind.Library,
    "/library/completed": PageKind.Library,
    "/library/backlog": PageKind.Library,
    "/library/paused": PageKind.Library,
    "/library/dropped": PageKind.Library,
    "/library/wishlist": PageKind.Library,
    "/library/lists": PageKind.Library,
    "/library/import": PageKind.LibraryImport,
    "/settings": PageKind.Settings,
    "/settings/profile": PageKind.Settings,
    "/settings/security": PageKind.Settings,
    "/settings/appearance": PageKind.Settings,
    "/sign-in": PageKind.SignIn,
    "/about": PageKind.About,
    "/changelog": PageKind.Changelog,
    "/roadmap": PageKind.Roadmap,
    "/links": PageKind.Links,
};
// The earlier addresses of Profile and Account, which the table reads as the pages that replaced them.
const legacy: Record<string, { path: string; settings: string | null }> = {
    "/profile": { path: "/settings", settings: null },
    "/account": { path: "/settings/security", settings: "Security" },
};
const withId: Record<string, PageKind> = {
    games: PageKind.Game,
    game: PageKind.Game,
    giveaway: PageKind.Giveaway,
    events: PageKind.Event,
};

/** The same table as the Kotlin one for the addresses tests use, legacy /game/ included. */
export class FakeRoutes implements RouteTable {
    resolve(appPath: string): PageRef | null {
        const path = appPath.length > 1 ? appPath.replace(/\/$/, "") : appPath;
        const earlier = legacy[path];
        if (earlier) return pageRef(PageKind.Settings, null, earlier.settings ? { settings: earlier.settings } : {});
        const kind = fixed[path];
        if (kind) {
            if (kind === PageKind.Settings) {
                const part = /^\/settings\/([a-z]+)$/.exec(path)?.[1];
                return pageRef(kind, null, part ? { settings: part.charAt(0).toUpperCase() + part.slice(1) } : {});
            }
            const part = kind === PageKind.Library ? /^\/library\/([a-z]+)$/.exec(path)?.[1] : undefined;
            const section = part
                ? LibrarySection.valueOf(part.charAt(0).toUpperCase() + part.slice(1))
                : LibrarySection.All;
            return kind === PageKind.Library ? pageRef(kind, null, { section }) : pageRef(kind);
        }
        const version = /^\/changelog\/((?:0|[1-9][0-9]{0,3})(?:\.(?:0|[1-9][0-9]{0,3})){2})$/.exec(path)?.[1];
        if (version) return pageRef(PageKind.Changelog, null, { version });
        const user =
            /^\/u\/([A-Za-z0-9_]{3,30})(?:\/(games|wishlist|lists)(?:\/([0-9a-f]{8}(?:(?:-[0-9a-f]{4}){3}-[0-9a-f]{12})?))?)?$/.exec(
                path,
            );
        if (user?.[1]) {
            const part = user[2]
                ? UserPart.valueOf(user[2].charAt(0).toUpperCase() + user[2].slice(1))
                : UserPart.Overview;
            if (user[3] && part !== UserPart.Lists) return null;
            return pageRef(PageKind.User, null, {
                handle: user[1],
                userPart: part,
                ...(user[3] ? { listId: user[3] } : {}),
            });
        }
        const list = /^\/lists\/([0-9a-f-]{36})$/.exec(path)?.[1];
        if (list) return pageRef(PageKind.LibraryList, null, { listId: list });
        const match = /^\/([a-z-]+)\/([1-9][0-9]*)$/.exec(path);
        const detail = match?.[1] ? withId[match[1]] : undefined;
        return detail ? pageRef(detail, Number(match?.[2])) : null;
    }

    canonicalPath(page: PageRef): string {
        const id = page.id ?? 0;
        switch (page.kind.name) {
            case "Game":
                return `/games/${id}`;
            case "Giveaway":
                return `/giveaway/${id}`;
            case "Event":
                return `/events/${id}`;
            case "LibraryList":
                return `/lists/${page.listId}`;
            case "Library":
                return this.librarySection(page.section ?? LibrarySection.All);
            case "Changelog":
                return this.changelog(page.version);
            case "Settings":
                return page.settings ? this.settingsPart(page.settings) : this.settings();
            case "User": {
                const part = page.userPart ?? UserPart.Overview;
                if (page.listId) return this.userList(page.handle ?? "", page.listId);
                return this.userPart(page.handle ?? "", part);
            }
            default:
                return Object.entries(fixed).find(([, kind]) => kind.name === page.kind.name)?.[0] ?? "/";
        }
    }

    home = () => "/";
    discover = () => "/discover";
    list = (kind: { name: string }) => (kind.name === "AllTime" ? "/all-time" : `/${kind.name.toLowerCase()}`);
    game = (id: number) => `/games/${id}`;
    giveaway = (id: number) => `/giveaway/${id}`;
    events = () => "/events";
    event = (id: number) => `/events/${id}`;
    settings = () => "/settings";
    settingsPart = (part: string) => `/settings/${part.toLowerCase()}`;
    signIn = () => "/sign-in";
    releases = () => "/releases";
    news = () => "/news";
    library = () => "/library";
    libraryImport = () => "/library/import";
    librarySection = (section: { name: string }) =>
        section.name === "All" ? "/library" : `/library/${section.name.toLowerCase()}`;
    libraryList = (id: string) => `/lists/${id}`;
    user = (handle: string) => `/u/${handle}`;
    userPart = (handle: string, part: UserPart) =>
        part === UserPart.Overview ? `/u/${handle}` : `/u/${handle}/${part.name.toLowerCase()}`;
    userList = (handle: string, listId: string) => `/u/${handle}/lists/${listId}`;
    about = () => "/about";
    changelog = (version: string | null | undefined) => (version ? `/changelog/${version}` : "/changelog");
    roadmap = () => "/roadmap";
    links = () => "/links";
}

/** A shelf in [status] with [items], failed for [error]. */
export function shelf<T>(status: LoadStatus = LoadStatus.Loading, items: T[] = [], error: ErrorKind | null = null) {
    return { status, items, error } as unknown as Shelf<T>;
}

/** An image as Kotlin gives one: its address and, for an IGDB image, its address at each size, smallest first. */
export function image(src: string, variants: [ImageSize, string][] = []): ImageSources {
    return {
        src,
        variants: variants.map(([size, url]) => ({ size, url })),
    } as unknown as ImageSources;
}

/** An IGDB cover as Kotlin gives one: the 720p size with the addresses of the two smaller sizes before it. */
export function igdbCover(id: string): ImageSources {
    const size = (name: string) => `https://images.igdb.com/igdb/image/upload/${name}/${id}.webp`;
    return image(size("t_720p"), [
        [ImageSize.CoverSmall2x, size("t_cover_small_2x")],
        [ImageSize.CoverBig, size("t_cover_big")],
        [ImageSize.CoverP720, size("t_720p")],
    ]);
}

/** A game card that opens /games/[id]. */
export function game(
    id: number,
    title = `Game ${id}`,
    label: CardLabelKind | null = CardLabelKind.NewRelease,
    labelValue: string | null = null,
    cover: ImageSources = image(`https://images.igdb.com/igdb/image/upload/t_720p/cover${id}.webp`),
): GameCard {
    return {
        id,
        title,
        path: `/games/${id}`,
        image: cover,
        labelKind: label,
        labelValue,
    } as unknown as GameCard;
}

/** A giveaway card that opens /giveaway/[id]. */
export function giveaway(id: number, title = `Giveaway ${id}`): GiveawayCard {
    return {
        id,
        title,
        path: `/giveaway/${id}`,
        image: null,
        worth: "$9.99",
        endLabel: "3 days",
        endsTomorrow: false,
        platforms: [PlatformKey.PC],
        type: "Game",
    } as unknown as GiveawayCard;
}

/** An event card that opens /events/[id]. */
export function eventCard(
    id: number,
    status: EventStatusKey = EventStatusKey.Upcoming,
    name = `Event ${id}`,
): EventCard {
    return {
        id,
        name,
        path: `/events/${id}`,
        logo: null,
        status,
        dateKind: EventDateKind.InDays,
        dateValue: "",
        daysAway: 2,
        startDay: "Dec 1, 2026",
        startDateIso: "2026-12-01",
        endDay: null,
        startTime: "4:00 AM",
        endTime: "8:00 AM",
        timeRange: "4:00 – 8:00 AM",
        watchUrl: "https://stream.example/watch",
    } as unknown as EventCard;
}

export function homeView(status: LoadStatus = LoadStatus.Loading): HomeView {
    return {
        popular: shelf(status),
        releasingThisWeek: shelf(status),
        showReleasingThisWeek: true,
        anticipated: shelf(status),
        giveaways: shelf(status),
        events: shelf(status),
        refreshing: false,
        coverSeed: 1,
        outThisWeek: null,
        freeGiveaways: null,
    } as unknown as HomeView;
}

const WEEKDAYS = ["MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY", "SUNDAY"];

/**
 * A day of Releasing this week in December 2026, [daysFromToday] after Friday the 11th, with [games] and [more] games
 * it does not show.
 */
export function releaseDay(daysFromToday: number, games: GameCard[], more = 0): ReleaseDayView {
    return {
        date: `2026-12-${11 + daysFromToday}`,
        weekday: WEEKDAYS[(4 + daysFromToday) % 7],
        daysFromToday,
        games,
        more,
        gameCount: games.length + more,
    } as unknown as ReleaseDayView;
}

export interface FakeHome {
    state: FakeObservable<HomeView>;
    dispose: ReturnType<typeof vi.fn>;
    pageHidden: ReturnType<typeof vi.fn>;
    pageShown: ReturnType<typeof vi.fn>;
    retry: ReturnType<typeof vi.fn>;
    refresh: ReturnType<typeof vi.fn>;
}

export function fakeHome(): FakeHome {
    return {
        state: new FakeObservable(homeView()),
        dispose: vi.fn(),
        pageHidden: vi.fn(),
        pageShown: vi.fn(),
        retry: vi.fn(),
        refresh: vi.fn(),
    };
}

export interface FakeDiscover {
    state: FakeObservable<DiscoverView>;
    dispose: ReturnType<typeof vi.fn>;
    pageHidden: ReturnType<typeof vi.fn>;
    pageShown: ReturnType<typeof vi.fn>;
    retry: ReturnType<typeof vi.fn>;
}

export function discoverView(status: LoadStatus = LoadStatus.Loading): DiscoverView {
    return { topOfYear: shelf(status), topGamesYear: null, allTime: shelf(status) } as unknown as DiscoverView;
}

/** A list view of [kind] in [phase]; [games] or [giveaways] fill it. */
export function listView(
    kind: ListKind,
    phase: LoadStatus = LoadStatus.Loading,
    items: { games?: GameCard[]; giveaways?: GiveawayCard[] } = {},
    options: { more?: MoreKind; complete?: boolean; error?: ErrorKind | null; shareUrl?: string | null } = {},
): ListView {
    const count = (items.games ?? items.giveaways ?? []).length;
    return {
        kind,
        phase,
        games: items.games ?? [],
        giveaways: items.giveaways ?? [],
        more: options.more ?? MoreKind.None,
        moreError: null,
        error: options.error ?? null,
        complete: options.complete ?? false,
        loadedCount: count,
        loadedCountText: String(count),
        shareUrl: options.shareUrl === undefined ? `https://app.test/${kind.name.toLowerCase()}` : options.shareUrl,
    } as unknown as ListView;
}

export interface FakeList {
    kind: ListKind;
    state: FakeObservable<ListView>;
    dispose: ReturnType<typeof vi.fn>;
    loadMore: ReturnType<typeof vi.fn>;
    retry: ReturnType<typeof vi.fn>;
}

export function eventsView(
    phase: LoadStatus = LoadStatus.Loading,
    events: EventCard[] = [],
    error: ErrorKind | null = null,
): EventsView {
    return { phase, events, error, shareUrl: "https://app.test/events" } as unknown as EventsView;
}

/** The newest video of the channel as About shows it: [title], and a video item with its stills and watch address. */
export function latestVideoView(title = "Release roundup: the week's games"): LatestVideoView {
    return { title, media: mediaItem(1, MediaKind.Video, 1) } as unknown as LatestVideoView;
}

export interface FakeAbout {
    latestVideo: FakeObservable<LatestVideoView | null>;
    loadLatestVideo: ReturnType<typeof vi.fn>;
    dispose: ReturnType<typeof vi.fn>;
}

export interface FakeEvents {
    state: FakeObservable<EventsView>;
    dispose: ReturnType<typeof vi.fn>;
    retry: ReturnType<typeof vi.fn>;
}

function themeView(kind: ThemeKind): ThemeView {
    const lightOverride = kind === ThemeKind.Light ? true : kind === ThemeKind.Dark ? false : null;
    return { mode: kind, lightOverride };
}

/** A search view in [phase] for [text], with [games] as results. */
export function searchView(
    text: string,
    phase: SearchPhase = SearchPhase.Idle,
    games: GameCard[] = [],
    options: { more?: MoreKind; complete?: boolean; error?: ErrorKind | null; moreError?: ErrorKind | null } = {},
): SearchView {
    return {
        text,
        phase,
        query: phase === SearchPhase.Idle ? null : text,
        games,
        more: options.more ?? MoreKind.None,
        moreError: options.moreError ?? null,
        error: options.error ?? null,
        complete: options.complete ?? phase === SearchPhase.Empty,
        loadedCount: games.length,
        loadedCountText: String(games.length),
    } as unknown as SearchView;
}

/** Item [number] of a gallery: a video, or a screenshot with its two preview sizes. */
export function mediaItem(number: number, kind: MediaKind = MediaKind.Screenshot, count = 3): MediaItem {
    const video = kind === MediaKind.Video;
    return {
        kind,
        key: `${video ? "video" : "shot"}-${number}`,
        thumb: `https://images.test/thumb-${number}.jpg`,
        preview: image(`https://images.test/preview-${number}.jpg`),
        hdPoster: video ? `https://images.test/poster-${number}.jpg` : null,
        original: video ? null : `https://images.test/original-${number}.jpg`,
        embedUrl: video ? `https://www.youtube-nocookie.com/embed/vid${number}?autoplay=1` : null,
        watchUrl: video ? `https://www.youtube.com/watch?v=vid${number}` : null,
        number,
        count,
    } as unknown as MediaItem;
}

/** A loaded game page named [name], with [overrides] on top of a full set of facts, links, and media. */
export function gamePage(
    name = "Phantom Blade Zero",
    overrides: Partial<Record<keyof GamePage, unknown>> = {},
): GamePage {
    const page = {
        id: 42,
        releaseId: 42,
        name,
        summary: "A swordsman has sixty-six days to live.",
        storyline: null,
        cover: image("https://images.test/cover.jpg"),
        backdrop: image("https://images.test/backdrop.jpg"),
        expectsBackdrop: false,
        releaseDate: "Oct 29, 2026",
        platforms: [PlatformKey.PC],
        platformNames: ["PC", "PlayStation 5"],
        developer: "S-Game",
        stores: [{ store: { name: "Steam" }, name: "Steam", url: "https://store.example/game" }],
        genres: [{ id: 1, name: "Adventure" }],
        selectedVariant: null,
        origin: null,
        versions: [],
        related: [],
        media: [
            mediaItem(1, MediaKind.Video, 1),
            mediaItem(1, MediaKind.Screenshot, 2),
            mediaItem(2, MediaKind.Screenshot, 2),
        ],
        facts: [{ label: { name: "Developer" }, value: "S-Game" }],
        playTimes: [{ label: { name: "Main" }, hours: 18, hoursText: "18", share: 0.34 }],
        playTimeSamples: 2,
        playTimeSamplesText: "2",
        badges: [
            { kind: BadgeKind.CriticScore, score: 83, status: null },
            { kind: BadgeKind.UserScore, score: 89, status: null },
        ],
        adult: false,
        websites: [{ kind: { name: "Official" }, url: "https://game.example" }],
        socials: [{ kind: { name: "Discord" }, url: "https://discord.example/game" }],
        path: "/games/42",
        shareUrl: "https://app.test/games/42",
        ...overrides,
    } as unknown as GamePage;
    // Kotlin folds a long row of versions (ChoiceFoldingTest). A test that gives only the versions has none folded.
    const fold = page as unknown as { foldedVersions?: () => unknown };
    fold.foldedVersions ??= () => page.versions;
    return page;
}

/** The two-version chips of game 42: the base game and its deluxe edition, with [selected] chosen. */
export function versionChips(selected = 42) {
    return [
        { id: 42, label: null, kind: GameKindKey.GAME, selected: selected === 42, path: "/games/42" },
        { id: 43, label: "Deluxe Edition", kind: GameKindKey.EDITION, selected: selected === 43, path: "/games/43" },
    ];
}

export function gameView(
    phase: DetailPhase = DetailPhase.Loading,
    game: GamePage | null = null,
    options: { error?: ErrorKind | null; switching?: boolean; similar?: Shelf<GameCard> } = {},
): GameView {
    return {
        phase,
        error: options.error ?? null,
        game,
        switchingVersion: options.switching ?? false,
        similar: options.similar ?? shelf<GameCard>(LoadStatus.Empty),
        title: game?.name ?? null,
    } as unknown as GameView;
}

export interface FakeGame extends ReturnType<typeof fakeGameLibrary> {
    id: number;
    state: FakeObservable<GameView>;
    dispose: ReturnType<typeof vi.fn>;
    showVersion: ReturnType<typeof vi.fn>;
    isVersionLoaded: ReturnType<typeof vi.fn>;
    retry: ReturnType<typeof vi.fn>;
}

/** A loaded giveaway page that ends tomorrow, with [overrides] on top. */
export function giveawayPage(overrides: Partial<Record<keyof GiveawayPage, unknown>> = {}): GiveawayPage {
    return {
        title: "Untitled Goose Game (Epic Games) Giveaway",
        image: image("https://api.test/images/giveaway.png"),
        worth: "$19.99",
        type: "Game",
        claimedCount: 12480,
        claimedText: "12,480",
        platforms: [PlatformKey.PC],
        platformNames: ["PC", "Epic Games Store"],
        description: "It's a lovely morning in the village.",
        claimSteps: ["Select Get giveaway.", "Sign in.", "Place the order."],
        ending: GiveawayEndingKind.EndsOn,
        endDate: "Dec 9, 2026",
        daysLeft: 1,
        addedOn: "Dec 2, 2026",
        openUrl: "https://store.example/claim",
        sourceUrl: "https://gamerpower.example/giveaway",
        shareUrl: "https://app.test/giveaway/7",
        ...overrides,
    } as unknown as GiveawayPage;
}

export function giveawayView(
    phase: DetailPhase = DetailPhase.Loading,
    giveaway: GiveawayPage | null = null,
    error: ErrorKind | null = null,
): GiveawayView {
    return { phase, error, giveaway, title: giveaway?.title ?? null } as unknown as GiveawayView;
}

export interface FakeGiveaway {
    id: number;
    state: FakeObservable<GiveawayView>;
    dispose: ReturnType<typeof vi.fn>;
    retry: ReturnType<typeof vi.fn>;
}

export function eventView(
    phase: EventPhase = EventPhase.Loading,
    event: EventCard | null = null,
    games: GameCard[] = [],
    error: ErrorKind | null = null,
): EventView {
    return {
        phase,
        error,
        event,
        games,
        title: event?.name ?? null,
        shareUrl: "https://app.test/events/1",
    } as unknown as EventView;
}

export interface FakeEvent {
    id: number;
    state: FakeObservable<EventView>;
    dispose: ReturnType<typeof vi.fn>;
    retry: ReturnType<typeof vi.fn>;
}

// Sign-in and Account

/**
 * Kotlin's field limits and button rules, the same as AuthRules. The limits differ from each other so a test can tell
 * which one a field got.
 */
export function fakeAuthRules(): AuthRules {
    const limits: Record<string, number> = {
        Email: 254,
        Password: 256,
        NewPassword: 255,
        Code: 6,
        RecoveryCode: 64,
    };
    const complete = (code: string) => /^[0-9]{6}$/.test(code);
    const ready = (email: string, secret: string, busy: boolean) => !busy && email.trim() !== "" && secret !== "";
    return {
        codeLength: 6,
        minPasswordLength: 15,
        maxEmail: 254,
        maxSecret: 256,
        maxRecoveryCode: 64,
        maxLength: (field: FieldKind) => limits[field.name] ?? 0,
        sanitize: (field: FieldKind, text: string) =>
            (field === FieldKind.Code ? text.replace(/[^0-9]/g, "") : text).slice(0, limits[field.name] ?? 0),
        meetsPasswordLength: (text: string) => text.length >= 15,
        isCompleteCode: complete,
        canContinueWithEmail: (busy: boolean) => !busy,
        canSignIn: ready,
        canSignUp: ready,
        canConfirmCode: (code: string, busy: boolean) => !busy && complete(code),
        canResendCode: (seconds: number, busy: boolean) => !busy && seconds === 0,
        canSendResetCode: (email: string, busy: boolean) => !busy && email.trim() !== "",
        canResetPassword: (code: string, secret: string, busy: boolean) => !busy && complete(code) && secret !== "",
        canVerifyCode: (code: string, recovery: boolean, busy: boolean) =>
            !busy && (recovery ? code.trim() !== "" && code.length <= 64 : complete(code)),
        canSavePassword: (secret: string, busy: boolean) => !busy && secret !== "",
        canSendEmailCode: (email: string, busy: boolean) => !busy && email.trim() !== "",
        canDeleteAccount: (understood: boolean, busy: boolean) => !busy && understood,
    } as unknown as AuthRules;
}

export function problem(code: AuthProblemCode, locked = false): AuthProblemView {
    return { code, locked, retryAfterSeconds: null, withAuthenticator: false } as unknown as AuthProblemView;
}

/** A sign-in view at [stage]; [overrides] change any field. */
export function signInView(
    stage: SignInStageKind = SignInStageKind.Options,
    overrides: Partial<Record<keyof SignInView, unknown>> = {},
): SignInView {
    return {
        nextPath: "/",
        stage,
        busy: false,
        problem: null,
        emailProblem: false,
        notice: null,
        username: "",
        usernameProblem: null,
        email: stage === SignInStageKind.Options ? "" : "player@example.com",
        codeSentTo:
            stage === SignInStageKind.ConfirmEmail || stage === SignInStageKind.ResetPassword
                ? "player@example.com"
                : null,
        resendSeconds: 0,
        resendClock: "0:00",
        secondFactorMethod: null,
        otherSecondFactorMethods: [],
        providers: [ProviderKind.Google],
        passkeysSupported: true,
        done: stage === SignInStageKind.Done,
        newUser: false,
        ...overrides,
    } as unknown as SignInView;
}

export type FakeSignIn = Record<
    | "setEmail"
    | "continueWithEmail"
    | "signIn"
    | "showCreateAccount"
    | "showForgotPassword"
    | "showOptions"
    | "setUsername"
    | "signUp"
    | "saveUsername"
    | "confirmEmail"
    | "resendCode"
    | "startPasswordReset"
    | "resetPassword"
    | "chooseSecondFactor"
    | "verifySecondFactor"
    | "verifySecondFactorWithPasskey"
    | "signInWithPasskey"
    | "signInWithGoogle"
    | "back"
    | "dispose",
    ReturnType<typeof vi.fn>
> & { returnTo: string | null; state: FakeObservable<SignInView> };

function fakeSignIn(returnTo: string | null): FakeSignIn {
    const state = new FakeObservable(signInView());
    const command = () => vi.fn();
    return {
        returnTo,
        state,
        setEmail: command(),
        continueWithEmail: command(),
        signIn: command(),
        showCreateAccount: command(),
        showForgotPassword: command(),
        showOptions: command(),
        setUsername: command(),
        // True: Kotlin took the sign-up. A test turns it down with mockReturnValue(false), as a refused username does.
        signUp: vi.fn(() => true),
        saveUsername: command(),
        confirmEmail: command(),
        resendCode: command(),
        startPasswordReset: command(),
        resetPassword: command(),
        chooseSecondFactor: command(),
        verifySecondFactor: command(),
        verifySecondFactorWithPasskey: command(),
        signInWithPasskey: command(),
        signInWithGoogle: command(),
        back: vi.fn(() => false),
        dispose: command(),
    };
}

export type FakeAccount = Record<
    | "reload"
    | "dismissPanel"
    | "showAddEmail"
    | "showSetPassword"
    | "showNewRecoveryCodes"
    | "showDeleteAccount"
    | "connectGoogle"
    | "disconnect"
    | "startAuthenticatorSetup"
    | "confirmAuthenticator"
    | "turnOffAuthenticator"
    | "newRecoveryCodes"
    | "addPasskey"
    | "removePasskey"
    | "setPassword"
    | "removePassword"
    | "addEmailStart"
    | "addEmailVerify"
    | "stepUpWithCode"
    | "stepUpWithRecoveryCode"
    | "stepUpWithPasskey"
    | "revokeSession"
    | "signOut"
    | "signOutEverywhere"
    | "deleteAccount"
    | "qrCode"
    | "authenticatorKey"
    | "authenticatorKeyToCopy"
    | "recoveryCodes"
    | "recoveryCodesToCopy"
    | "dispose",
    ReturnType<typeof vi.fn>
> & { state: FakeObservable<AccountView> };

function fakeAccount(): FakeAccount {
    const command = () => vi.fn();
    return {
        state: new FakeObservable(accountView(AccountPhase.Loading)),
        reload: command(),
        dismissPanel: command(),
        showAddEmail: command(),
        showSetPassword: command(),
        showNewRecoveryCodes: command(),
        showDeleteAccount: command(),
        connectGoogle: command(),
        disconnect: command(),
        startAuthenticatorSetup: command(),
        confirmAuthenticator: command(),
        turnOffAuthenticator: command(),
        newRecoveryCodes: command(),
        addPasskey: command(),
        removePasskey: command(),
        setPassword: command(),
        removePassword: command(),
        addEmailStart: command(),
        addEmailVerify: command(),
        stepUpWithCode: command(),
        stepUpWithRecoveryCode: command(),
        stepUpWithPasskey: command(),
        revokeSession: command(),
        signOut: command(),
        signOutEverywhere: command(),
        deleteAccount: command(),
        qrCode: vi.fn(() => null),
        authenticatorKey: vi.fn(() => null),
        authenticatorKeyToCopy: vi.fn(() => null),
        recoveryCodes: vi.fn(() => null),
        recoveryCodesToCopy: vi.fn(() => null),
        dispose: command(),
    };
}

/** What the session holder gives: a guest unless a test says who is signed in. */
export function sessionView(
    overrides: Partial<{
        signedIn: boolean;
        label: string | null;
        email: string | null;
        resolving: boolean;
        signingOut: boolean;
    }> = {},
): SessionView {
    return {
        signedIn: false,
        label: null,
        email: null,
        resolving: false,
        signingOut: false,
        ...overrides,
    } as unknown as SessionView;
}

export interface FakeApp {
    app: BraindanceWeb;
    session: FakeObservable<SessionView>;
    signOut: ReturnType<typeof vi.fn>;
    /** What the page told the shared code about shares and opened links. */
    analytics: { shared: ReturnType<typeof vi.fn>; linkOpened: ReturnType<typeof vi.fn> };
    search: FakeObservable<SearchView> & { text: string };
    searchCalls: {
        setText: ReturnType<typeof vi.fn>;
        submit: ReturnType<typeof vi.fn>;
        clear: ReturnType<typeof vi.fn>;
    };
    theme: FakeObservable<ThemeView>;
    choose: ReturnType<typeof vi.fn>;
    /** The version whose What's new page was opened last. Null shows the New tag, as on a first visit. */
    changelogSeen: FakeObservable<string | null>;
    /** The look preferences, which the page keeps in the browser: here a dark theme the test can drive. */
    preferences: Preferences;
    homes: FakeHome[];
    discovers: FakeDiscover[];
    lists: FakeList[];
    eventLists: FakeEvents[];
    /** The About pages opened so far. A test sets the video on one, as Kotlin does when the answer arrives. */
    abouts: FakeAbout[];
    games: FakeGame[];
    gameImport: FakeImport;
    giveawayPages: FakeGiveaway[];
    eventPages: FakeEvent[];
    signIns: FakeSignIn[];
    accounts: FakeAccount[];
    libraries: FakeLibrary[];
    libraryLists: FakeLibraryList[];
    users: FakeUser[];
    profileSettings: FakeProfileSettings[];
    /** What the next Public profile screen starts with. */
    profileSeed: { view: ProfileSettingsView; user: UserView | null };
    /** Where the account menu's profile row goes. */
    ownProfile: FakeObservable<string | null>;
    ownProfileRefresh: ReturnType<typeof vi.fn>;
    notices: ReturnType<typeof fakeLibraryParts>["notices"];
    libraryChoice: ReturnType<typeof fakeLibraryParts>["view"];
}

/** A started app with Kotlin's shape: a guest, an idle search, the dark theme, and Home holders the test can drive. */
export function fakeApp(): FakeApp {
    const session = new FakeObservable(sessionView());
    // As Kotlin does: only someone signed in starts a sign-out, and it ends when a test says so.
    const signOut = vi.fn(() => {
        const current = session.get();
        if (current.signedIn && !current.signingOut) {
            const { signedIn, label, email, resolving } = current;
            session.set(
                sessionView({ signedIn, label: label ?? null, email: email ?? null, resolving, signingOut: true }),
            );
        }
    });
    const searchState = new FakeObservable(searchView("")) as FakeObservable<SearchView> & { text: string };
    const theme = new FakeObservable(themeView(ThemeKind.Dark));
    const choose = vi.fn((kind: ThemeKind) => theme.set(themeView(kind)));
    const changelogSeen = new FakeObservable<string | null>(null);
    const developmentNoteHidden = new FakeObservable<string | null>(null);
    const homes: FakeHome[] = [];
    const discovers: FakeDiscover[] = [];
    const lists: FakeList[] = [];
    const eventLists: FakeEvents[] = [];
    const abouts: FakeAbout[] = [];
    const games: FakeGame[] = [];
    const giveawayPages: FakeGiveaway[] = [];
    const eventPages: FakeEvent[] = [];
    const signIns: FakeSignIn[] = [];
    const accounts: FakeAccount[] = [];
    const library = fakeLibraryParts();
    const gameImport = fakeImport(searchView(""));
    const profile = fakeProfileParts();
    // Where the account menu's profile row goes: null until Kotlin knows the username.
    const ownProfile = new FakeObservable<string | null>(null);
    const ownProfileRefresh = vi.fn();
    const searchCalls = {
        setText: vi.fn((text: string) => searchState.set(searchView(text))),
        submit: vi.fn(),
        clear: vi.fn(() => searchState.set(searchView(""))),
    };
    const analytics = { shared: vi.fn(), linkOpened: vi.fn() };
    const app = {
        startPath: null,
        routes: new FakeRoutes(),
        session: { state: session, signOut },
        analytics,
        gameImport: gameImport.holder,
        search: { state: searchState, maxLength: 128, ...searchCalls, loadMore: vi.fn(), retry: vi.fn() },
        links: {
            repository: "https://github.com/example/braindance",
            developerGithub: "https://github.com/example",
            releaseNotes: "https://github.com/example/braindance/releases",
            discord: "https://discord.example",
            youtube: "https://youtube.example",
            reddit: "https://reddit.example",
            x: "https://x.example",
            bluesky: "https://bsky.example",
            threads: "https://threads.example",
            privacyPolicy: "https://example.com/privacy",
            terms: "https://example.com/terms",
            licenses: "https://example.com/licenses",
            thirdPartyNotices: "https://example.com/notices",
            igdb: "https://igdb.example",
            gamerPower: "https://gamerpower.example",
            supportEmail: "support@example.com",
            supportMail: "mailto:support@example.com",
        },
        build: { version: "0.39.0", staging: false, sourceCommit: null },
        authRules: fakeAuthRules(),
        profileRules: {
            maxDisplayName: 40,
            maxBio: 160,
            maxHandle: 30,
            // As Kotlin counts: after trim and NFC, and a bio after folding its blank lines.
            displayNameLength: (text: string) => text.trim().normalize("NFC").trim().length,
            bioLength: (text: string) =>
                text
                    .trim()
                    .replace(/\r\n/g, "\n")
                    .replace(/\n{3,}/g, "\n\n")
                    .normalize("NFC")
                    .trim().length,
        },
        ownProfile: { state: ownProfile, refresh: ownProfileRefresh },
        openSignIn: vi.fn((returnTo: string | null): SignInScreen => {
            const screen = fakeSignIn(returnTo);
            signIns.push(screen);
            return screen as unknown as SignInScreen;
        }),
        openAccount: vi.fn((): AccountScreen => {
            const screen = fakeAccount();
            accounts.push(screen);
            return screen as unknown as AccountScreen;
        }),
        openHome: vi.fn((): HomeScreen => {
            const home = fakeHome();
            homes.push(home);
            return home as unknown as HomeScreen;
        }),
        openDiscover: vi.fn((): DiscoverScreen => {
            const discover: FakeDiscover = {
                state: new FakeObservable(discoverView()),
                dispose: vi.fn(),
                pageHidden: vi.fn(),
                pageShown: vi.fn(),
                retry: vi.fn(),
            };
            discovers.push(discover);
            return discover as unknown as DiscoverScreen;
        }),
        openList: vi.fn((kind: ListKind): ListScreen => {
            const list: FakeList = {
                kind,
                state: new FakeObservable(listView(kind)),
                dispose: vi.fn(),
                loadMore: vi.fn(),
                retry: vi.fn(),
            };
            lists.push(list);
            return list as unknown as ListScreen;
        }),
        openAbout: vi.fn((): AboutScreen => {
            const about: FakeAbout = {
                latestVideo: new FakeObservable<LatestVideoView | null>(null),
                loadLatestVideo: vi.fn(),
                dispose: vi.fn(),
            };
            abouts.push(about);
            return about as unknown as AboutScreen;
        }),
        openEvents: vi.fn((): EventsScreen => {
            const events: FakeEvents = { state: new FakeObservable(eventsView()), dispose: vi.fn(), retry: vi.fn() };
            eventLists.push(events);
            return events as unknown as EventsScreen;
        }),
        openGame: vi.fn((id: number): GameScreen => {
            const screen: FakeGame = {
                ...fakeGameLibrary(id),
                id,
                state: new FakeObservable(gameView()),
                dispose: vi.fn(),
                showVersion: vi.fn(),
                isVersionLoaded: vi.fn(() => false),
                retry: vi.fn(),
            };
            games.push(screen);
            return screen as unknown as GameScreen;
        }),
        openGiveaway: vi.fn((id: number): GiveawayScreen => {
            const screen: FakeGiveaway = {
                id,
                state: new FakeObservable(giveawayView()),
                dispose: vi.fn(),
                retry: vi.fn(),
            };
            giveawayPages.push(screen);
            return screen as unknown as GiveawayScreen;
        }),
        openEvent: vi.fn((id: number): EventScreen => {
            const screen: FakeEvent = { id, state: new FakeObservable(eventView()), dispose: vi.fn(), retry: vi.fn() };
            eventPages.push(screen);
            return screen as unknown as EventScreen;
        }),
        ...library.parts,
        ...profile.parts,
    } as unknown as BraindanceWeb;
    return {
        app,
        session,
        signOut,
        analytics,
        search: searchState,
        searchCalls,
        theme,
        choose,
        changelogSeen,
        preferences: {
            theme: { state: theme, choose },
            libraryView: library.view,
            changelogSeen: { state: changelogSeen, markSeen: (version) => changelogSeen.set(version) },
            developmentNote: { state: developmentNoteHidden, hide: (stage) => developmentNoteHidden.set(stage) },
            // Visit counting has its own tests: the pages' tests run with it off.
            analyticsChoice: { state: new FakeObservable<string | null>(null), readable: false, remember: () => {} },
        },
        homes,
        discovers,
        lists,
        eventLists,
        abouts,
        gameImport,
        games,
        giveawayPages,
        eventPages,
        signIns,
        accounts,
        libraries: library.libraries,
        libraryLists: library.libraryLists,
        users: profile.users,
        profileSettings: profile.profileSettings,
        profileSeed: profile.seed,
        ownProfile,
        ownProfileRefresh,
        notices: library.notices,
        libraryChoice: library.view,
    };
}
