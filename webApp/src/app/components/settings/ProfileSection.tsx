// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import {
    ErrorKind,
    type FormProblemView,
    LibrarySection,
    ProfileSettingsPhase,
    type ProfileSettingsScreen,
    type ProfileSettingsView,
    ProfileSwitchKey,
    type SwitchView,
} from "braindance";
import { type ReactNode, useEffect, useId, useRef, useState } from "react";
import { useApp } from "../../bridge/AppContext";
import { useObservable } from "../../bridge/useObservable";
import { Link } from "../../router/Link";
import { usePageHolder } from "../../router/RouterContext";
import { usePhoneLayout } from "../browse/PageParts";
import { Button } from "../ui/Button";
import { Field } from "../ui/Field";
import { Icon } from "../ui/Icon";
import { InitialAvatar } from "../ui/InitialAvatar";
import { FailedSection } from "../ui/SectionNotice";
import { Skeleton } from "../ui/Skeleton";
import { Switch } from "../ui/Switch";
import { TextLink } from "../ui/TextLink";
import { SettingsLayout } from "./SettingsLayout";
import { GroupTitle } from "./SettingsParts";
import { settingsStrings } from "./settingsStrings";

const text = settingsStrings.profile;

interface Values {
    displayName: string;
    handle: string;
    bio: string;
}

const savedValues = (view: ProfileSettingsView): Values => ({
    displayName: view.displayName,
    handle: view.handle,
    bio: view.bio,
});

/**
 * Public profile (WebSettings, WebMSettingsProfile): the photo, the name, the username, the bio, and who can see the
 * profile. The text saves with Save changes, only what changed. The switches save at once. Kotlin holds every rule: the
 * limits, what a failed save means, and what a switch shows while it saves.
 */
export function ProfilePart() {
    const app = useApp();
    const holder = usePageHolder("profile-settings", () => app.openProfileSettings());
    const view = useObservable(holder.state);
    const phone = usePhoneLayout();
    // The way to the page others see, once there is a username to open it by.
    const own = view.phase === ProfileSettingsPhase.Ready && view.handle ? app.routes.user(view.handle) : null;
    const action = own ? (
        <Link
            to={own}
            className="bd-text-link bd-text-link--right bd-settings__view"
            aria-label={settingsStrings.viewProfile}
        >
            {phone ? settingsStrings.view : settingsStrings.viewProfile}
            {!phone && <Icon name="chevronRight" size={16} strokeWidth={2} />}
        </Link>
    ) : undefined;
    return (
        <SettingsLayout
            part="Profile"
            signedIn
            title={settingsStrings.publicProfile}
            intro={settingsStrings.profile.intro}
            action={action}
        >
            <ProfileBody holder={holder} view={view} />
        </SettingsLayout>
    );
}

export function ProfileBody({ holder, view }: { holder: ProfileSettingsScreen; view: ProfileSettingsView }) {
    const username = useRef<HTMLInputElement>(null);
    if (view.phase === ProfileSettingsPhase.Loading || view.phase === ProfileSettingsPhase.Idle) {
        return <ProfileSkeleton />;
    }
    if (view.phase === ProfileSettingsPhase.Failed) {
        return <FailedSection error={view.error ?? ErrorKind.Unknown} onRetry={() => holder.retry()} />;
    }
    return (
        <>
            <ProfileForm
                key={view.account}
                view={view}
                usernameRef={username}
                onSave={(values) => holder.save(values.displayName, values.handle, values.bio)}
                onTyping={() => holder.clearSave()}
                isChanged={(values) => holder.isChanged(values.displayName, values.handle, values.bio)}
            />
            <WhoCanSee view={view} usernameRef={username} onSwitch={(key, on) => holder.setSwitch(key, on)} />
        </>
    );
}

function ProfileSkeleton() {
    return (
        <div className="bd-settings__card bd-settings__form" aria-busy="true">
            <Skeleton width="30%" />
            <Skeleton width="100%" />
            <Skeleton width="100%" />
            <Skeleton width="100%" />
        </div>
    );
}

function problemMessage(problem: FormProblemView | null): string | null {
    return problem ? text.problems[problem.problem.name] : null;
}

function ProfileForm({
    view,
    usernameRef,
    onSave,
    onTyping,
    isChanged,
}: {
    view: ProfileSettingsView;
    usernameRef: React.RefObject<HTMLInputElement | null>;
    onSave: (values: Values) => void;
    onTyping: () => void;
    isChanged: (values: Values) => boolean;
}) {
    const rules = useApp().profileRules;
    const [values, setValues] = useState<Values>(() => savedValues(view));
    const saving = view.save.name === "Saving";
    const dirty = isChanged(values);
    // A save that went through leaves the form as the server has it. The count grows with every save, so two in a row
    // each reset it and are each announced.
    const savedCount = useRef(view.saveCount);
    useEffect(() => {
        if (view.saveCount === savedCount.current) return;
        savedCount.current = view.saveCount;
        setValues(savedValues(view));
    }, [view]);
    const problem = view.save.name === "Failed" ? view.problem : null;
    const message = problemMessage(problem ?? null);
    const field = problem?.field?.name;
    const display = useRef<HTMLInputElement>(null);
    const bio = useRef<HTMLTextAreaElement>(null);
    // Focus goes to the field a failed save names, once, as the problem arrives.
    const shown = useRef<string | null>(null);
    useEffect(() => {
        const key = problem ? `${problem.problem.name}:${view.save.name}` : null;
        if (key === shown.current) return;
        shown.current = key;
        if (field === "Username") usernameRef.current?.focus();
        else if (field === "DisplayName") display.current?.focus();
        else if (field === "Bio") bio.current?.focus();
    }, [problem, field, view.save, usernameRef]);
    const edit = (change: Partial<Values>) => {
        onTyping();
        setValues((current) => ({ ...current, ...change }));
    };
    return (
        <form
            className="bd-settings__card bd-settings__form"
            noValidate
            onSubmit={(event) => {
                event.preventDefault();
                if (!saving) onSave(values);
            }}
        >
            <div className="bd-settings__photo">
                <InitialAvatar
                    name={values.displayName || values.handle}
                    className="bd-settings__avatar"
                    iconSize={30}
                />
                <div className="bd-settings__photo-body">
                    <div className="bd-settings__photo-actions">
                        <Button variant="secondary" disabled>
                            {text.photoChange}
                        </Button>
                        <Button variant="ghost" disabled>
                            {text.photoRemove}
                        </Button>
                    </div>
                    <span className="bd-settings__photo-note">{text.photoSoon}</span>
                </div>
            </div>
            <Field
                label={text.displayName}
                value={values.displayName}
                ref={display}
                autoComplete="off"
                readOnly={saving}
                error={field === "DisplayName" ? message : null}
                labelAction={
                    <Counter count={rules.displayNameLength(values.displayName)} limit={rules.maxDisplayName} />
                }
                onChange={(event) => edit({ displayName: event.target.value })}
            />
            <HandleField
                value={values.handle}
                inputRef={usernameRef}
                readOnly={saving}
                error={field === "Username" ? message : null}
                onChange={(handle) => edit({ handle })}
            />
            <BioField
                value={values.bio}
                inputRef={bio}
                readOnly={saving}
                error={field === "Bio" ? message : null}
                onChange={(next) => edit({ bio: next })}
            />
            {message && field == null && (
                <p className="bd-settings__form-error" role="alert">
                    {message}
                </p>
            )}
            <div className="bd-settings__actions">
                <Button type="submit" variant="primary" busy={saving}>
                    {saving ? text.saving : text.save}
                </Button>
                <Button
                    variant="secondary"
                    className={dirty ? "" : "bd-settings__discard--idle"}
                    disabled={saving}
                    onClick={() => {
                        onTyping();
                        setValues(savedValues(view));
                    }}
                >
                    {text.discard}
                </Button>
                <span className="bd-visually-hidden" role="status">
                    {view.save.name === "Saved" ? text.saved : ""}
                </span>
            </div>
        </form>
    );
}

function WhoCanSee({
    view,
    usernameRef,
    onSwitch,
}: {
    view: ProfileSettingsView;
    usernameRef: React.RefObject<HTMLInputElement | null>;
    onSwitch: (key: ProfileSwitchKey, on: boolean) => void;
}) {
    const app = useApp();
    return (
        <section className="bd-settings__group" aria-labelledby="settings-who-title">
            <GroupTitle id="settings-who-title">{text.whoCanSee}</GroupTitle>
            <div className="bd-settings__card bd-settings__card--rows">
                <SwitchRow
                    title={text.publicProfile}
                    detail={text.publicProfileDetail}
                    state={view.publicProfile}
                    usernameRef={usernameRef}
                    onChange={(on) => onSwitch(ProfileSwitchKey.Public, on)}
                />
                <SwitchRow
                    title={text.showGames}
                    detail={text.showGamesDetail}
                    state={view.games}
                    usernameRef={usernameRef}
                    onChange={(on) => onSwitch(ProfileSwitchKey.Games, on)}
                />
                <SwitchRow
                    title={text.showWishlist}
                    detail={text.showWishlistDetail}
                    state={view.wishlist}
                    usernameRef={usernameRef}
                    onChange={(on) => onSwitch(ProfileSwitchKey.Wishlist, on)}
                />
                <div className="bd-settings__row">
                    <div className="bd-settings__row-text">
                        <span className="bd-settings__row-title">{text.lists}</span>
                        <span className="bd-settings__row-detail">{text.listsDetail}</span>
                    </div>
                    <TextLink
                        to={app.routes.librarySection(LibrarySection.Lists)}
                        chevron
                        className="bd-settings__row-link"
                    >
                        {text.manageInLibrary}
                    </TextLink>
                </div>
            </div>
            <p className="bd-settings__note">{text.switchesNote}</p>
        </section>
    );
}

/** How much of the field's limit is used, at the end of its label row. */
function Counter({ count, limit }: { count: number; limit: number }) {
    return <span className="bd-settings__counter">{text.counter(count, limit)}</span>;
}

function FieldError({ id, children }: { id: string; children: ReactNode }) {
    return (
        <p id={id} className="bd-field__error" aria-live="polite">
            {children && (
                <>
                    <Icon className="bd-field__error-icon" name="alert" size={16} strokeWidth={2} />
                    <span>{children}</span>
                </>
            )}
        </p>
    );
}

/** The username: an @ before it, and the address the profile will have under it. */
function HandleField({
    value,
    inputRef,
    readOnly,
    error,
    onChange,
}: {
    value: string;
    inputRef: React.RefObject<HTMLInputElement | null>;
    readOnly: boolean;
    error: string | null;
    onChange: (handle: string) => void;
}) {
    const rules = useApp().profileRules;
    const id = useId();
    const hintId = `${id}-hint`;
    const errorId = `${id}-error`;
    return (
        <div className="bd-field">
            <div className="bd-field__label-row">
                <label className="bd-field__label" htmlFor={id}>
                    {text.username}
                </label>
            </div>
            <div className="bd-field__box">
                <span className="bd-field__prefix" aria-hidden="true">
                    @
                </span>
                <input
                    id={id}
                    ref={inputRef}
                    className="bd-field__input bd-field__input--prefixed"
                    value={value}
                    maxLength={rules.maxHandle}
                    readOnly={readOnly}
                    autoComplete="off"
                    autoCapitalize="none"
                    spellCheck={false}
                    aria-invalid={error ? true : undefined}
                    aria-describedby={error ? `${hintId} ${errorId}` : hintId}
                    onChange={(event) => onChange(event.target.value)}
                />
            </div>
            <div id={hintId} className="bd-field__hint">
                {text.link(window.location.host, value)}
            </div>
            <FieldError id={errorId}>{error}</FieldError>
        </div>
    );
}

/** The bio: a few lines of text under the same label row as the other fields. */
function BioField({
    value,
    inputRef,
    readOnly,
    error,
    onChange,
}: {
    value: string;
    inputRef: React.RefObject<HTMLTextAreaElement | null>;
    readOnly: boolean;
    error: string | null;
    onChange: (bio: string) => void;
}) {
    const rules = useApp().profileRules;
    const id = useId();
    const errorId = `${id}-error`;
    return (
        <div className="bd-field">
            <div className="bd-field__label-row">
                <label className="bd-field__label" htmlFor={id}>
                    {text.bio}
                </label>
                <Counter count={rules.bioLength(value)} limit={rules.maxBio} />
            </div>
            <div className="bd-field__box">
                <textarea
                    id={id}
                    ref={inputRef}
                    className="bd-field__input bd-settings__textarea"
                    value={value}
                    rows={3}
                    readOnly={readOnly}
                    aria-invalid={error ? true : undefined}
                    aria-describedby={error ? errorId : undefined}
                    onChange={(event) => onChange(event.target.value)}
                />
            </div>
            <FieldError id={errorId}>{error}</FieldError>
        </div>
    );
}

/** A setting that applies at once: its name and what it does, the switch at the end, and why it did not save. */
function SwitchRow({
    title,
    detail,
    state,
    usernameRef,
    onChange,
}: {
    title: string;
    detail: string;
    state: SwitchView;
    usernameRef: React.RefObject<HTMLInputElement | null>;
    onChange: (checked: boolean) => void;
}) {
    const detailId = useId();
    const messageId = useId();
    const message = state.message ? text.switchMessages[state.message.name] : null;
    // A switch that needs a username sends the person there, once, as the message arrives.
    const needsUsername = state.message?.name === "UsernameRequired";
    useEffect(() => {
        if (needsUsername) usernameRef.current?.focus();
    }, [needsUsername, usernameRef]);
    return (
        <div className="bd-settings__row bd-settings__row--switch">
            <div className="bd-settings__row-text">
                <span className="bd-settings__row-title">{title}</span>
                <span id={detailId} className="bd-settings__row-detail">
                    {detail}
                </span>
                <span id={messageId} className="bd-settings__row-problem" role="alert">
                    {message}
                </span>
            </div>
            <Switch
                checked={state.on}
                onChange={onChange}
                aria-label={title}
                aria-describedby={message ? `${detailId} ${messageId}` : detailId}
                aria-busy={state.saving || undefined}
            />
        </div>
    );
}
