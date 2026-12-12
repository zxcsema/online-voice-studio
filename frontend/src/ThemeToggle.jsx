import React, { useEffect, useLayoutEffect, useState } from "react";

const themeKey = "studio-theme";
const systemTheme = matchMedia("(prefers-color-scheme: dark)");

function savedTheme() {
    try {
        const theme = localStorage.getItem(themeKey);
        return theme === "light" || theme === "dark" ? theme : null;
    } catch {
        return null;
    }
}

export function ThemeToggle() {
    const [choice, setChoice] = useState(savedTheme);
    const [systemDark, setSystemDark] = useState(systemTheme.matches);
    const dark = choice ? choice === "dark" : systemDark;

    useLayoutEffect(() => {
        const root = document.documentElement;
        root.dataset.theme = dark ? "dark" : "light";
        document.querySelector('meta[name="color-scheme"]').content = root.dataset.theme;
        document.querySelector('meta[name="theme-color"]').content = getComputedStyle(root).getPropertyValue("--canvas").trim();
    }, [dark]);

    useEffect(() => {
        const onSystemTheme = event => setSystemDark(event.matches);
        const onSavedTheme = event => {
            if (event.key === themeKey || event.key === null) {
                setChoice(savedTheme());
            }
        };
        systemTheme.addEventListener("change", onSystemTheme);
        window.addEventListener("storage", onSavedTheme);
        return () => {
            systemTheme.removeEventListener("change", onSystemTheme);
            window.removeEventListener("storage", onSavedTheme);
        };
    }, []);

    function toggle() {
        const theme = dark ? "light" : "dark";
        setChoice(theme);
        try {
            localStorage.setItem(themeKey, theme);
        } catch {
            // The theme can still be switched when browser storage is unavailable.
        }
    }

    return (
        <button
            className="secondary theme-toggle"
            type="button"
            aria-label="Тёмная тема"
            aria-pressed={dark}
            title={dark ? "Включить светлую тему" : "Включить тёмную тему"}
            onClick={toggle}
        >
            <span className={dark ? "theme-sun" : "theme-moon"} aria-hidden="true" />
        </button>
    );
}
