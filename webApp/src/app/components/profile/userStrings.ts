// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// The words of a public profile (WebUser and the boards beside it). They load with the profile's page, outside the
// first download. Names that other people typed are never part of a string: each is passed in and drawn as text.

export const userStrings = {
    /**
     * The running head of a profile that is there. It says whose page it is only as "yours" and never names anyone, and
     * a page that is private, hidden or unknown has none.
     */
    heads: { other: "Player profile", own: "Your public profile", ownPrivate: "Your profile" },
    tabsNav: "Profile sections",
    tabs: { Overview: "Overview", Games: "Games", Wishlist: "Wishlist", Lists: "Lists" } as const,
    /** A tab's name with its count, which the link's text runs together ("Games60") for the eye. */
    tabName: (label: string, count: string) => `${label} ${count}`,
    joined: (month: string) => `Joined ${month}`,
    ownerTags: { public: "Public", private: "Private" },
    editProfile: "Edit profile",
    share: "Share",
    shareLabel: (name: string) => `Share ${name}'s profile`,
    more: "More",
    moreLabel: (name: string) => `More about ${name}'s profile`,
    report: "Report profile",
    reportSubject: "Report a Braindance profile",
    reportBody: (link: string) => `I want to report this profile: ${link}\n\nWhat happened:\n`,
    sections: {
        playing: "Playing now",
        completed: "Recently completed",
        lists: "Lists",
        wishlist: "Wishlist",
    },
    seeAll: "See all",
    cover: (title: string) => `${title} cover`,
    all: "All",
    statuses: "Show by status",
    gamesHeading: "Games",
    wishlistHeading: "Wishlist",
    listsHeading: "Lists",
    sortRecent: "Recently added",
    sortListOrder: "List order",
    sortName: "Name",
    sortRelease: "Release date",
    listBy: "List by",
    updatedOn: (date: string) => `Updated ${date}`,
    readOnly: (owner: string) =>
        `Only ${owner} can change this list. Open a game to add it to your own collection or lists.`,
    emptyGames: "No games here yet.",
    emptyStatus: "No games with this status yet.",
    emptyWishlist: "Nothing on the wishlist yet.",
    emptyLists: "No public lists yet.",
    emptyOverview: "Nothing shared yet.",
    emptyList: "This list has no games yet.",
    notAvailableTitle: "This page is not available",
    notAvailableBody: "The profile may be private, or the link may not be right.",
    goHome: "Go to Home",
    privateTitle: "Your profile is private",
    privateBody:
        "Only you can see it. Turn it on in Settings to let others see your name, bio, and what you choose to share.",
    openSettings: "Open settings",
    listNotAvailable: "This list is not available.",
    loading: "Loading the profile",
    pageTitle: (name: string) => `${name} on Braindance`,
    listTitle: (name: string, owner: string) => `${name} by ${owner}`,
} as const;
