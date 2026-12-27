// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { Suspense, useEffect, useRef } from "react";
import { useApp } from "../bridge/AppContext";
import { useObservable } from "../bridge/useObservable";
import { BackBar, usePhoneLayout } from "../components/browse/PageParts";
import { ThemeCards } from "../components/settings/AppearanceSection";
import { ProfilePart } from "../components/settings/ProfileSection";
import type { SecurityExit } from "../components/settings/SecurityPage";
import { SettingsLayout, type SettingsPartName } from "../components/settings/SettingsLayout";
import { GuestCard, SettingsRoot } from "../components/settings/SettingsRoot";
import { securityPage } from "../components/settings/securityLoader";
import { settingsStrings } from "../components/settings/settingsStrings";
import { PageLoading } from "../components/ui/Loader";
import type { PageProps } from "../router/pages";
import { useRouter } from "../router/RouterContext";
import { usePageTitle } from "../router/title";
import { strings } from "../strings";

/** What a Settings address shows: a part, or the phone's list of them. */
type View = SettingsPartName | "Root";

/**
 * Which view an address opens (the addresses of Settings): a computer opens a part, the first when the address names
 * none, and a phone opens the list for the address of Settings and of Appearance, which the list holds. A guest has
 * only Appearance, so the other parts, which hold an account, show nothing and send them to Settings.
 */
function viewFor(part: string | undefined, signedIn: boolean, phone: boolean): View | "Leave" {
    if (!signedIn) {
        if (part === "Profile" || part === "Security") return "Leave";
        return phone ? "Root" : "Appearance";
    }
    if (phone) return part === "Profile" || part === "Security" ? part : "Root";
    return part === "Security" || part === "Appearance" ? part : "Profile";
}

/**
 * Settings, which replaces the earlier Profile and Account pages (WebSettings and the boards beside it): the public
 * profile, sign-in and security, and appearance. Signed out, only appearance is there, under the invitation to sign
 * in. A phone shows a list of them first, with the pages about Braindance and Sign out below it.
 */
export default function SettingsPage({ page }: PageProps) {
    const app = useApp();
    const router = useRouter();
    const { signedIn } = useObservable(app.session.state);
    const phone = usePhoneLayout();
    const view = viewFor(page?.settings ?? undefined, signedIn, phone);
    // Where Security goes when the session ends under it. The session can turn guest before the Security page hears
    // that its own account ended, and this page then leaves the address and unmounts it, so the intent to sign in
    // again lives here and wins in whichever order the two arrive.
    const securityExit = useRef<SecurityExit>("leave");
    // A guest at an address that holds an account is sent to Settings in place of that address, as /profile is,
    // or to sign-in when they chose "Sign in again".
    useEffect(() => {
        if (view !== "Leave") return;
        if (securityExit.current === "signIn") router.navigate(app.routes.signIn());
        else router.navigate(app.routes.settings(), { replace: true });
    }, [view, router, app]);
    usePageTitle(titleOf(view));
    switch (view) {
        case "Leave":
            return null;
        case "Root":
            return (
                <div className="bd-page bd-settings bd-settings--phone">
                    <BackBar title={strings.pages.Settings} />
                    <SettingsRoot />
                </div>
            );
        case "Profile":
            return <ProfilePart />;
        case "Security": {
            const Security = securityPage.component;
            return (
                <Suspense fallback={<PageLoading />}>
                    <Security exit={securityExit} />
                </Suspense>
            );
        }
        case "Appearance":
            return (
                <SettingsLayout
                    part="Appearance"
                    signedIn={signedIn}
                    title={settingsStrings.appearance}
                    intro={settingsStrings.appearanceIntro}
                    lead={signedIn ? null : <GuestCard />}
                    close
                >
                    <ThemeCards label={settingsStrings.appearance} />
                </SettingsLayout>
            );
    }
}

function titleOf(view: View | "Leave"): string | null {
    switch (view) {
        case "Profile":
            return settingsStrings.publicProfile;
        case "Security":
            return settingsStrings.security;
        case "Appearance":
            return settingsStrings.appearance;
        default:
            return strings.pages.Settings;
    }
}
