import { useEffect } from "react";
import { Link, NavLink, Outlet, useLocation, useNavigate } from "react-router-dom";
import Icon from "./Icon.jsx";
import { useAuth } from "../auth.jsx";
import { useApi } from "../hooks.js";
import { ROLE } from "../constants.js";
import ThemeToggle from "./ThemeToggle.jsx";
import Welcome from "./Welcome.jsx";
import NoticeBanner from "./NoticeBanner.jsx";
import { SECTIONS } from "../guide.js";

const NAV = {
  STUDENT: [
    ["/dashboard", "Dashboard", "home"],
    ["/requests/new", "Create Request", "plus"],
    ["/requests", "My Requests", "list"],
    ["/notifications", "Notifications", "bell"],
    ["/chat", "Chat", "chat"],
    ["/profile", "Profile", "user"],
  ],
  WORKER: [
    ["/dashboard", "Dashboard", "home"],
    ["/schedule", "My Schedule", "cal"],
    ["/tasks", "Assigned Tasks", "list"],
    ["/notifications", "Notifications", "bell"],
    ["/chat", "Block Chats", "chat"],
    ["/profile", "Profile", "user"],
  ],
  ADMIN: [
    ["/dashboard", "Dashboard", "home"],
    ["/requests", "All Requests", "list"],
    ["/incidents", "Incidents", "layers"],
    ["/workers", "Workers & Schedule", "wrench"],
    ["/students", "Students", "users"],
    ["/statistics", "Statistics", "chart"],
    ["/moderation", "Chat moderation", "shield"],
    ["/notifications", "Notifications", "bell"],
    ["/chat", "Chat", "chat"],
  ],
};

export default function Layout() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const { pathname } = useLocation();
  const unread = useApi("/notifications/unread-count", { interval: 20000 });
  const count = unread.data?.count || 0;
  // Unread private messages (students and administrators only; workers have none).
  const chatUnread = useApi(user.role === "WORKER" ? null : "/messages/unread-count", { interval: 8000 });
  const chatCount = chatUnread.data?.count || 0;

  // The browser tab names the page, so several open tabs are easy to tell apart.
  useEffect(() => {
    const hit = [...NAV[user.role], ["/help", "How it works"]].filter(([to]) => pathname === to || pathname.startsWith(to + "/"))
      .sort((x, y) => y[0].length - x[0].length)[0];
    document.title = hit ? `${hit[1]} · SDU DormFix` : "SDU DormFix";
  }, [pathname, user.role]);

  const signOut = () => {
    logout();
    navigate("/login");
  };

  const links = NAV[user.role].map(([to, label, icon]) => (
    <NavLink key={to} to={to} end={to === "/requests"} title={SECTIONS[user.role].find(([p]) => p === to)?.[2]}>
      <Icon name={icon} />
      {label}
      {to === "/notifications" && count > 0 && <span className="count">{count}</span>}
      {to === "/chat" && chatCount > 0 && <span className="count">{chatCount}</span>}
    </NavLink>
  ));

  const helpLink = (
    <NavLink to="/help" title="What every section is for and how to use the main functions.">
      <Icon name="spark" />How it works
    </NavLink>
  );

  return (
    <div className="app">
      <aside className="side">
        <Link to="/" className="logo" aria-label="SDU DormFix home"><Icon name="wrench" />SDU DormFix</Link>
        <div className="ws">{ROLE[user.role].toUpperCase()} WORKSPACE</div>
        <nav aria-label="Main">{links}{helpLink}</nav>
        <div className="help">Help & support<br />Campus security:<br />+7 727 307 9565</div>
        <div className="me">
          <b>{user.fullName}</b>
          {user.role === "STUDENT" && <>Dorm {user.dorm} · Room {user.room}<br /></>}
          {user.role === "WORKER" && <>{user.specialty}<br /></>}
          <ThemeToggle className="linkbtn" /><br />
          <button onClick={signOut}>Sign out</button>
        </div>
      </aside>
      <header className="mtop">
        <div className="bar">
          <Link to="/" className="logo" aria-label="SDU DormFix home"><Icon name="wrench" />SDU DormFix</Link>
          <span style={{ display: "flex", gap: 10, alignItems: "center" }}>
            <ThemeToggle className="linkbtn" />
            <button className="btn sec sm" onClick={signOut}>Sign out</button>
          </span>
        </div>
        <nav aria-label="Main">{links}{helpLink}</nav>
      </header>
      <main>
        {pathname === "/dashboard" && user.role !== "ADMIN" && <NoticeBanner />}
        {pathname === "/dashboard" && <Welcome />}
        <Outlet context={{ refreshUnread: unread.reload }} />
      </main>
    </div>
  );
}
