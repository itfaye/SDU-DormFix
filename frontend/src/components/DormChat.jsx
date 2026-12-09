import { useEffect, useRef, useState } from "react";
import Icon from "./Icon.jsx";
import { useAuth } from "../auth.jsx";
import { useToast } from "../toast.jsx";
import ClearBar from "./ClearBar.jsx";
import { api } from "../api.js";
import { ROLE, initials, pad } from "../constants.js";

/**
 * The chat of one dormitory block (A-D): residents of the block, workers and the dormitory office.
 * New messages are fetched every 3 seconds with ?afterId=. Renders the inside of a ".card.chat".
 */
export default function DormChat({ block }) {
  const { user } = useAuth();
  const toast = useToast();
  const [messages, setMessages] = useState([]);
  const [text, setText] = useState("");
  const [sending, setSending] = useState(false);
  const lastId = useRef(null);
  const box = useRef(null);
  const stick = useRef(true);
  const isAdmin = user.role === "ADMIN";
  const [manage, setManage] = useState(false);
  const [selected, setSelected] = useState(new Set());
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    setManage(false);
    setSelected(new Set());
    lastId.current = null;
    setMessages([]);
    let alive = true;
    let tick = 0;
    const load = async () => {
      try {
        tick += 1;
        // Now and then reload everything, so messages deleted by an administrator disappear for everyone.
        if (tick % 5 === 0) {
          const full = await api(`/chat?dorm=${block}`);
          if (!alive) return;
          lastId.current = full.length ? full[full.length - 1].id : lastId.current;
          setMessages(full);
          return;
        }
        const path = `/chat?dorm=${block}${lastId.current ? `&afterId=${lastId.current}` : ""}`;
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
  }, [block]);

  useEffect(() => {
    if (stick.current && box.current) box.current.scrollTop = box.current.scrollHeight;
  }, [messages]);

  const onScroll = () => {
    const el = box.current;
    stick.current = el.scrollHeight - el.scrollTop - el.clientHeight < 80;
  };

  const removeOne = async (m) => {
    if (!window.confirm("Delete this message?")) return;
    try {
      await api(`/chat/${m.id}`, { method: "DELETE" });
      setMessages((prev) => prev.filter((x) => x.id !== m.id));
    } catch (e) {
      toast(e.message);
    }
  };

  const clear = async (body) => {
    setBusy(true);
    try {
      const res = await api("/chat/clear", { method: "POST", body: { dorm: block, ...body } });
      toast(`${res.count} deleted`);
      setMessages((prev) => (body.all ? [] : prev.filter((m) => !selected.has(m.id))));
      setSelected(new Set());
    } catch (e) {
      toast(e.message);
    } finally {
      setBusy(false);
    }
  };

  const send = async () => {
    const value = text.trim();
    if (!value || sending) return;
    setSending(true);
    try {
      const m = await api("/chat", { method: "POST", body: { text: value, dorm: block } });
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
      <div className="chat-h">
        <div><h3>Block {block} chat</h3><span className="cs" style={{ margin: 0 }}>{block === "A" || block === "B" ? "Girls' block" : "Boys' block"} · {messages.length} messages</span></div>
        {isAdmin
          ? <button type="button" className="btn sec sm" aria-pressed={manage} onClick={() => { setManage(!manage); setSelected(new Set()); }}>{manage ? "Done" : "Clean up"}</button>
          : <span className="tag">You post as {ROLE[user.role]}</span>}
      </div>
      {isAdmin && manage && (
        <ClearBar selected={selected} busy={busy} where={`the chat of block ${block}`}
                  onSelectedClear={() => setSelected(new Set())}
                  onDeleteSelected={() => clear({ ids: [...selected] })} onDeleteAll={() => clear({ all: true })} />
      )}
      <div className="msgs" ref={box} onScroll={onScroll} aria-live="polite">
        {messages.length === 0 && <div className="empty" style={{ margin: "auto" }}><b>Say hello</b>Write the first message to your neighbours in block {block}.</div>}
        {messages.map((m) => {
          const me = m.authorId === user.id;
          const t = new Date(m.createdAt);
          return (
            <div key={m.id} className={`msg ${me ? "me" : ""}`}>
              {isAdmin && manage && (
                <label className="pick"><input type="checkbox" aria-label={`Select message by ${m.authorName}`} checked={selected.has(m.id)}
                       onChange={() => { const next = new Set(selected); next.has(m.id) ? next.delete(m.id) : next.add(m.id); setSelected(next); }} /></label>
              )}
              <div className="ava">{initials(m.authorName)}</div>
              <div className="bub">
                <div className="h">
                  <b>{me ? "You" : m.authorName}</b>
                  <span>{ROLE[m.authorRole]}{m.authorRoom ? ` · Room ${m.authorRoom}` : ""}</span>
                </div>
                <div className="txt">{m.text}</div>
                <time>{pad(t.getHours())}:{pad(t.getMinutes())}{me && !manage && <button type="button" className="msgdel" onClick={() => removeOne(m)}>Delete</button>}</time>
              </div>
            </div>
          );
        })}
      </div>
      <div className="compose">
        <textarea value={text} maxLength={1000} placeholder={`Write to block ${block}…`} aria-label="Message"
                  onChange={(e) => setText(e.target.value)}
                  onKeyDown={(e) => { if (e.key === "Enter" && !e.shiftKey) { e.preventDefault(); send(); } }} />
        <button className="btn" onClick={send} disabled={sending || !text.trim()}><Icon name="send" />Send</button>
      </div>
    </>
  );
}
