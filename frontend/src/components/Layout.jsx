import { NavLink, Outlet, useNavigate } from "react-router-dom";
import Icon from "./Icon.jsx";
import { useAuth } from "../auth.jsx";
import { useApi } from "../hooks.js";
import { ROLE } from "../constants.js";
import ThemeToggle from "./ThemeToggle.jsx";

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
    ["/tasks", "Assigned Tasks", "list"],
    ["/notifications", "Notifications", "bell"],
    ["/chat", "Dorm Chat", "chat"],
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
  const unread = useApi("/notifications/unread-count", { interval: 20000 });
  const count = unread.data?.count || 0;
  // Unread private messages (students and administrators only; workers have none).
  const chatUnread = useApi(user.role === "WORKER" ? null : "/messages/unread-count", { interval: 8000 });
  const chatCount = chatUnread.data?.count || 0;

  const signOut = () => {
    logout();
    navigate("/login");
  };

  const links = NAV[user.role].map(([to, label, icon]) => (
    <NavLink key={to} to={to} end={to === "/requests"}>
      <Icon name={icon} />
      {label}
      {to === "/notifications" && count > 0 && <span className="count">{count}</span>}
      {to === "/chat" && chatCount > 0 && <span className="count">{chatCount}</span>}
    </NavLink>
  ));

  return (
    <div className="app">
      <aside className="side">
        <div className="logo"><Icon name="wrench" />SDU DormFix</div>
        <div className="ws">{ROLE[user.role].toUpperCase()} WORKSPACE</div>
        <nav aria-label="Main">{links}</nav>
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
          <div className="logo"><Icon name="wrench" />SDU DormFix</div>
          <span style={{ display: "flex", gap: 10, alignItems: "center" }}>
            <ThemeToggle className="linkbtn" />
            <button className="btn sec sm" onClick={signOut}>Sign out</button>
          </span>
        </div>
        <nav aria-label="Main">{links}</nav>
      </header>
      <main>
        <Outlet context={{ refreshUnread: unread.reload }} />
      </main>
    </div>
  );
}
