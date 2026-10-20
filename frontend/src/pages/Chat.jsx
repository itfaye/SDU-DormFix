import { useEffect, useRef, useState } from "react";
import Icon from "../components/Icon.jsx";
import { PageHead } from "../components/ui.jsx";
import { useAuth } from "../auth.jsx";
import { useToast } from "../toast.jsx";
import { api } from "../api.js";
import { ROLE, initials, pad } from "../constants.js";

/** Shared dorm chat. New messages are fetched every 3 seconds with ?afterId=. */
export default function Chat() {
  const { user } = useAuth();
  const toast = useToast();
  const [messages, setMessages] = useState([]);
  const [text, setText] = useState("");
  const [sending, setSending] = useState(false);
  const lastId = useRef(null);
  const box = useRef(null);
  const stick = useRef(true);

  useEffect(() => {
    let alive = true;
    const load = async () => {
      try {
        const path = lastId.current ? `/chat?afterId=${lastId.current}` : "/chat";
        const fresh = await api(path);
        if (!alive || !fresh.length) return;
        lastId.current = fresh[fresh.length - 1].id;
        setMessages((prev) => {
          const seen = new Set(prev.map((m) => m.id));
          return [...prev, ...fresh.filter((m) => !seen.has(m.id))];
        });
      } catch {
        /* keep polling */
      }
    };
    load();
    const t = setInterval(load, 3000);
    return () => { alive = false; clearInterval(t); };
  }, []);

  useEffect(() => {
    if (stick.current && box.current) box.current.scrollTop = box.current.scrollHeight;
  }, [messages]);

  const onScroll = () => {
    const el = box.current;
    stick.current = el.scrollHeight - el.scrollTop - el.clientHeight < 80;
  };

  const send = async () => {
    const value = text.trim();
    if (!value || sending) return;
    setSending(true);
    try {
      const m = await api("/chat", { method: "POST", body: { text: value } });
      setText("");
      stick.current = true;
      lastId.current = Math.max(lastId.current || 0, m.id);
      setMessages((prev) => (prev.some((x) => x.id === m.id) ? prev : [...prev, m]));
    } catch (e) {
      toast(e.message);
    } finally {
      setSending(false);
    }
  };

  return (
    <>
      <PageHead title="Dorm Chat" sub="One conversation for residents, maintenance staff and the dormitory office." />
      <div className="card chat">
        <div className="chat-h">
          <div><h3>SDU Dormitory · Everyone</h3><span className="cs" style={{ margin: 0 }}>{messages.length} messages</span></div>
          <span className="tag">You post as {ROLE[user.role]}</span>
        </div>
        <div className="msgs" ref={box} onScroll={onScroll} aria-live="polite">
          {messages.length === 0 && <div className="empty" style={{ margin: "auto" }}><b>Say hello</b>Write the first message to your neighbours.</div>}
          {messages.map((m) => {
            const me = m.authorId === user.id;
            const t = new Date(m.createdAt);
            return (
              <div key={m.id} className={`msg ${me ? "me" : ""}`}>
                <div className="ava">{initials(m.authorName)}</div>
                <div className="bub">
                  <div className="h">
                    <b>{me ? "You" : m.authorName}</b>
                    <span>{ROLE[m.authorRole]}{m.authorRoom ? ` · Room ${m.authorRoom}` : ""}</span>
                  </div>
                  <div className="txt">{m.text}</div>
                  <time>{pad(t.getHours())}:{pad(t.getMinutes())}</time>
                </div>
              </div>
            );
          })}
        </div>
        <div className="compose">
          <textarea value={text} maxLength={1000} placeholder="Write to your neighbours…" aria-label="Message"
                    onChange={(e) => setText(e.target.value)}
                    onKeyDown={(e) => { if (e.key === "Enter" && !e.shiftKey) { e.preventDefault(); send(); } }} />
          <button className="btn" onClick={send} disabled={sending || !text.trim()}><Icon name="send" />Send</button>
        </div>
      </div>
    </>
  );
}
