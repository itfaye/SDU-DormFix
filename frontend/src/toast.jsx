import { createContext, useCallback, useContext, useRef, useState } from "react";

const ToastContext = createContext(() => {});

export function ToastProvider({ children }) {
  const [text, setText] = useState("");
  const [visible, setVisible] = useState(false);
  const timer = useRef();

  const show = useCallback((message) => {
    setText(message);
    setVisible(true);
    clearTimeout(timer.current);
    timer.current = setTimeout(() => setVisible(false), 2800);
  }, []);

  return (
    <ToastContext.Provider value={show}>
      {children}
      <div className={`toast ${visible ? "on" : ""}`} role="status" aria-live="polite">{text}</div>
    </ToastContext.Provider>
  );
}

export const useToast = () => useContext(ToastContext);
