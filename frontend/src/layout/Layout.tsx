import { Outlet } from 'react-router'
import { Navbar } from './Navbar'

/** Navbar + page. Pages render their own <main className="container ...">. */
export function Layout() {
  return (
    <>
      <Navbar />
      <Outlet />
    </>
  )
}
