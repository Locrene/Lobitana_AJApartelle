import { Navigate, Route, Routes } from 'react-router-dom';
import Layout from './components/Layout';
import { DASHBOARD_BY_ROLE, useAuth } from './context/AuthContext';
import ActivityLogPage from './pages/ActivityLogPage';
import BookPage from './pages/BookPage';
import ExpensesPage from './pages/ExpensesPage';
import ForgotPasswordPage from './pages/ForgotPasswordPage';
import LoginPage from './pages/LoginPage';
import MonthlyReportPage from './pages/MonthlyReportPage';
import MyBookingsPage from './pages/MyBookingsPage';
import OwnerDashboard from './pages/OwnerDashboard';
import OwnerRoomsPage from './pages/OwnerRoomsPage';
import ProfilePage from './pages/ProfilePage';
import RegisterPage from './pages/RegisterPage';
import ResetPasswordPage from './pages/ResetPasswordPage';
import RoomStatusPage from './pages/RoomStatusPage';
import RoomTypesPage from './pages/RoomTypesPage';
import RoomsPage from './pages/RoomsPage';
import StaffAccountsPage from './pages/StaffAccountsPage';
import StaffBookingPage from './pages/StaffBookingPage';
import StaffBookingsPage from './pages/StaffBookingsPage';
import StaffDashboard from './pages/StaffDashboard';
import UnauthorizedPage from './pages/UnauthorizedPage';
import WalkInPage from './pages/WalkInPage';
import ProtectedRoute from './routes/ProtectedRoute';
import PublicOnlyRoute from './routes/PublicOnlyRoute';
import { ROLES } from './routes/routeAccess';

// Unknown addresses: signed-in users go to their dashboard; visitors go to the public home.
function Home() {
  const { user, loading } = useAuth();
  if (loading) return <p className="center">Loading...</p>;
  return <Navigate to={user ? DASHBOARD_BY_ROLE[user.role] : '/'} replace />;
}

// "/" is the public home: the room list and availability search (FR-001 to FR-003) for visitors and guests.
// Staff and the owner keep starting on their own dashboard, as before.
function HomePage() {
  const { user, loading } = useAuth();
  if (loading) return <p className="center">Loading...</p>;
  if (user && user.role !== 'GUEST') return <Navigate to={DASHBOARD_BY_ROLE[user.role]} replace />;
  return <RoomsPage />;
}

export default function App() {
  return (
    <Routes>
      <Route element={<PublicOnlyRoute />}>
        <Route path="/login" element={<LoginPage />} />
        <Route path="/register" element={<RegisterPage />} />
      </Route>
      <Route path="/unauthorized" element={<UnauthorizedPage />} />
      {/* Not public-only: an emailed link must also open while someone is signed in. */}
      <Route path="/forgot-password" element={<ForgotPasswordPage />} />
      <Route path="/reset-password" element={<ResetPasswordPage />} />

      {/* Public: anyone can see rooms and availability (FR-001 to FR-003, Appendix F). */}
      <Route element={<Layout />}>
        <Route path="/" element={<HomePage />} />
        {/* The old room-list address still works. */}
        <Route path="/rooms" element={<Navigate to="/" replace />} />
      </Route>

      <Route element={<ProtectedRoute roles={ROLES.ANY} />}>
        <Route element={<Layout />}>
          <Route path="/profile" element={<ProfilePage />} />
        </Route>
      </Route>

      <Route element={<ProtectedRoute roles={ROLES.GUEST} />}>
        <Route element={<Layout />}>
          {/* The guest dashboard and the booking list are one page (opened after sign-in). */}
          <Route path="/guest" element={<MyBookingsPage />} />
          <Route path="/book" element={<BookPage />} />
          <Route path="/guest/bookings" element={<Navigate to="/guest" replace />} />
        </Route>
      </Route>
      {/* Front desk (FR-014 to FR-025); the owner can do every staff task. */}
      <Route element={<ProtectedRoute roles={ROLES.STAFF} />}>
        <Route element={<Layout />}>
          <Route path="/staff" element={<StaffDashboard />} />
          <Route path="/staff/bookings" element={<StaffBookingsPage />} />
          <Route path="/staff/bookings/:id" element={<StaffBookingPage />} />
          <Route path="/staff/walk-in" element={<WalkInPage />} />
          <Route path="/staff/rooms" element={<RoomStatusPage />} />
          <Route path="/staff/expenses" element={<ExpensesPage />} />
        </Route>
      </Route>
      <Route element={<ProtectedRoute roles={ROLES.OWNER} />}>
        <Route element={<Layout />}>
          <Route path="/owner" element={<OwnerDashboard />} />
          <Route path="/owner/staff" element={<StaffAccountsPage />} />
          <Route path="/owner/room-types" element={<RoomTypesPage />} />
          <Route path="/owner/rooms" element={<OwnerRoomsPage />} />
          <Route path="/owner/reports" element={<MonthlyReportPage />} />
          <Route path="/owner/activity" element={<ActivityLogPage />} />
        </Route>
      </Route>

      <Route path="*" element={<Home />} />
    </Routes>
  );
}
