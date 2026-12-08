import { BrowserRouter, NavLink, Outlet, Route, Routes } from 'react-router'
import { ConfirmPage, HomePage } from './features/account'
import { GoalPage } from './features/goal'
import { LearningPage } from './features/learning'
import { fetchPath } from './features/path'
import { fetchProfileSkills, ProfilePage } from './features/profile'

const PAGES = [
  { path: '/', name: 'My skills' },
  { path: '/goal', name: 'Goal' },
  { path: '/learning', name: 'Learning' },
]

export default function App() {
  return (
    <BrowserRouter>
      <Routes>
        <Route
          element={
            <HomePage>
              <nav className="mb-8 flex gap-6 border-b border-san-marino-200">
                {PAGES.map((page) => (
                  <NavLink
                    key={page.path}
                    to={page.path}
                    className={({ isActive }) =>
                      `-mb-px border-b-2 pb-2 font-medium focus-visible:outline-2 focus-visible:outline-san-marino-800 ${isActive ? 'border-primary text-san-marino-950' : 'border-white text-san-marino-800 hover:text-san-marino-950'}`
                    }
                  >
                    {page.name}
                  </NavLink>
                ))}
              </nav>
              <Outlet />
            </HomePage>
          }
        >
          {/* These pages are handed what they read from features that they must not import */}
          <Route path="/" element={<ProfilePage fetchPath={fetchPath} />} />
          <Route path="/goal" element={<GoalPage fetchProfileSkills={fetchProfileSkills} />} />
          <Route path="/learning" element={<LearningPage />} />
        </Route>
        <Route path="/login/confirm" element={<ConfirmPage />} />
      </Routes>
    </BrowserRouter>
  )
}
