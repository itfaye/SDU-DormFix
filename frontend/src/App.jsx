import { Navigate, Route, Routes } from "react-router-dom";
import { useAuth } from "./auth.jsx";
import Layout from "./components/Layout.jsx";
import { Loading } from "./components/ui.jsx";
import Login from "./pages/Login.jsx";
import ResetPassword from "./pages/ResetPassword.jsx";
import VerifyEmail from "./pages/VerifyEmail.jsx";
import RequestDetails from "./pages/RequestDetails.jsx";
import Notifications from "./pages/Notifications.jsx";
import Chat from "./pages/Chat.jsx";
import Profile from "./pages/Profile.jsx";
import StudentDashboard from "./pages/student/StudentDashboard.jsx";
import CreateRequest from "./pages/student/CreateRequest.jsx";
import MyRequests from "./pages/student/MyRequests.jsx";
import WorkerDashboard from "./pages/worker/WorkerDashboard.jsx";
import Tasks from "./pages/worker/Tasks.jsx";
import Schedule from "./pages/worker/Schedule.jsx";
import AdminDashboard from "./pages/admin/AdminDashboard.jsx";
import AllRequests from "./pages/admin/AllRequests.jsx";
import Incidents from "./pages/admin/Incidents.jsx";
import NewIncident from "./pages/admin/NewIncident.jsx";
import Workers from "./pages/admin/Workers.jsx";
import Students from "./pages/admin/Students.jsx";
import Help from "./pages/Help.jsx";
import Statistics from "./pages/admin/Statistics.jsx";
import Moderation from "./pages/admin/Moderation.jsx";

function RequireAuth({ children, roles }) {
  const { user, ready } = useAuth();
  if (!ready) return <Loading />;
  if (!user) return <Navigate to="/login" replace />;
  if (roles && !roles.includes(user.role)) return <Navigate to="/dashboard" replace />;
  return children;
}

function ByRole({ student, worker, admin }) {
  const { user } = useAuth();
  return { STUDENT: student, WORKER: worker, ADMIN: admin }[user.role] ?? <Navigate to="/dashboard" replace />;
}

export default function App() {
  const { user, ready } = useAuth();
  if (!ready) return <Loading />;

  return (
    <Routes>
      <Route path="/login" element={user ? <Navigate to="/dashboard" replace /> : <Login />} />
      <Route path="/reset-password" element={<ResetPassword />} />
      <Route path="/verify-email" element={<VerifyEmail />} />
      <Route element={<RequireAuth><Layout /></RequireAuth>}>
        <Route path="/dashboard" element={<ByRole student={<StudentDashboard />} worker={<WorkerDashboard />} admin={<AdminDashboard />} />} />
        <Route path="/requests" element={<ByRole student={<MyRequests />} admin={<AllRequests />} worker={<Navigate to="/tasks" replace />} />} />
        <Route path="/requests/new" element={<RequireAuth roles={["STUDENT"]}><CreateRequest /></RequireAuth>} />
        <Route path="/requests/:id" element={<RequestDetails />} />
        <Route path="/tasks" element={<RequireAuth roles={["WORKER"]}><Tasks /></RequireAuth>} />
        <Route path="/incidents" element={<RequireAuth roles={["ADMIN"]}><Incidents /></RequireAuth>} />
        <Route path="/incidents/new" element={<RequireAuth roles={["ADMIN"]}><NewIncident /></RequireAuth>} />
        <Route path="/schedule" element={<RequireAuth roles={["WORKER"]}><Schedule /></RequireAuth>} />
        <Route path="/workers" element={<RequireAuth roles={["ADMIN"]}><Workers /></RequireAuth>} />
        <Route path="/students" element={<RequireAuth roles={["ADMIN"]}><Students /></RequireAuth>} />
        <Route path="/statistics" element={<RequireAuth roles={["ADMIN"]}><Statistics /></RequireAuth>} />
        <Route path="/moderation" element={<RequireAuth roles={["ADMIN"]}><Moderation /></RequireAuth>} />
        <Route path="/notifications" element={<Notifications />} />
        <Route path="/chat" element={<Chat />} />
        <Route path="/help" element={<Help />} />
        <Route path="/profile" element={<Profile />} />
      </Route>
      <Route path="*" element={<Navigate to={user ? "/dashboard" : "/login"} replace />} />
    </Routes>
  );
}