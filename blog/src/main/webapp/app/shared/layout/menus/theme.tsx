import React from 'react';
import { DropdownItem } from 'react-bootstrap';
import { Translate, translate } from 'react-jhipster';

import { useTheme } from 'app/shared/theme/theme';

import { NavDropdown } from './menu-components';

export const ThemeMenu = () => {
  const { theme, setTheme } = useTheme();

  return (
    <NavDropdown icon="circle-half-stroke" name={translate('global.menu.theme.main')}>
      <DropdownItem active={theme === 'light'} onClick={() => setTheme('light')}>
        <Translate contentKey="global.menu.theme.light" />
      </DropdownItem>
      <DropdownItem active={theme === 'dark'} onClick={() => setTheme('dark')}>
        <Translate contentKey="global.menu.theme.dark" />
      </DropdownItem>
      <DropdownItem active={theme === 'system'} onClick={() => setTheme('system')}>
        <Translate contentKey="global.menu.theme.system" />
      </DropdownItem>
    </NavDropdown>
  );
};
