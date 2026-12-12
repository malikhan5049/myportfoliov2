import React from 'react';
import { NavItem, NavLink, NavbarBrand, OverlayTrigger, Tooltip } from 'react-bootstrap';
import { Translate } from 'react-jhipster';
import { NavLink as Link } from 'react-router';

import { faHome } from '@fortawesome/free-solid-svg-icons';
import { FontAwesomeIcon } from '@fortawesome/react-fontawesome';

import logo from '/content/images/my-app-store-logo.png';

export const BrandIcon = props => (
  <div {...props} className="brand-icon">
    <img src={logo} alt="" />
  </div>
);

export const Brand = ({ to = '/', titleKey = 'global.service.gateway' }: { to?: string; titleKey?: string }) => (
  <OverlayTrigger
    placement="right"
    overlay={tooltipProps => (
      <Tooltip {...tooltipProps}>
        <Translate contentKey={titleKey}>Gateway</Translate>
      </Tooltip>
    )}
  >
    <NavbarBrand as={Link} to={to} className="brand-logo jh-rail-brand">
      <BrandIcon />
    </NavbarBrand>
  </OverlayTrigger>
);

export const Home = ({ to = '/', end = true }: { to?: string; end?: boolean }) => (
  <NavItem className="jh-rail-item">
    <OverlayTrigger
      placement="right"
      overlay={tooltipProps => (
        <Tooltip {...tooltipProps}>
          <Translate contentKey="global.menu.home">Home</Translate>
        </Tooltip>
      )}
    >
      <NavLink as={Link} to={to} end={end} className="jh-rail-link">
        <FontAwesomeIcon icon={faHome} />
      </NavLink>
    </OverlayTrigger>
  </NavItem>
);
