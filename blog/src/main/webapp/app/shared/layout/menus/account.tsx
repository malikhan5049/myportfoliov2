import React from 'react';
import { DropdownItem } from 'react-bootstrap';
import { Translate, translate } from 'react-jhipster';
import { useLocation, useNavigate } from 'react-router';

import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';

import { getLoginUrl } from 'app/shared/util/url-utils';

import { NavDropdown } from './menu-components';

const accountMenuItems = () => {
  const navigate = useNavigate();
  const pageLocation = useLocation();

  return (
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
  );
};

export const AccountMenu = () => (
  <NavDropdown icon="user" name={translate('global.menu.account.main')} id="account-menu" data-cy="accountMenu">
    {accountMenuItems()}
  </NavDropdown>
);
