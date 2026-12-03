import {
  BrowserRouter,
  Routes,
  Route,
  Outlet,
} from 'react-router-dom'

import { AuthProvider } from './context/AuthContext'
import Layout from './components/Layout'

import Dashboard from './pages/Dashboard'
import Matches from './pages/Matches'
import Predictions from './pages/Predictions'
import Leaderboard from './pages/Leaderboard'
import Login from './pages/Login'
import AdminMatches from './pages/AdminMatches'
import Register from './pages/Register'

import ForgotPassword from './pages/ForgotPassword'
import ResetPassword from './pages/ResetPassword'
import VerifyEmail from './pages/VerifyEmail'
import Account from './pages/Account'
import Statistics from './pages/Statistics'
import Groups from './pages/Groups'

function AuthenticatedApplication() {
  return (
    <AuthProvider>
      <Outlet />
    </AuthProvider>
  )
}

function App() {
  return (
    <BrowserRouter>
      <Routes>

        <Route
          path="/forgot-password"
          element={<ForgotPassword />}
        />

        <Route
          path="/reset-password"
          element={<ResetPassword />}
        />

        <Route
          path="/verify-email"
          element={<VerifyEmail />}
        />

        <Route element={<AuthenticatedApplication />}>

          <Route path="/login" element={<Login />} />
          <Route path="/register" element={<Register />} />

          <Route element={<Layout />}>
            <Route path="/" element={<Dashboard />} />
            <Route path="/matches" element={<Matches />} />
            <Route path="/predictions" element={<Predictions />} />
            <Route path="/leaderboard" element={<Leaderboard />} />
            <Route path="/admin/matches" element={<AdminMatches />} />
            <Route path="/groups" element={<Groups />} />
            <Route path="/groups/:id" element={<Groups />} />
            <Route path="/statistics" element={<Statistics />} />
            <Route path="/account" element={<Account />} />
          </Route>

        </Route>

      </Routes>
    </BrowserRouter>
  )
}

export default App
