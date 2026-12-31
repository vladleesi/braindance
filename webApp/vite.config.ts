// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// Builds and serves the web app. Gradle runs every command here (see webApp/build.gradle.kts) and passes the build's
// settings as environment variables: the Kotlin library to bundle, the static files, the base path, the content
// security policy, and the VITE_* values the app reads.
import { createHash } from "node:crypto";
import { existsSync, readFileSync } from "node:fs";
import { resolve } from "node:path";
import react from "@vitejs/plugin-react";
import type { Plugin, ViteDevServer } from "vite";
import { defineConfig } from "vitest/config";

const root = import.meta.dirname;
const env = process.env;
const library = resolve(root, env.BRAINDANCE_LIBRARY ?? "build/dist/js/productionLibrary");
const publicDir = env.BRAINDANCE_PUBLIC_DIR ? resolve(root, env.BRAINDANCE_PUBLIC_DIR) : false;
const outDir = resolve(root, env.BRAINDANCE_OUT_DIR ?? "build/vite/web");
const base = env.BRAINDANCE_BASE ?? "/";

export default defineConfig({
    root,
    base,
    publicDir,
    // Only the VITE_* values Gradle sets reach the app; no .env file is read.
    envDir: false,
    // Sentry's library keeps its debug logging and tracing code unless a build says it does not need them.
    define: { __SENTRY_DEBUG__: "false", __SENTRY_TRACING__: "false" },
    plugins: [react(), developmentPolicy(), notFoundPages(), fixtureImagesOnlyInFixtureBuilds()],
    resolve: {
        alias: [
            { find: /^braindance$/, replacement: resolve(library, "braindance.mjs") },
            // Ktor imports `ws` only when it runs in Node, never in a browser, so no copy of it ships.
            { find: /^ws$/, replacement: resolve(root, "src/app/bridge/noWebSocketModule.ts") },
        ],
    },
    build: {
        outDir,
        emptyOutDir: true,
        target: "es2022",
        // Every asset is a file, since the content security policy allows no data: URLs.
        assetsInlineLimit: 0,
        // webDistribution reads which chunks each page's code needs from the manifest and does not deploy it.
        manifest: true,
        sourcemap: true,
        rolldownOptions: {
            output: {
                // Keep the libraries' licence comments (React, @js-joda/core), which minifying would otherwise drop.
                comments: { legal: true },
                codeSplitting: {
                    groups: [
                        // The Kotlin library's own output in a chunk of its own, so its size can be checked on its own.
                        // The npm package kotlinx-datetime imports is not Kotlin output and gets its own chunk.
                        { name: "js-joda", test: /node_modules[\\/]@js-joda[\\/]/, priority: 3 },
                        { name: "kotlin", test: (id: string) => id.startsWith(library), priority: 2 },
                        { name: "react", test: /node_modules[\\/](react|react-dom|scheduler)[\\/]/, priority: 1 },
                        // Whatever the first download needs stays together. Without this group a module that both the
                        // first download and a lazy page import is split into a chunk of its own, which Home then
                        // waits for as well.
                        { name: "app", tags: ["$initial"], priority: 0 },
                        // Style files that one journey loads together go out as one, which compresses better than
                        // many small files and keeps all CSS within its budget. A page may load rules it does not
                        // use, and rules of one group arrive in the build's order, so none may override another.
                        ...[
                            ["game-styles", /[\\/](detail|gameHero|media)\.css$/],
                            ["browse-styles", /[\\/](lastScene|planned|comingSoon|discover)\.css$/],
                            ["form-styles", /[\\/](formControls|auth|settings)\.css$/],
                            ["library-styles", /[\\/](library|profile)\.css$/],
                        ].map(([name, test]) => ({ name: name as string, test: test as RegExp, priority: 4 })),
                    ],
                },
            },
        },
    },
    server: {
        port: 8080,
        strictPort: true,
        // The changelog pages read the release notes from the repository's CHANGELOG.md.
        fs: {
            allow: [
                root,
                resolve(root, "../docs/branding/logo/svg"),
                resolve(root, "../docs/branding/mascot/svg"),
                resolve(root, "../shared/src/commonMain/composeResources/drawable/ic_google_g.png"),
                resolve(root, "../CHANGELOG.md"),
            ],
        },
    },
    test: {
        environment: "jsdom",
        include: ["src/app/**/*.test.{ts,tsx}"],
        setupFiles: ["src/app/testing/setup.ts"],
        restoreMocks: true,
    },
});

/**
 * Keeps the sample images of API fixtures out of every build that has no fixtures. `images.ts` imports the module that
 * draws them, and a build without fixtures gets a module that draws none, so neither their addresses nor their code
 * is bundled, source maps included. Gradle says which build this is. The development server and the tests use the real
 * module, which checks the build's API itself.
 */
function fixtureImagesOnlyInFixtureBuilds(): Plugin {
    const standIn = resolve(root, "src/app/fixtures/noFixtureImages.ts");
    return {
        name: "braindance-fixture-images",
        apply: "build",
        enforce: "pre",
        resolveId(source, importer) {
            if (env.BRAINDANCE_API_FIXTURES === "true" || !importer || !/(^|\/)fixtures\/fixtureImages$/.test(source)) {
                return null;
            }
            return standIn;
        },
    };
}

/**
 * The development server's page needs what production never does: React's refresh preamble and Vite's client run
 * inline scripts and styles and talk to the server over a WebSocket. The policy grows only here, by the inline
 * scripts' hashes, inline styles, and the server's own WebSocket.
 */
function developmentPolicy(): Plugin {
    return {
        name: "braindance-development-policy",
        apply: "serve",
        transformIndexHtml: {
            order: "post",
            handler(html, context) {
                const server = context.server;
                const hashes = [...html.matchAll(/<script type="module">([\s\S]*?)<\/script>/g)].map(
                    (match) =>
                        `'sha256-${createHash("sha256")
                            .update(match[1] ?? "")
                            .digest("base64")}'`,
                );
                const socket = server ? `ws://localhost:${server.config.server.port}` : "";
                return html.replace(
                    /(<meta http-equiv="Content-Security-Policy"\s+content=")([^"]*)(")/,
                    (_, start, policy, end) => {
                        const relaxed = String(policy)
                            .replace("script-src 'self'", `script-src 'self' ${hashes.join(" ")}`)
                            .replace("style-src 'self'", "style-src 'self' 'unsafe-inline'")
                            .replace("connect-src 'self'", `connect-src 'self' ${socket}`);
                        return `${start}${relaxed}${end}`;
                    },
                );
            },
        },
    };
}

/**
 * The development server answers like the hosted site: the app's page for the addresses it serves, and the static
 * 404 page with status 404 for the rest. The app itself still decides what an address shows.
 */
function notFoundPages(): Plugin {
    const screens = new Set([
        "/",
        "/popular",
        "/anticipated",
        "/events",
        "/giveaways",
        "/all-time",
        "/discover",
        "/releases",
        "/news",
        "/library",
        "/library/import",
        "/library/playing",
        "/library/completed",
        "/library/backlog",
        "/library/paused",
        "/library/dropped",
        "/library/wishlist",
        "/library/lists",
        "/about",
        "/changelog",
        "/roadmap",
        "/links",
        // Deprecated since 0.40.0: /profile and /account go with legacyPaths in AppPage.kt.
        "/profile",
        "/sign-in",
        "/account",
        "/settings",
        "/settings/profile",
        "/settings/security",
        "/settings/appearance",
    ]);
    const release = /^\/changelog\/[0-9]+\.[0-9]+\.[0-9]+$/;
    const detail = /^\/(?:games|game|events|giveaway)\/([1-9][0-9]{0,9})$/;
    const profile =
        /^\/u\/[a-z0-9_]{3,30}(?:\/(?:games|wishlist|lists(?:\/[0-9a-f]{8}(?:(?:-[0-9a-f]{4}){3}-[0-9a-f]{12})?)?))?$/i;
    const list =
        /^\/lists\/(?!0{8}-0{4}-0{4}-0{4}-0{12}$)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/;
    return {
        name: "braindance-not-found-pages",
        apply: "serve",
        configureServer(server: ViteDevServer) {
            server.middlewares.use((request, response, next) => {
                if (request.method !== "GET" && request.method !== "HEAD") return next();
                const accept = request.headers.accept ?? "";
                if (!accept.includes("text/html")) return next();
                const url = new URL(request.url ?? "/", "http://localhost");
                const prefix = base.replace(/\/$/, "");
                if (!url.pathname.startsWith(`${prefix}/`)) return next();
                const path = url.pathname.slice(prefix.length) || "/";
                const id = detail.exec(path)?.[1];
                const known = [release, list, profile].some((pattern) => pattern.test(path));
                if (screens.has(path) || known || (id && Number(id) <= 2147483647)) return next();
                const page = publicDir ? resolve(publicDir, "404.html") : "";
                if (!page || !existsSync(page)) return next();
                response.statusCode = 404;
                response.setHeader("Content-Type", "text/html; charset=utf-8");
                response.end(readFileSync(page));
            });
        },
    };
}
