import { useState } from "react";
import Icon from "./Icon.jsx";
import { useApi } from "../hooks.js";
import { fmtTime } from "../constants.js";

/** The latest campus notice (maintenance, outages, news), shown at the very top so nobody misses it. */
export default function NoticeBanner() {
  const { data } = useApi("/notices");
  const [gone, setGone] = useState(() => localStorage.getItem("dormfix_notice_seen"));
  const notice = data?.[0];
  if (!notice || String(notice.id) === gone) return null;
  const hide = () => { localStorage.setItem("dormfix_notice_seen", String(notice.id)); setGone(String(notice.id)); };
  return (
    <section className="notice" role="status" aria-label="Campus notice">
      <Icon name="bell" size={20} />
      <div className="notice-body">
        <span className="notice-tag">Campus notice · {fmtTime(notice.createdAt)}</span>
        <b>{notice.title}</b>
        {notice.body && <p>{notice.body}</p>}
      </div>
      <button type="button" className="btn sec sm" onClick={hide}>Got it</button>
    </section>
  );
}
