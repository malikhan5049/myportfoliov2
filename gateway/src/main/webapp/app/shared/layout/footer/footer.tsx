import './footer.scss';

import React from 'react';
import { Col, Row } from 'react-bootstrap';
import { Translate, translate } from 'react-jhipster';
import { NavLink as Link } from 'react-router';

import { MICROSERVICE_ROUTES } from 'app/shared/layout/menus/active-service';
import { BrandIcon } from 'app/shared/layout/header/header-components';

// Resolved once per page load: the footer never needs to roll over mid-session, and calling
// `new Date()` during render is impure (repo lint rule @eslint-react/purity).
const year = new Date().getFullYear();

const Footer = () => {
  return (
    <footer className="site-footer">
      <Row className="site-footer-main gy-4 align-items-lg-center">
        <Col xs={12} lg={6}>
          <div className="site-footer-brand">
            <Link to="/" className="site-footer-logo" aria-label={translate('gatewayApp.footer.brand.name')}>
              <BrandIcon />
            </Link>
            <div className="site-footer-identity">
              <p className="site-footer-name">{translate('gatewayApp.footer.brand.name')}</p>
              <p className="site-footer-tagline">{translate('gatewayApp.footer.brand.tagline')}</p>
            </div>
          </div>
        </Col>
        <Col xs={12} lg={6}>
          <div className="site-footer-right">
            <nav className="site-footer-nav" aria-label={translate('gatewayApp.footer.nav.label')}>
              <ul className="site-footer-links">
                <li>
                  <Link to="/" end className="site-footer-link">
                    <Translate contentKey="global.menu.home">Home</Translate>
                  </Link>
                </li>
                {MICROSERVICE_ROUTES.map(service => (
                  <li key={service}>
                    <Link to={`/${service}`} className="site-footer-link">
                      <Translate contentKey={`global.service.${service}`}>{service}</Translate>
                    </Link>
                  </li>
                ))}
              </ul>
            </nav>
            <div className="site-footer-legal">
              <span className="site-footer-copyright">{translate('gatewayApp.footer.legal.copyright', { year })}</span>
              <span className="site-footer-rights">{translate('gatewayApp.footer.legal.rights')}</span>
            </div>
          </div>
        </Col>
      </Row>
    </footer>
  );
};

export default Footer;
