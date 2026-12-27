// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { type RefObject, useLayoutEffect, useRef } from "react";

import { useApp } from "../../bridge/AppContext";
import { Link } from "../../router/Link";
import type { PageFrame } from "../../router/pages";
import { useLocation } from "../../router/RouterContext";
import { strings } from "../../strings";
import { AlphaLabel } from "../ui/AlphaLabel";
import { IconButton } from "../ui/Button";
import { classes } from "../ui/classes";
import { Icon } from "../ui/Icon";
import { TextButton, TextLink } from "../ui/TextLink";
import { Tooltip } from "../ui/Tooltip";
import { AccountMenu } from "./AccountMenu";
import { AvatarFace } from "./AvatarFace";
import { HeaderLogo, Mark } from "./Logo";
import { navItems } from "./navigation";
import { SearchField } from "./SearchField";
import { useToast } from "./Toast";
import { TrailMarker } from "./TrailMarker";
import { useHeaderSearch } from "./useHeaderSearch";

/** The notifications button: an enabled control that says the feature is coming. */
function NotificationsButton() {
    const toast = useToast();
    return (
        <Tooltip label={strings.notifications}>
            <IconButton icon="bell" label={strings.notifications} onClick={() => toast(strings.notifications)} />
        </Tooltip>
    );
}

/**
 * The wide layout's header: the wordmark or the mark and the alpha tag, the five tabs with the current one marked by
 * the trail stripes, search, notifications, and the account menu. Under 1024 px search is a round button that opens the
 * field in place of the links. The minimal form, for sign-in, has only the logo and a way out: back to the page before,
 * or the end of a page's focused step when [onClose] is given.
 */
export function DesktopHeader({ frame, onClose }: { frame: PageFrame; onClose?: (() => void) | undefined }) {
    const app = useApp();
    const location = useLocation();
    const minimal = frame.chrome === "minimal";
    const search = useHeaderSearch(!minimal);
    return (
        <header className="bd-header">
            <div className="bd-header__inner">
                <Link to={app.routes.home()} className="bd-header__logo" aria-label={strings.homeLink}>
                    <HeaderLogo />
                </Link>
                {!search.open && <AlphaLabel to={app.routes.roadmap()} />}
                {minimal ? (
                    <>
                        <span className="bd-header__spacer" />
                        {onClose ? (
                            <TextButton className="bd-header__close" onClick={onClose}>
                                <Icon name="close" size={16} strokeWidth={2} />
                                {strings.close}
                            </TextButton>
                        ) : (
                            <TextLink to={location.from ?? app.routes.home()} className="bd-header__close">
                                <Icon name="close" size={16} strokeWidth={2} />
                                {strings.close}
                            </TextLink>
                        )}
                    </>
                ) : (
                    <>
                        {!search.open && (
                            <>
                                <nav className="bd-nav" aria-label={strings.mainNavigation}>
                                    {navItems(app.routes).map((item) => {
                                        const current = frame.tab === item.tab;
                                        return (
                                            <Link
                                                key={item.tab}
                                                to={item.path}
                                                className={classes("bd-nav__link", current && "is-current")}
                                                aria-current={current ? "page" : undefined}
                                            >
                                                <span className="bd-nav__label" data-label={item.label}>
                                                    {item.label}
                                                </span>
                                                <TrailMarker className="bd-nav__marker" />
                                            </Link>
                                        );
                                    })}
                                </nav>
                                <span className="bd-header__spacer" />
                            </>
                        )}
                        {(!search.compact || search.open) && <SearchField variant="desktop" header={search.field} />}
                        {search.compact && !search.open && (
                            <Tooltip label={strings.searchPlaceholder}>
                                <IconButton
                                    ref={search.buttonRef}
                                    icon="search"
                                    label={strings.searchPlaceholder}
                                    iconSize={18}
                                    iconStrokeWidth={1.8}
                                    aria-expanded="false"
                                    onClick={search.openField}
                                />
                            </Tooltip>
                        )}
                        <NotificationsButton />
                        <AccountMenu current={frame.account} />
                    </>
                )}
            </div>
        </header>
    );
}

/** The phone header: the mark, search, notifications, and Settings. */
export function MobileHeader({ frame }: { frame: PageFrame }) {
    const app = useApp();
    return (
        <header className="bd-mobile-header">
            <Link to={app.routes.home()} className="bd-mobile-header__logo" aria-label={strings.homeLink}>
                <Mark />
            </Link>
            <SearchField variant="mobile" />
            <NotificationsButton />
            <Link
                to={app.routes.settings()}
                className={classes("bd-avatar", frame.account && "is-current")}
                aria-label={strings.settings}
                aria-current={frame.account ? "page" : undefined}
            >
                <AvatarFace />
            </Link>
        </header>
    );
}

/** The phone's bottom bar with the five tabs. A list opened from Home keeps Home selected. */
export function BottomNav({ frame }: { frame: PageFrame }) {
    const app = useApp();
    const nav = useRef<HTMLElement>(null);
    useBarClearance(nav);
    return (
        <nav ref={nav} className="bd-bottom-nav" aria-label={strings.mainNavigation}>
            {navItems(app.routes).map((item) => {
                const exact = frame.tab === item.tab;
                const selected = frame.mobileTab === item.tab;
                return (
                    <Link
                        key={item.tab}
                        to={item.path}
                        className={classes("bd-bottom-nav__link", selected && "is-current")}
                        aria-current={exact ? "page" : selected ? "true" : undefined}
                    >
                        <Icon name={item.icon} size={22} />
                        <span className="bd-bottom-nav__label">{item.label}</span>
                        <TrailMarker className="bd-bottom-nav__marker" />
                    </Link>
                );
            })}
        </nav>
    );
}

/**
 * Publishes the bar's height as `--bd-bottom-nav-height`, so the toast stays clear of it at every text size. The bar
 * grows with the root font size, which a fixed offset in the style sheet cannot follow. CSSOM only, so the strict
 * content security policy allows it.
 */
function useBarClearance(bar: RefObject<HTMLElement | null>) {
    useLayoutEffect(() => {
        const element = bar.current;
        if (!element) return;
        const root = document.documentElement;
        const publish = () => root.style.setProperty(BAR_HEIGHT_PROPERTY, `${element.offsetHeight}px`);
        publish();
        const watch = typeof ResizeObserver === "undefined" ? null : new ResizeObserver(publish);
        watch?.observe(element);
        return () => {
            watch?.disconnect();
            root.style.removeProperty(BAR_HEIGHT_PROPERTY);
        };
    }, [bar]);
}

const BAR_HEIGHT_PROPERTY = "--bd-bottom-nav-height";
