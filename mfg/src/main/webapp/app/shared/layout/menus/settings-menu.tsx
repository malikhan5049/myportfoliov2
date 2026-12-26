import React from 'react';
import { Dropdown, DropdownItem } from 'react-bootstrap';
import { Translate, translate } from 'react-jhipster';
import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';
import { useLocation, useNavigate } from 'react-router';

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
          <MenuItem icon="sign-out-alt" to="/logout" data-cy="logout">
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
