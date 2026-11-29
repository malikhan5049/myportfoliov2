import React from 'react';
import { Card } from 'react-bootstrap';
import { useLocation } from 'react-router';

const normalizePath = (pathname: string) => (pathname.length > 1 ? pathname.replace(/\/+$/, '') || '/' : pathname);

/**
 * Wraps the routed view. The landing catalog owns the full width of the view container,
 * every other page keeps the generated `jh-card` panel.
 */
export function AppShell({ children }: React.PropsWithChildren) {
  const { pathname } = useLocation();

  if (normalizePath(pathname) === '/') {
    return <div className="landing-root">{children}</div>;
  }

  return <Card className="jh-card">{children}</Card>;
}

export default AppShell;
