import React, { useId, useState } from 'react';
import { translate } from 'react-jhipster';

/** User-entered links, persisted locally (phase 1 — no server-side preference endpoint yet). */
export const QUICK_LINKS_STORAGE_KEY = 'portfolio-widget-quick-links';

type QuickLink = { title: string; url: string };

const isRecord = (value: unknown): value is Record<string, unknown> => typeof value === 'object' && value !== null;

const readQuickLinks = (): QuickLink[] => {
  try {
    const raw = window.localStorage.getItem(QUICK_LINKS_STORAGE_KEY);
    if (!raw) {
      return [];
    }
    const parsed: unknown = JSON.parse(raw);
    const links = isRecord(parsed) && Array.isArray(parsed.links) ? parsed.links : [];
    return links.flatMap(link => {
      if (!isRecord(link) || typeof link.url !== 'string') {
        return [];
      }
      const title = typeof link.title === 'string' && link.title.trim() ? link.title.trim() : link.url;
      return [{ title, url: link.url }];
    });
  } catch {
    return [];
  }
};

const persistQuickLinks = (links: QuickLink[]): void => {
  try {
    window.localStorage.setItem(QUICK_LINKS_STORAGE_KEY, JSON.stringify({ version: 1, links }));
  } catch {
    // Storage can be unavailable; the session still shows the links the user just added.
  }
};

/** Absolute http(s) URLs only: these links leave the gateway, so they must never be route-relative. */
const isAbsoluteUrl = (value: string): boolean => {
  try {
    const url = new URL(value);
    return url.protocol === 'http:' || url.protocol === 'https:';
  } catch {
    return false;
  }
};

export default function QuickLinksWidget() {
  const [links, setLinks] = useState<QuickLink[]>(readQuickLinks);
  const [title, setTitle] = useState('');
  const [url, setUrl] = useState('');
  const [invalid, setInvalid] = useState(false);
  const titleId = useId();
  const urlId = useId();

  const add = (event: React.FormEvent) => {
    event.preventDefault();
    const trimmed = url.trim();
    if (!isAbsoluteUrl(trimmed)) {
      setInvalid(true);
      return;
    }
    const next = [...links, { title: title.trim() || trimmed, url: trimmed }];
    setLinks(next);
    persistQuickLinks(next);
    setTitle('');
    setUrl('');
    setInvalid(false);
  };

  return (
    <div className="landing-widget-quick-links">
      {links.length === 0 ? (
        <p className="landing-widget-empty">{translate('landing.widget.quickLinks.empty')}</p>
      ) : (
        <ul className="landing-widget-list">
          {links.map(link => (
            <li className="landing-widget-list-item" key={link.url}>
              <a className="landing-widget-link" href={link.url} target="_blank" rel="noopener noreferrer">
                {link.title}
              </a>
            </li>
          ))}
        </ul>
      )}

      <form className="landing-widget-quick-links-form" onSubmit={add}>
        <label className="visually-hidden" htmlFor={titleId}>
          {translate('landing.widget.quickLinks.titlePlaceholder')}
        </label>
        <input
          id={titleId}
          className="form-control form-control-sm"
          value={title}
          placeholder={translate('landing.widget.quickLinks.titlePlaceholder')}
          onChange={event => setTitle(event.target.value)}
          data-cy="quickLinkTitle"
        />
        <label className="visually-hidden" htmlFor={urlId}>
          {translate('landing.widget.quickLinks.urlPlaceholder')}
        </label>
        <input
          id={urlId}
          className="form-control form-control-sm"
          value={url}
          placeholder={translate('landing.widget.quickLinks.urlPlaceholder')}
          onChange={event => setUrl(event.target.value)}
          data-cy="quickLinkUrl"
        />
        <button type="submit" className="btn btn-sm btn-outline-secondary" data-cy="quickLinkAdd">
          {translate('landing.widget.quickLinks.add')}
        </button>
        {invalid ? (
          <p className="landing-widget-error" role="alert">
            {translate('landing.widget.quickLinks.invalid')}
          </p>
        ) : null}
      </form>
    </div>
  );
}
