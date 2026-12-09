import { useEffect, useRef, useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import DormChat from "../components/DormChat.jsx";
import RequestPicker from "../components/RequestPicker.jsx";
import StudentPicker from "../components/StudentPicker.jsx";
import ClearBar from "../components/ClearBar.jsx";
import { useToast } from "../toast.jsx";
import Icon from "../components/Icon.jsx";
import { Chips, ErrorBox, PageHead } from "../components/ui.jsx";
import { useAuth } from "../auth.jsx";
import { useApi } from "../hooks.js";
import { api } from "../api.js";
import { ROLE, initials, pad } from "../constants.js";

const BLOCKS = ["A", "B", "C", "D"];
const blockKey = (b) => `block:${b}`; // the key of a block chat in the list
const isBlock = (key) => typeof key === "string" && key.startsWith("block:");
const OFFICE = "office"; // the key of a student's own conversation with the dormitory office

const sameDay = (a, b) => a.toDateString() === b.toDateString();
const hhmm = (iso) => { const d = new Date(iso); return `${pad(d.getHours())}:${pad(d.getMinutes())}`; };
const dayLabel = (d) => d.toLocaleDateString("en-GB", { day: "2-digit", month: "short", year: "numeric" });
/** "10:18" for today, "07 Oct" for older messages. */
const listTime = (iso) => {
  if (!iso) return "";
  const d = new Date(iso);
  return sameDay(d, new Date()) ? hhmm(iso) : d.toLocaleDateString("en-GB", { day: "2-digit", month: "short" });
};

function useWide() {
  const q = "(min-width: 821px)";
  const [wide, setWide] = useState(() => window.matchMedia(q).matches);
  useEffect(() => {
    const m = window.matchMedia(q);
    const on = () => setWide(m.matches);
    m.addEventListener("change", on);
    return () => m.removeEventListener("change", on);
  }, []);
  return wide;
}

/** One private conversation between a student and the dormitory office. */
function DirectThread({ studentId, onBack, onChanged }) {
  const { user } = useAuth();
  const isAdmin = user.role === "ADMIN";
  const path = studentId ? `/messages/thread?studentId=${studentId}` : "/messages/thread";
  const thread = useApi(path, { interval: 3000 });
  const requests = useApi("/requests");
  const toast = useToast();
  const [manage, setManage] = useState(false);
  const [selected, setSelected] = useState(new Set());
  const [cleaning, setCleaning] = useState(false);
  const [text, setText] = useState("");
  const [requestId, setRequestId] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const box = useRef(null);
  const stick = useRef(true);

  const data = thread.data;
  const msgs = data?.messages || [];
  const owner = studentId ?? user.id;
  const myRequests = (requests.data || []).filter((r) => r.reporterId === owner);
  const title = isAdmin ? data?.studentName || "Student" : "Dormitory office";
  const sub = isAdmin
    ? `Student${data?.dorm ? ` · Dorm ${data.dorm} · Room ${data.room}` : ""}`
    : "Dormitory administration";
  const closed = data && data.active === false;
  const lastMine = [...msgs].reverse().find((m) => m.senderRole === user.role);

  useEffect(() => {
    if (stick.current && box.current) box.current.scrollTop = box.current.scrollHeight;
  }, [msgs.length]);

  const onScroll = () => {
    const el = box.current;
    stick.current = el.scrollHeight - el.scrollTop - el.clientHeight < 80;
  };

  const send = async () => {
    const value = text.trim();
    if (!value || busy || closed) return;
    setBusy(true);
    setError("");
    try {
      await api("/messages", {
        method: "POST",
        body: { studentId: studentId ?? null, text: value, requestId: requestId ? Number(requestId) : null },
      });
      setText("");
      setRequestId("");
      stick.current = true;
      await thread.reload();
      onChanged();
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  };

  const clear = async (body) => {
    setCleaning(true);
    try {
      const res = await api("/messages/delete", { method: "POST", body: { studentId, ...body } });
      toast(`${res.count} deleted`);
      setSelected(new Set());
      thread.reload();
      onChanged?.();
    } catch (e) {
      toast(e.message);
    } finally {
      setCleaning(false);
    }
  };

  let prevDay = null;
  return (
    <>
      <div className="chat-h">
        <div className="dm-who">
          <button type="button" className="msgr-back btn ghost sm" onClick={onBack} aria-label="Back to conversations">
            <Icon name="back" />
          </button>
          <div className="ava">{initials(title)}</div>
          <div><b>{title}</b><small>{sub}</small></div>
        </div>
        {isAdmin && data && (
          <span style={{ display: "flex", gap: 6 }}>
            <button type="button" className="btn sec sm" aria-pressed={manage} onClick={() => { setManage(!manage); setSelected(new Set()); }}>
              {manage ? "Done" : "Clean up"}
            </button>
            <Link className="btn ghost sm" to={`/requests?q=${encodeURIComponent(data.studentName)}`}>View requests →</Link>
          </span>
        )}
      </div>
      {isAdmin && manage && (
        <ClearBar selected={selected} busy={cleaning} where={`the conversation with ${title}`}
                  onSelectedClear={() => setSelected(new Set())}
                  onDeleteSelected={() => clear({ ids: [...selected] })} onDeleteAll={() => clear({ all: true })} />
      )}
      <div className="msgs" ref={box} onScroll={onScroll} aria-live="polite">
        <ErrorBox error={thread.error} />
        {thread.loading && !data && <div className="loading">Loading…</div>}
        {data && msgs.length === 0 && (
          <div className="empty" style={{ margin: "auto" }}>
            <b>{isAdmin ? "No messages yet" : "Write to the dormitory office"}</b>
            {isAdmin ? "Start the conversation below." : "Ask about a repair or anything in the dormitory. You can link a request below."}
          </div>
        )}
        {msgs.map((m) => {
          const me = m.senderId === user.id;
          const d = new Date(m.createdAt);
          const showDay = !prevDay || !sameDay(prevDay, d);
          prevDay = d;
          return (
            <div key={m.id} style={{ display: "contents" }}>
              {showDay && <div className="dsep">{dayLabel(d)}</div>}
              <div className={`msg ${me ? "me" : ""}`}>
                {isAdmin && manage && (
                  <label className="pick"><input type="checkbox" aria-label={`Select message by ${m.senderName}`} checked={selected.has(m.id)}
                         onChange={() => { const next = new Set(selected); next.has(m.id) ? next.delete(m.id) : next.add(m.id); setSelected(next); }} /></label>
                )}
                <div className="ava">{initials(m.senderName)}</div>
                <div className="bub">
                  <div className="h"><b>{me ? "You" : m.senderName}</b><span>{ROLE[m.senderRole]}</span></div>
                  {m.requestId && (
                    <Link className="mchip" to={`/requests/${m.requestId}`}>{m.requestNumber} · {m.requestTitle}</Link>
                  )}
                  <div className="txt">{m.text}</div>
                  <time>{hhmm(m.createdAt)}</time>
                </div>
              </div>
              {lastMine && lastMine.id === m.id && (
                <div className="rc">{m.readAt ? `Read · ${hhmm(m.readAt)}` : "Sent"}</div>
              )}
            </div>
          );
        })}
      </div>
      <div className="dm-compose">
        <ErrorBox error={error} />
        {closed ? (
          <p className="cs" style={{ margin: 0 }}>This student's account is deactivated, so messages can't be sent.</p>
        ) : (
          <>
            <div className="dm-row">
              <textarea value={text} maxLength={1000} aria-label="Message" placeholder={`Message ${title}`}
                        onChange={(e) => setText(e.target.value)}
                        onKeyDown={(e) => { if (e.key === "Enter" && !e.shiftKey) { e.preventDefault(); send(); } }} />
              <button className="btn" onClick={send} disabled={busy || !text.trim()}><Icon name="send" />Send</button>
            </div>
            <div className="dm-opts">
              <RequestPicker requests={myRequests} value={requestId} onChange={setRequestId} />
              <span>Enter to send · Shift + Enter for a new line</span>
            </div>
          </>
        )}
      </div>
    </>
  );
}

/** Students and administrators: a list of conversations next to the open one. */
function Messenger() {
  const { user } = useAuth();
  const isAdmin = user.role === "ADMIN";
  const wide = useWide();
  const [params, setParams] = useSearchParams();
  const conversations = useApi("/messages/conversations", { interval: 5000 });
  const students = useApi(isAdmin ? "/admin/students" : null);
  const [q, setQ] = useState("");
  const [filter, setFilter] = useState("all");

  const rows = (conversations.data || []).map((c) => ({
    key: isAdmin ? String(c.studentId) : OFFICE,
    name: isAdmin ? c.studentName : "Dormitory office",
    sub: isAdmin ? (c.dorm ? `Student · Dorm ${c.dorm} / ${c.room}` : "Student · room not set") : "Dormitory administration",
    preview: c.lastText
      ? `${c.lastSenderRole === user.role ? "You: " : ""}${c.lastText}`
      : isAdmin ? "No messages yet" : "Ask about a repair or anything in the dormitory",
    time: listTime(c.lastAt),
    unread: c.unread,
    off: c.active === false,
  }));
  // Students have the chat of their own block; staff can open any of the four.
  const blocks = (isAdmin ? BLOCKS : [user.dorm].filter(Boolean)).map((b) => ({
    key: blockKey(b), name: `Block ${b}`, sub: b === "A" || b === "B" ? "Girls' block" : "Boys' block",
  }));

  const totalUnread = rows.reduce((n, r) => n + r.unread, 0);
  const needle = q.trim().toLowerCase();
  const shown = rows.filter((r) =>
    (filter === "all" || r.unread > 0) && (!needle || `${r.name} ${r.preview}`.toLowerCase().includes(needle)));

  // On a wide screen something is always open; on a phone the list comes first.
  const picked = params.get("c");
  const selected = picked ?? (wide ? (isAdmin ? (rows[0]?.key ?? blockKey("A")) : OFFICE) : null);
  const open = (key) => setParams(key ? { c: key } : {}, { replace: false });
  const refresh = () => conversations.reload();

  // Admins can also start a conversation with a student who has not written yet.
  const known = new Set(rows.map((r) => r.key));
  const newcomers = (students.data || []).filter((s) => s.active && !known.has(String(s.id)));

  let main;
  if (isBlock(selected)) {
    main = <DormChat block={selected.slice(6)} />;
  } else if (selected) {
    main = <DirectThread key={selected} studentId={isAdmin ? Number(selected) : null} onBack={() => open(null)} onChanged={refresh} />;
  } else {
    main = <div className="empty" style={{ margin: "auto" }}><b>Choose a conversation</b>Pick one from the list.</div>;
  }

  return (
    <>
      <PageHead title="Chat"
                sub={isAdmin ? "Answer residents privately and keep an eye on the chat of every block." : `Talk to the dormitory office, or to your neighbours in block ${user.dorm || ""}.`} />
      <div className="msgr" data-view={selected && !wide ? "chat" : "list"}>
        <section className="card msgr-list" aria-label="Conversations">
          <div className="msgr-top">
            <h3>Chats</h3>
            <span className="cs" style={{ margin: 0 }}>{totalUnread} unread</span>
          </div>
          <div className="msgr-group">{isAdmin ? "Block chats (everyone in the block)" : "Your block"}</div>
          <div className={isAdmin ? "blocks" : ""}>
            {blocks.map((r) => (
              <button key={r.key} type="button" className="conv" aria-current={selected === r.key} onClick={() => open(r.key)}>
                <div className="t"><span>{r.name}</span></div>
                <div className="s">{r.sub}{!isAdmin && " · all residents of the block"}</div>
              </button>
            ))}
            {blocks.length === 0 && <p className="cs">Set your dorm in the profile to join your block chat.</p>}
          </div>
          <div className="msgr-group">{isAdmin ? "Private messages with students" : "Private message to the office"}</div>
          <input className="search" style={{ margin: 0 }} placeholder="Search conversations" value={q}
                 onChange={(e) => setQ(e.target.value)} aria-label="Search conversations" />
          <Chips options={{ all: `All (${rows.length})`, unread: `Unread (${totalUnread})` }} value={filter} onChange={setFilter} />
          <ErrorBox error={conversations.error} />
          <div className="msgr-items">
            {shown.map((r) => (
              <button key={r.key} type="button" className="conv" aria-current={selected === r.key} onClick={() => open(r.key)}>
                <div className="t"><span>{r.name}{r.off && <span className="pill off" style={{ marginLeft: 6 }}>Deactivated</span>}</span><time>{r.time}</time></div>
                <div className="s">{r.sub}</div>
                <div className="p">{r.preview}</div>
                {r.unread > 0 && <span className="dot" aria-label={`${r.unread} unread`} />}
              </button>
            ))}
            {shown.length === 0 && <p className="cs">No conversations match.</p>}
          </div>
          {isAdmin && newcomers.length > 0 && <StudentPicker students={newcomers} onPick={open} />}
          <p className="cs" style={{ margin: 0 }}>
            {isAdmin ? "Every administrator sees the same inbox." : "Private messages: only you and the dormitory office see them."}
          </p>
        </section>
        <section className="card chat msgr-main" aria-label="Conversation">
          {isBlock(selected) && (
            <button type="button" className="msgr-back btn ghost sm" style={{ margin: "8px 0 0 8px", alignSelf: "flex-start" }}
                    onClick={() => open(null)}><Icon name="back" />Conversations</button>
          )}
          {main}
        </section>
      </div>
    </>
  );
}

function StaffBlockChat() {
  const [block, setBlock] = useState("A");
  return (
    <>
      <PageHead title="Block Chats" sub="One chat for each dormitory block: its residents, the workers and the dormitory office." />
      <div className="card chat">
        <div className="blockbar">
          <Chips options={Object.fromEntries(BLOCKS.map((b) => [b, `Block ${b}`]))} value={block} onChange={setBlock} />
        </div>
        <DormChat block={block} />
      </div>
    </>
  );
}

export default function Chat() {
  const { user } = useAuth();
  // Workers have no private chat; they use the block chats.
  if (user.role === "WORKER") return <StaffBlockChat />;
  return <Messenger />;
}
