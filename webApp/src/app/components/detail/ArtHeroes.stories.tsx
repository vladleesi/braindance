// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import type { BraindanceWeb, EventCard, GameCard, GiveawayPage, ImageSources, PageRef } from "braindance";
import { DetailPhase, ErrorKind, EventPhase, EventStatusKey, GiveawayEndingKind } from "braindance";
import preview from "#storybook/preview";
import { fixed, StoryApp, sessionOf, storyRoutes } from "../../design/storyApp";
import EventPage from "../../pages/EventPage";
import GiveawayPage_ from "../../pages/GiveawayPage";
import { eventCard, eventView, game, giveawayPage, giveawayView } from "../../testing/fakes";
import { FakeObservable } from "../../testing/observable";
import { ToastProvider } from "../shell/Toast";

/** A drawn picture in place of key art, so the stories need no network. */
function drawn(width: number, height: number, from: string, to: string) {
    const svg =
        `<svg xmlns="http://www.w3.org/2000/svg" width="${width}" height="${height}" ` +
        `viewBox="0 0 ${width} ${height}">` +
        `<defs><linearGradient id="g" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="${from}"/>` +
        `<stop offset="1" stop-color="${to}"/></linearGradient></defs>` +
        `<rect width="100%" height="100%" fill="url(#g)"/></svg>`;
    return { src: `data:image/svg+xml,${encodeURIComponent(svg)}`, variants: [] } as unknown as ImageSources;
}

const eventArt = drawn(896, 504, "#8a3b52", "#1f6f6a");
const giveawayArt = drawn(460, 215, "#c47b3b", "#3b4f8a");
const cover = (id: number) =>
    drawn(300, 400, `hsl(${(id * 47) % 360} 38% 34%)`, `hsl(${(id * 47 + 40) % 360} 42% 18%)`);

const TITLES = [
    "D1AL-ogue",
    "Librarian: Tidy Up the Arcane Library!",
    "Theta and Paralldoxs on Worldlines",
    "Mouse: P.I. For Hire",
    "Cursed Words",
    "Log.in",
    "Replaced",
    "Untitled Goose Game",
];
const showcased = (count = 8): GameCard[] =>
    TITLES.slice(0, count).map(
        (title, index) => ({ ...game(index + 1, title), image: cover(index + 1) }) as unknown as GameCard,
    );

const meta = preview.meta({
    title: "Event and giveaway pages",
    parameters: { layout: "fullscreen" },
});

/** What the pages read from the app besides their holder: the routes and the way to Settings. */
function pagesApp(open: Record<string, unknown>): Partial<BraindanceWeb> {
    return {
        routes: { ...storyRoutes, events: () => "/events", list: () => "/giveaways" },
        session: { state: fixed(sessionOf({ signedIn: true, label: "Pixel Moth" })) },
        ...open,
    } as unknown as Partial<BraindanceWeb>;
}

const nothing = () => undefined;
const holder = (view: unknown) => ({ state: new FakeObservable(view), dispose: nothing, retry: nothing });

function EventStory({ view }: { view: unknown }) {
    return (
        <StoryApp extra={pagesApp({ openEvent: () => holder(view) })}>
            <ToastProvider>
                <div className="bd-app">
                    <main className="bd-main">
                        <EventPage page={{ id: 1 } as unknown as PageRef} path="/events/1" />
                    </main>
                </div>
            </ToastProvider>
        </StoryApp>
    );
}

function GiveawayStory({ view }: { view: unknown }) {
    return (
        <StoryApp extra={pagesApp({ openGiveaway: () => holder(view) })}>
            <ToastProvider>
                <div className="bd-app">
                    <main className="bd-main">
                        <GiveawayPage_ page={{ id: 7 } as unknown as PageRef} path="/giveaway/7" />
                    </main>
                </div>
            </ToastProvider>
        </StoryApp>
    );
}

const event = (fields: Record<string, unknown> = {}) =>
    ({
        ...eventCard(1, EventStatusKey.Upcoming, "INDIE Live Expo 2026.12.1"),
        logo: eventArt,
        startDay: "Dec 1, 2026",
        startDateIso: "2026-12-01",
        ...fields,
    }) as unknown as EventCard;

const ready = (card: EventCard | null, games: GameCard[] = showcased()) => eventView(EventPhase.Ready, card, games);

/** A live event: Live now in yellow, with no dot, and the sliced Watch button with Share beside it. */
export const EventLive = meta.story({
    render: () => <EventStory view={ready(event({ status: EventStatusKey.Live }))} />,
});

/** An upcoming event has the outline Upcoming tag, and its games come after the show. */
export const EventUpcoming = meta.story({
    render: () => <EventStory view={ready(event(), [])} />,
});

/** An event that is over: the outline Ended tag and the games it showed. */
export const EventEnded = meta.story({
    render: () => <EventStory view={ready(event({ status: EventStatusKey.Ended }))} />,
});

/** No logo: the date plate holds the place, 16:9, with the day, the month and the weekday. */
export const EventNoPicture = meta.story({
    render: () => <EventStory view={ready(event({ logo: null, status: EventStatusKey.Ended }))} />,
});

/** An event that ended with no games recorded. */
export const EventNoGames = meta.story({
    render: () => <EventStory view={ready(event({ status: EventStatusKey.Ended }), [])} />,
});

/** No stream link: Share stands alone in the row. */
export const EventNoStreamLink = meta.story({
    render: () => <EventStory view={ready(event({ watchUrl: null, status: EventStatusKey.Ended }))} />,
});

/** A very long name with a word of 60 letters: it wraps in full, never cut, and the hero grows with it. */
export const EventLongTitle = meta.story({
    render: () => (
        <EventStory
            view={ready(
                event({
                    name: `The Indie Games Showcase and Awards ${"Soulslike".repeat(7).slice(0, 60)} Winter Edition`,
                    status: EventStatusKey.Ended,
                }),
            )}
        />
    ),
});

/** The games failed to load: the hero stays and Try again is in the games' section. */
export const EventGamesFailed = meta.story({
    render: () => (
        <EventStory
            view={{
                ...eventView(EventPhase.Failed, event({ status: EventStatusKey.Ended }), []),
                error: ErrorKind.Server,
            }}
        />
    ),
});

/** The event is not known: a gaming event with no tag, no facts and the wide plate. */
export const EventUnknown = meta.story({
    render: () => <EventStory view={ready(null, [])} />,
});

/** Nothing is known and the load failed: the status page. */
export const EventFailed = meta.story({
    render: () => <EventStory view={eventView(EventPhase.Failed, null, [], ErrorKind.Network)} />,
});

/** The event is gone: BD, and the way to the events. */
export const EventGone = meta.story({
    render: () => <EventStory view={eventView(EventPhase.Unavailable)} />,
});

/** The first read: the hero's shape with placeholders, and the games' places. */
export const EventLoading = meta.story({
    render: () => <EventStory view={eventView(EventPhase.Loading)} />,
});

const giveaway = (fields: Record<string, unknown> = {}): GiveawayPage =>
    giveawayPage({
        title: "Untitled Goose Game (Epic Games) Giveaway",
        image: giveawayArt,
        claimedText: "12,480",
        description:
            "It's a lovely morning in the village, and you are a horrible goose. " +
            "Claim the full game and keep it in your library forever.",
        claimSteps: [
            "Select Get giveaway to open the offer on the Epic Games Store.",
            "Sign in to your Epic Games account, or create one.",
            "Select Get, then Place order. The game stays in your library.",
        ],
        ...fields,
    });

const open = (fields: Record<string, unknown> = {}) => giveawayView(DetailPhase.Ready, giveaway(fields));

/** Ends tomorrow: the yellow tag, then the kind, and the sliced Get giveaway beside Share. */
export const GiveawayEndsTomorrow = meta.story({
    render: () => <GiveawayStory view={open()} />,
});

/** Ends today: no yellow tag, the kind alone. */
export const GiveawayEndsToday = meta.story({
    render: () => <GiveawayStory view={open({ daysLeft: 0, endDate: "Dec 8, 2026" })} />,
});

/** Ends later: the kind alone, and "In 5 days" in the facts. */
export const GiveawayEndsLater = meta.story({
    render: () => <GiveawayStory view={open({ daysLeft: 5, endDate: "Dec 13, 2026" })} />,
});

/** No end date: the Ends fact says so, and there is no tag for it. */
export const GiveawayNoEndDate = meta.story({
    render: () => (
        <GiveawayStory view={open({ ending: GiveawayEndingKind.OpenEnded, endDate: null, daysLeft: null })} />
    ),
});

/** Over: the outline Ended tag, the dimmed picture, the disabled button and the way to the current giveaways. */
export const GiveawayEnded = meta.story({
    render: () => (
        <GiveawayStory
            view={open({ ending: GiveawayEndingKind.Ended, endDate: "Dec 7, 2026", daysLeft: null, openUrl: null })}
        />
    ),
});

/** No picture: the wide plate in its place. */
export const GiveawayNoPicture = meta.story({
    render: () => <GiveawayStory view={open({ image: null })} />,
});

/** One claim step is plain text with no number, and the long title wraps whole. */
export const GiveawayOneStep = meta.story({
    render: () => (
        <GiveawayStory
            view={open({
                claimSteps: ["Open the offer and claim it before it ends."],
                title: "Dead Space: Remake Deluxe Edition Giveaway for the Epic Games Store, claim it free",
            })}
        />
    ),
});

/** The giveaway is gone. */
export const GiveawayGone = meta.story({
    render: () => <GiveawayStory view={giveawayView(DetailPhase.NotFound)} />,
});

/** Nothing is known and the load failed: the status page. */
export const GiveawayFailed = meta.story({
    render: () => <GiveawayStory view={giveawayView(DetailPhase.Failed, null, ErrorKind.Network)} />,
});

/** The first read: the hero's shape with the picture at 460 by 215. */
export const GiveawayLoading = meta.story({
    render: () => <GiveawayStory view={giveawayView(DetailPhase.Loading)} />,
});
