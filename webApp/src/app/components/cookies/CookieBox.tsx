// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import {
    type CSSProperties,
    type KeyboardEvent,
    type RefObject,
    useEffect,
    useId,
    useLayoutEffect,
    useRef,
    useState,
} from "react";
import type { BoxMode, VisitCounting, VisitCountingView } from "../../analytics/visitCounting";
import { useApp } from "../../bridge/AppContext";
import { useToast, useToastPresence } from "../shell/Toast";
import { DESKTOP_QUERY, useMediaQuery } from "../shell/useMediaQuery";
import { Button } from "../ui/Button";
import { classes } from "../ui/classes";
import { Icon } from "../ui/Icon";
import { Mascot } from "../ui/Mascot";
import { Tag } from "../ui/Tag";
import { ExternalLink } from "../ui/TextLink";
import { savedDay, cookieBoxStrings as words } from "./cookieBoxStrings";
import "./cookieBox.css";

export interface CookieBoxProps {
    counting: VisitCounting;
    view: VisitCountingView;
    mode: BoxMode;
    aboveTabBar: boolean;
    onFirstAsk: (open: boolean) => void;
    /** Whether What gets stored starts open, for the stories that show it. */
    detailsOpen?: boolean;
}

/**
 * The box about counting visits, as the Cookie consent boards draw it: a dialog that is not modal, named by its title
 * and described by its text, so the page behind it stays usable. The first question never takes the focus, has no
 * close button and no answer set in advance, and leaving it alone is not an answer. Opened again from "Cookie settings"
 * it shows the saved answer, takes the focus, closes with its button or Escape, and gives the focus back to the control
 * that opened it. The two answers have the same size, weight and colour.
 */
export default function CookieBox({
    counting,
    view,
    mode,
    aboveTabBar,
    onFirstAsk,
    detailsOpen = false,
}: CookieBoxProps) {
    const { links } = useApp();
    const toast = useToast();
    const titleId = useId();
    const whyId = useId();
    const moreId = useId();
    const box = useRef<HTMLElement>(null);
    const [open, setOpen] = useState(detailsOpen);
    const asking = mode === "ask";
    const lift = useClearOfToast();
    usePublishedTop(box);
    const answer = view.answer;

    // The first question holds the screen's one BD, so the page root hides every other until it is answered.
    useLayoutEffect(() => {
        onFirstAsk(asking);
        return () => onFirstAsk(false);
    }, [asking, onFirstAsk]);

    // "Cookie settings" takes the focus, on the first press and on every later one, even while the box is open.
    const requests = view.requests;
    useEffect(() => {
        if (requests > 0) box.current?.focus({ preventScroll: true });
    }, [requests]);

    /** After an answer or Close, the focus goes to the control that opened the box, else to the page. */
    const restoreFocus = () => {
        const opener = counting.opener;
        const target = opener?.isConnected ? opener : document.getElementById("main");
        target?.focus({ preventScroll: true });
    };

    const answerWith = (isAllowed: boolean) => {
        const hadFocus = box.current?.contains(document.activeElement) === true;
        counting.choose(isAllowed);
        if (hadFocus) restoreFocus();
        if (isAllowed) {
            toast(words.thanksOn, "check", { action: { label: words.undo, onPress: () => counting.choose(false) } });
        } else {
            toast(words.staysOff, "check");
        }
    };

    const close = () => {
        const hadFocus = box.current?.contains(document.activeElement) === true;
        counting.close();
        if (hadFocus) restoreFocus();
    };

    const onKeyDown = (event: KeyboardEvent) => {
        if (event.key === "Escape" && !asking) {
            event.stopPropagation();
            close();
        }
    };

    const isOn = answer?.isAllowed === true;
    const day = answer ? savedDay(answer.on) : "";
    // The button that means off is always the one at the left.
    const left = asking
        ? { label: words.noThanks, allowed: false }
        : isOn
          ? { label: words.turnOff, allowed: false }
          : { label: words.keepOff, allowed: false };
    const right = asking || !isOn ? { label: words.allow, allowed: true } : { label: words.keepOn, allowed: true };

    return (
        <section
            ref={box}
            className={classes("bd-cookie", aboveTabBar && "bd-cookie--above-tabs", asking && "bd-cookie--asking")}
            role="dialog"
            aria-modal="false"
            aria-labelledby={titleId}
            aria-describedby={whyId}
            tabIndex={-1}
            style={lift > 0 ? ({ "--bd-cookie-lift": `${lift}px` } as CSSProperties) : undefined}
            onKeyDown={onKeyDown}
        >
            <div className="bd-cookie__body">
                {asking && (
                    <span className="bd-cookie__bd" aria-hidden="true">
                        <Mascot pose="still" size={64} />
                    </span>
                )}
                <div className="bd-cookie__strap-row">
                    <span className="bd-cookie__tile" aria-hidden="true">
                        V
                    </span>
                    <span className="bd-cookie__strap">{asking ? words.strapAsk : words.strapSettings}</span>
                    {!asking && (
                        <button type="button" className="bd-cookie__close" aria-label={words.close} onClick={close}>
                            <Icon name="close" size={18} strokeWidth={2} />
                        </button>
                    )}
                </div>
                <h2 id={titleId} className="bd-cookie__title">
                    {asking ? words.titleAsk : isOn ? words.titleOn : words.titleOff}
                </h2>
                <p id={whyId} className="bd-cookie__why">
                    {asking ? (
                        <>
                            {words.why} <span className="bd-cookie__keep">{words.whyKeep}</span>
                        </>
                    ) : isOn ? (
                        words.allowedOn(day)
                    ) : (
                        words.deniedOn(day)
                    )}
                </p>
                <button
                    type="button"
                    className="bd-text-link bd-cookie__more-toggle"
                    aria-expanded={open}
                    aria-controls={moreId}
                    onClick={() => setOpen((was) => !was)}
                >
                    {words.whatGetsStored}
                    <Icon className="bd-cookie__chevron" name="chevronDown" size={16} strokeWidth={2} />
                </button>
                {open && <WhatGetsStored id={moreId} />}
            </div>
            <div className="bd-cookie__foot">
                <div className="bd-cookie__buttons">
                    <Button variant="inverse" onClick={() => answerWith(left.allowed)}>
                        {left.label}
                    </Button>
                    <Button variant="inverse" onClick={() => answerWith(right.allowed)}>
                        {right.label}
                    </Button>
                </div>
                <p className="bd-cookie__line">
                    {asking && `${words.changeAnyTime} `}
                    <ExternalLink href={links.privacyPolicy} arrow={false} className="bd-cookie__policy">
                        {words.privacyPolicy}
                    </ExternalLink>
                </p>
            </div>
        </section>
    );
}

/** What each part keeps, which opens in place under the question. */
function WhatGetsStored({ id }: { id: string }) {
    const [first, second] = words.cookieNames;
    return (
        <div id={id} className="bd-cookie__more">
            <Group heading={words.analyticsHeading} tag={words.optional}>
                <dt>{words.stores}</dt>
                <dd>
                    {words.storesBefore} <code>{first}</code> {words.storesBetween} <code>{second}</code>
                    {words.storesAfter}
                </dd>
                <dt>{words.shows}</dt>
                <dd>{words.showsText}</dd>
                <dt>{words.doesNot}</dt>
                <dd>{words.doesNotText}</dd>
            </Group>
            <Group heading={words.neededHeading} tag={words.alwaysOn}>
                <dt>{words.settings}</dt>
                <dd>{words.settingsText}</dd>
                <dt>{words.signIn}</dt>
                <dd>{words.signInText}</dd>
                <dt>{words.thisAnswer}</dt>
                <dd>{words.thisAnswerText}</dd>
            </Group>
        </div>
    );
}

function Group({ heading, tag, children }: { heading: string; tag: string; children: React.ReactNode }) {
    return (
        <div className="bd-cookie__group">
            <div className="bd-cookie__group-head">
                <h3 className="bd-cookie__group-title">{heading}</h3>
                <Tag tone="outline">{tag}</Tag>
            </div>
            <dl className="bd-cookie__rows">{children}</dl>
        </div>
    );
}

/**
 * How far the box rises so that it stays clear of a toast that is on screen, in the wide layout, where the toast sits
 * at the bottom centre and the box at the bottom left. On phones the toast rises above the box instead.
 */
function useClearOfToast(): number {
    const wide = useMediaQuery(DESKTOP_QUERY);
    const { showing, region } = useToastPresence();
    const [lift, setLift] = useState(0);
    useLayoutEffect(() => {
        const toast = showing && wide ? region.current : null;
        setLift(toast ? Math.ceil(toast.getBoundingClientRect().height) + 12 : 0);
    }, [showing, wide, region]);
    return lift;
}

/** Publishes where the box's top edge is, measured from the bottom of the window, for the toast to sit above on phones. */
function usePublishedTop(box: RefObject<HTMLElement | null>): void {
    useLayoutEffect(() => {
        const element = box.current;
        if (!element) return;
        const root = document.documentElement;
        // The layout position and not the drawn one: the box rises 8px as it appears, and measuring then would leave a
        // toast that sits above it touching it.
        const publish = () => root.style.setProperty("--bd-cookie-top", `${window.innerHeight - element.offsetTop}px`);
        publish();
        window.addEventListener("resize", publish);
        const watching = typeof ResizeObserver === "function" ? new ResizeObserver(publish) : null;
        watching?.observe(element);
        return () => {
            window.removeEventListener("resize", publish);
            watching?.disconnect();
            root.style.removeProperty("--bd-cookie-top");
        };
    }, [box]);
}
