import React from 'react';
import { translate } from 'react-jhipster';
import { Link } from 'react-router';

/** Localized entry points into the apps that live behind the gateway (R6/R7: in-app links stay route-relative). */
const LINKS: { key: string; to: string }[] = [
  { key: 'landing.widget.gettingStarted.blog', to: '/blog' },
  { key: 'landing.widget.gettingStarted.store', to: '/store' },
  { key: 'landing.widget.gettingStarted.admin', to: '/admin' },
];

export default function GettingStartedWidget() {
  return (
    <ul className="landing-widget-list">
      {LINKS.map(link => (
        <li className="landing-widget-list-item" key={link.to}>
          <Link className="landing-widget-link" to={link.to}>
            {translate(link.key)}
          </Link>
        </li>
      ))}
    </ul>
  );
}
