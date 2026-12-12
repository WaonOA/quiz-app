import { Suspense, useEffect } from 'react'
import { Outlet, useLocation, useNavigationType } from 'react-router'
import { PageStatus } from '../components/QueryStatus'
import { Navbar } from './Navbar'

/** Navbar + page. Pages render their own <main className="container ...">. */
export function Layout() {
  const { pathname } = useLocation()
  const type = useNavigationType()
  // A new page starts at its top; "back" keeps the place the browser remembers.
  useEffect(() => {
    if (type !== 'POP') window.scrollTo?.(0, 0)
  }, [pathname, type])
  return (
    <>
      <Navbar />
      <Suspense fallback={<PageStatus />}>
        <Outlet />
      </Suspense>
    </>
  )
}
