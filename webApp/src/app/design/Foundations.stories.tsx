// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

import { useEffect, useState } from "react";
import preview from "#storybook/preview";
import { Button } from "../components/ui/Button";
import { SectionHeader } from "../components/ui/SectionHeader";
import tokensCss from "../styles/tokens.css?raw";

/**
 * The design's foundations as the app's CSS defines them. Tokens are read from tokens.css itself, and each value from
 * the page, so a new or changed token shows here without editing this file. The theme comes from the toolbar.
 */
const meta = preview.meta({
    title: "Foundations",
    tags: ["!autodocs"],
});

interface TokenGroup {
    title: string;
    note: string | null;
    names: string[];
}

// The groups are separated by blank lines in tokens.css. A group not named here is still shown.
const groupTitles: Record<string, string> = {
    "--bd-bg": "Surfaces and text",
    "--bd-ink": "Ink, over artwork",
    "--bd-scrim-fade": "Hero scrims",
    "--bd-cyan": "Brand and trail",
    "--bd-font": "Type and motion",
    "--bd-radius-thumb": "Corner radius",
    "--bd-page-width": "Layout",
};

function tokenGroups(css: string): TokenGroup[] {
    const start = css.indexOf(":root {");
    const block = css.slice(start, css.indexOf("\n}", start));
    return block
        .split(/\n\s*\n/)
        .map((chunk) => {
            const names = [...chunk.matchAll(/(--bd-[\w-]+)\s*:/g)].map((match) => match[1] ?? "");
            const note = /\/\*\s*([\s\S]*?)\s*\*\//.exec(chunk)?.[1]?.replace(/\s+/g, " ") ?? null;
            return { title: groupTitles[names[0] ?? ""] ?? "More tokens", note, names };
        })
        .filter((group) => group.names.length > 0);
}

const groups = tokenGroups(tokensCss);

type SampleKind = "color" | "image" | "shadow" | "radius" | null;

function sampleKind(name: string, value: string): SampleKind {
    if (name.includes("radius")) return "radius";
    if (name.includes("trail") || name.includes("shadow")) return "shadow";
    if (value.includes("gradient")) return "image";
    return value && CSS.supports("color", value) ? "color" : null;
}

function Sample({ name, kind }: { name: string; kind: SampleKind }) {
    switch (kind) {
        case "color":
        case "image":
            return <span className="sb-token__sample" style={{ background: `var(${name})` }} />;
        case "shadow":
            return <span className="sb-token__sample sb-token__sample--shadow" style={{ boxShadow: `var(${name})` }} />;
        case "radius":
            return <span className="sb-token__sample" style={{ borderRadius: `var(${name})` }} />;
        default:
            return null;
    }
}

/**
 * Reads every token's value once the theme is on the page. The story mounts [Tokens] again for each theme, and a
 * passive effect runs after ThemeProvider's layout effect has set data-theme.
 */
function useTokenValues(): Record<string, string> {
    const [values, setValues] = useState<Record<string, string>>({});
    useEffect(() => {
        const style = getComputedStyle(document.documentElement);
        const next: Record<string, string> = {};
        for (const group of groups) {
            for (const name of group.names) next[name] = style.getPropertyValue(name).trim();
        }
        setValues(next);
    }, []);
    return values;
}

function Tokens() {
    const values = useTokenValues();
    return (
        <div className="sb-page">
            {groups.map((group) => (
                <section key={group.names[0]} className="sb-group">
                    <SectionHeader title={group.title} />
                    {group.note && <p className="sb-group__note">{group.note}</p>}
                    <div className="sb-tokens">
                        {group.names.map((name) => {
                            const value = values[name] ?? "";
                            return (
                                <div key={name} className="sb-token">
                                    <Sample name={name} kind={sampleKind(name, value)} />
                                    <span className="sb-token__text">
                                        <code className="sb-token__name">{name}</code>
                                        <span className="sb-token__value">{value}</span>
                                    </span>
                                </div>
                            );
                        })}
                    </div>
                </section>
            ))}
        </div>
    );
}

export const AllTokens = meta.story({
    name: "Tokens",
    render: (_args, { globals }) => <Tokens key={String(globals.theme)} />,
});

export const Typography = meta.story({
    render: () => (
        <div className="sb-page">
            <section className="sb-group">
                <span className="sb-label">Page title</span>
                <h1 className="bd-title">Find what to play next</h1>
                <span className="sb-label">Lead</span>
                <p className="bd-lead">
                    Plain Poppins, neutral surfaces, and spacing carry the hierarchy. The covers carry the colour.
                </p>
            </section>
            <section className="sb-group">
                <span className="sb-label">Section header</span>
                <SectionHeader title="Popular right now" seeAll="/popular" />
            </section>
            <section className="sb-group">
                <span className="sb-label">Weights</span>
                <div className="sb-weights">
                    <span className="sb-weight-400">Regular 400</span>
                    <span className="sb-weight-500">Medium 500</span>
                    <span className="sb-weight-600">Semibold 600</span>
                    <span className="sb-weight-700">Bold 700</span>
                </div>
            </section>
        </div>
    ),
});

export const Trail = meta.story({
    render: () => (
        <div className="sb-page">
            <section className="sb-group">
                <SectionHeader title="The trail is a signal" />
                <p className="sb-group__note">
                    Three flat copies behind an element: cyan, magenta, yellow. It marks the main action and the thing
                    you picked, and nothing else. Hover the primary button to see it lift into the medium trail.
                </p>
                <div className="sb-row">
                    <Button variant="primary">Primary action</Button>
                    <Button variant="secondary">Secondary, no trail</Button>
                </div>
            </section>
            <section className="sb-group">
                <span className="sb-label">Motion: hover lifts 3 px into the trail in var(--bd-motion)</span>
                <span className="sb-motion" />
            </section>
        </div>
    ),
});
