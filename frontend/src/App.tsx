import { BrowserRouter, Route, Routes } from 'react-router'
import { ConfirmPage, HomePage } from './features/account'
import { ProfilePage } from './features/profile'

export default function App() {
  return (
    <BrowserRouter>
      <Routes>
        <Route
          path="/"
          element={
            <HomePage>
              <ProfilePage />
            </HomePage>
          }
        />
        <Route path="/login/confirm" element={<ConfirmPage />} />
      </Routes>
    </BrowserRouter>
  )
}
