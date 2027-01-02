// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

// A small Chrome DevTools Protocol client for the browser smoke test, with Node's built-ins only.
// Chrome comes from CHROME_BIN or the platform's usual place. No request can leave this computer: every host name but
// localhost resolves to nothing, and every other request, an IP address included, goes to a local proxy that closes
// the connection. Only the live mode names hosts that may be reached (`reachableHosts`), and only those. Each page gets
// its own browser context, so pages share no storage or cache, unless a test asks for another tab of one.

import { spawn } from "node:child_process";
import { existsSync, mkdtempSync, readFileSync, rmSync } from "node:fs";
import net from "node:net";
import { tmpdir } from "node:os";
import { delimiter, join } from "node:path";

export const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

function chromePath() {
    if (process.env.CHROME_BIN) return process.env.CHROME_BIN;
    const candidates =
        process.platform === "darwin"
            ? ["/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"]
            : (process.env.PATH ?? "")
                  .split(delimiter)
                  .flatMap((dir) =>
                      ["google-chrome", "google-chrome-stable", "chromium", "chromium-browser"].map((name) =>
                          join(dir, name),
                      ),
                  );
    const found = candidates.find((path) => existsSync(path));
    if (!found) throw new Error("Chrome not found: set CHROME_BIN to its executable");
    return found;
}

async function refusingProxy() {
    const server = net.createServer((socket) => socket.destroy());
    await new Promise((resolve) => server.listen(0, "127.0.0.1", resolve));
    return server;
}

/** How long Chrome may take to start. The first start on a fresh CI runner once took more than 10 seconds. */
const CHROME_START_MS = 60_000;

/** How many of Chrome's last characters on standard error a failed start reports. */
const CHROME_MESSAGES_KEPT = 4_000;

/**
 * Starts Chrome. [flags] are added to its command line. [reachableHosts] are host names that resolve and bypass the
 * refusing proxy like localhost; with none, the default, nothing but localhost can be reached.
 */
export async function launchChrome(flags = [], { reachableHosts = [] } = {}) {
    for (const host of reachableHosts) {
        if (!/^[a-z0-9]([a-z0-9.-]*[a-z0-9])?$/i.test(host)) throw new Error("A reachable host must be a host name");
    }
    const excluded = ["localhost", ...reachableHosts];
    const resolverRules = `MAP * ~NOTFOUND, ${excluded.map((host) => `EXCLUDE ${host}`).join(", ")}`;
    const bypassList = excluded.join(";");
    const profile = mkdtempSync(join(tmpdir(), "braindance-e2e-"));
    const proxy = await refusingProxy();
    const chrome = spawn(
        chromePath(),
        [
            "--headless=new",
            "--remote-debugging-port=0",
            `--user-data-dir=${profile}`,
            `--host-resolver-rules=${resolverRules}`,
            `--proxy-server=http://127.0.0.1:${proxy.address().port}`,
            `--proxy-bypass-list=${bypassList}`,
            "--disable-background-networking",
            "--disable-component-update",
            "--disable-extensions",
            "--disable-sync",
            "--no-first-run",
            "--no-default-browser-check",
            "--hide-scrollbars",
            // Scrollbars that take room, as on GitHub's Linux runner. The page keeps that room even while they are
            // hidden, so a Mac, whose own scrollbars take none, lays pages out the same way.
            "--disable-features=OverlayScrollbar",
            "--mute-audio",
            ...flags,
            "about:blank",
        ],
        { stdio: ["ignore", "ignore", "pipe"] },
    );
    let messages = "";
    chrome.stderr.setEncoding("utf8");
    chrome.stderr.on("data", (text) => {
        messages = (messages + text).slice(-CHROME_MESSAGES_KEPT);
    });
    let startError = null;
    chrome.once("error", (error) => {
        startError = error;
    });
    let closed = false;
    const close = async () => {
        if (closed) return;
        closed = true;
        socket?.close();
        // A Chrome that never started or was killed has no exit code and sends no further exit event.
        const hasStopped = chrome.pid === undefined || chrome.exitCode !== null || chrome.signalCode !== null;
        if (!hasStopped) {
            const exited = new Promise((resolve) => chrome.once("exit", resolve));
            chrome.kill();
            await exited;
        }
        proxy.close();
        rmSync(profile, { recursive: true, force: true });
    };

    let socket;
    try {
        const portFile = join(profile, "DevToolsActivePort");
        const deadline = Date.now() + CHROME_START_MS;
        const isRunning = () => startError === null && chrome.exitCode === null && chrome.signalCode === null;
        while (!existsSync(portFile) && isRunning() && Date.now() < deadline) await sleep(100);
        if (!existsSync(portFile)) {
            const reason = isRunning()
                ? `did not start within ${CHROME_START_MS / 1000} seconds`
                : `stopped while starting (${startError?.message ?? chrome.signalCode ?? `exit code ${chrome.exitCode}`})`;
            throw new Error(`Chrome ${reason}. Its last messages:\n${messages || "none"}`);
        }
        const [port, path] = readFileSync(portFile, "utf8").split("\n");
        socket = new WebSocket(`ws://127.0.0.1:${port}${path}`);
        await new Promise((resolve, reject) => {
            socket.onopen = resolve;
            socket.onerror = () => reject(new Error("Could not connect to Chrome"));
        });
    } catch (error) {
        await close();
        throw error;
    }

    let lastId = 0;
    const pending = new Map();
    const listeners = new Map();
    socket.onmessage = ({ data }) => {
        const message = JSON.parse(data);
        if (message.id) {
            const call = pending.get(message.id);
            pending.delete(message.id);
            if (message.error) call?.reject(new Error(`${call.method}: ${message.error.message}`));
            else call?.resolve(message.result);
        } else {
            for (const listener of listeners.get(message.sessionId) ?? []) listener(message);
        }
    };
    const send = (method, params = {}, sessionId = undefined) =>
        new Promise((resolve, reject) => {
            const id = ++lastId;
            pending.set(id, { resolve, reject, method });
            socket.send(JSON.stringify({ id, method, params, sessionId }));
        });

    /**
     * A page in a new, empty browser context, or, with [sameContextAs], another tab of that page's context, which
     * shares its storage. A page of a shared context closes only its own tab, and the page that made the context
     * closes the context with every tab in it.
     */
    async function newPage({ width = 1440, height = 900, sameContextAs = null } = {}) {
        const { browserContextId } = sameContextAs
            ? { browserContextId: sameContextAs.browserContextId }
            : await send("Target.createBrowserContext", {
                  proxyServer: `http://127.0.0.1:${proxy.address().port}`,
                  proxyBypassList: bypassList,
              });
        const { targetId } = await send("Target.createTarget", { url: "about:blank", browserContextId });
        const { sessionId } = await send("Target.attachToTarget", { targetId, flatten: true });
        listeners.set(sessionId, []);
        const page = {
            browserContextId,
            send: (method, params) => send(method, params, sessionId),
            on: (listener) => listeners.get(sessionId).push(listener),
            async evaluate(expression) {
                const result = await page.send("Runtime.evaluate", {
                    expression,
                    awaitPromise: true,
                    returnByValue: true,
                });
                if (result.exceptionDetails) {
                    throw new Error(result.exceptionDetails.exception?.description ?? result.exceptionDetails.text);
                }
                return result.result.value;
            },
            async waitFor(expression, timeout = 10_000) {
                const end = Date.now() + timeout;
                for (;;) {
                    if (await page.evaluate(expression).catch(() => false)) return;
                    if (Date.now() > end) throw new Error(`Timed out after ${timeout} ms waiting for: ${expression}`);
                    await sleep(50);
                }
            },
            async resize(newWidth, newHeight = height) {
                await page.send("Emulation.setDeviceMetricsOverride", {
                    width: newWidth,
                    height: newHeight,
                    deviceScaleFactor: 1,
                    mobile: false,
                });
            },
            async close() {
                listeners.delete(sessionId);
                if (sameContextAs) await send("Target.closeTarget", { targetId }).catch(() => {});
                else await send("Target.disposeBrowserContext", { browserContextId }).catch(() => {});
            },
        };
        await page.resize(width, height);
        return page;
    }

    return { newPage, close };
}
