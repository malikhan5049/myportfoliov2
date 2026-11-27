import React from 'react';
import { Translate, translate } from 'react-jhipster';
import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';

import { useTheme } from 'app/shared/theme/theme';

import { NavDropdown } from './menu-components';

const themeOptions = [
  { value: 'dark', icon: 'moon', key: 'global.menu.theme.dark' },
  { value: 'light', icon: 'sun', key: 'global.menu.theme.light' },
  { value: 'system', icon: 'circle-half-stroke', key: 'global.menu.theme.system' },
] as const;

export const SettingsMenu = (props: { isAuthenticated?: boolean }) => {
  const { theme, setTheme } = useTheme();

  // `isAuthenticated` is consumed by the logout item added in Task 2; the prop stays in the contract meanwhile.
  void props;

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
              onClick={() => setTheme(option.value)}
            >
              <FontAwesomeIcon icon={option.icon} />
            </button>
          ))}
        </div>
      </div>
    </NavDropdown>
  );
};
