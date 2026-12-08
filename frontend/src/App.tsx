import { BrowserRouter, Route, Routes } from 'react-router'
import { ConfirmPage, HomePage } from './features/account'

export default function App() {
  return (
    <BrowserRouter>
      <Routes>
        <Route path="/" element={<HomePage />} />
        <Route path="/login/confirm" element={<ConfirmPage />} />
      </Routes>
    </BrowserRouter>
  )
}
