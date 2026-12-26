import React from 'react';
import { Dropdown, DropdownItem } from 'react-bootstrap';
import { Translate, translate } from 'react-jhipster';
import { useLocation, useNavigate } from 'react-router';
import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';

import { resolvePostLoginTarget, storePostLoginScope, storePostLoginTarget } from 'app/shared/auth/post-login-target';
import { useServiceScope } from 'app/shared/layout/service-scope';
import { useTheme } from 'app/shared/theme/theme';
import { getLoginUrl } from 'app/shared/util/url-utils';

import { NavDropdown } from './menu-components';
import MenuItem from './menu-item';

const themeOptions = [
  { value: 'dark', icon: 'moon', key: 'global.menu.theme.dark' },
  { value: 'light', icon: 'sun', key: 'global.menu.theme.light' },
  { value: 'system', icon: 'circle-half-stroke', key: 'global.menu.theme.system' },
] as const;

export const SettingsMenu = (props: { isAuthenticated?: boolean }) => {
  const { theme, setTheme } = useTheme();
  const navigate = useNavigate();
  const pageLocation = useLocation();
  const { pathname, search } = pageLocation;
  // The effective tab scope, not the scope implied by this route: a gateway-origin tab sitting on
  // `/orders/order` must come back gateway-scoped after login.
  const scope = useServiceScope();

  return (
    <NavDropdown icon="cog" name={translate('global.menu.settings.main')} id="settings-menu" data-cy="settingsMenu">
      <div className="jh-theme-section">
        <span className="jh-theme-label">
          <Translate contentKey="global.menu.theme.main">Theme</Translate>
        </span>
        <div className="jh-theme-segment" role="group" aria-label={translate('global.menu.theme.main')}>
          {themeOptions.map(option => (
            <button
              key={option.value}
              type="button"
              data-cy={`theme-${option.value}`}
              className={theme === option.value ? 'active' : undefined}
              aria-pressed={theme === option.value}
              aria-label={translate(option.key)}
              title={translate(option.key)}
              onClick={() => setTheme(option.value)}
            >
              <FontAwesomeIcon icon={option.icon} />
            </button>
          ))}
        </div>
      </div>
      {props.isAuthenticated && (
        <>
          <Dropdown.Divider />
          <MenuItem
            icon="sign-out-alt"
            to="/logout"
            data-cy="logout"
            // Capture the exact origin route (path and query) before the router moves to `/logout`;
            // Keycloak returns to `/` after the end-session, so this is the only chance to remember
            // both the page and the service scope it implies. The scope is captured alongside the
            // route because the URL alone cannot distinguish a gateway tab on a remote page from a
            // remote-scoped tab on the same page.
            onClick={() => {
              storePostLoginTarget(resolvePostLoginTarget({ pathname, search }));
              storePostLoginScope(scope);
            }}
          >
            <Translate contentKey="global.menu.account.logout">Sign out</Translate>
          </MenuItem>
        </>
      )}
      {!props.isAuthenticated && (
        <>
          <Dropdown.Divider />
          <DropdownItem
            id="login-item"
            as="a"
            data-cy="login"
            onClick={() =>
              navigate(getLoginUrl(), {
                state: { from: pageLocation },
              })
            }
          >
            <FontAwesomeIcon icon="sign-in-alt" /> <Translate contentKey="global.menu.account.login">Sign in</Translate>
          </DropdownItem>
        </>
      )}
    </NavDropdown>
  );
};
