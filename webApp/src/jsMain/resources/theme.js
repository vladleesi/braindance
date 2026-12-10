// SPDX-License-Identifier: MPL-2.0

// Apply the theme the app stored (ThemeHolder in the web module's facade) before the page paints.
{
    let light;
    try {
        const theme = localStorage.getItem("braindance.theme");
        if (theme === "light" || theme === "dark") {
            light = theme === "light";
        } else if (theme !== "system") {
            const legacyLight = localStorage.getItem("braindance.lightTheme");
            if (legacyLight === "true" || legacyLight === "false") {
                light = legacyLight === "true";
            }
        }
    } catch {
        // Follow the system when storage is blocked.
    }
    if (light ?? !matchMedia("(prefers-color-scheme: dark)").matches) {
        document.documentElement.dataset.theme = "light";
        document.querySelector('meta[name="theme-color"]').content = "#FFFFFF";
    }
}
