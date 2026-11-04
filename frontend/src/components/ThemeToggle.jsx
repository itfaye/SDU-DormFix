import { useState } from "react";
import { getTheme, setTheme } from "../theme.js";

const NEXT = { auto: "light", light: "dark", dark: "auto" };
const LABEL = { auto: "Auto", light: "Light", dark: "Dark" };

/** Switches between following the system, light and dark. */
export default function ThemeToggle({ className = "linkbtn" }) {
  const [theme, setLocal] = useState(getTheme());
  const change = () => {
    const next = NEXT[theme];
    setTheme(next);
    setLocal(next);
  };
  return (
    <button type="button" className={className} onClick={change} aria-label={`Colour theme: ${LABEL[theme]}. Click to change.`}>
      Theme: {LABEL[theme]}
    </button>
  );
}
