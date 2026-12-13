import './home.scss';

import React, { useEffect } from 'react';
import { Badge } from 'react-bootstrap';
import { Translate } from 'react-jhipster';
import { useLocation, useNavigate } from 'react-router';

import { useAppSelector } from 'app/config/store';
import { REDIRECT_URL, getLoginUrl } from 'app/shared/util/url-utils';

const Hero = ({ login }: { login?: string }) => (
  <header className="mb-4">
    <span className="hero mb-4" />
    <h1 className="display-5 fw-bold">
      <Translate contentKey="home.landing.title">Reactive Finance Companion</Translate>
    </h1>
    <p className="lead mb-2">
      <Translate contentKey="home.landing.subtitle">Offers, merchants and savings from the mfg service</Translate>
    </p>
    <p className="text-body-secondary mb-3">
      <Translate contentKey="home.landing.intro">Explore the offers, card products and commitments this service curates.</Translate>
    </p>
    {login ? (
      <p className="mb-0">
        <Badge bg="success" className="fw-normal">
          <Translate contentKey="home.logged.message" interpolate={{ username: login }} />
        </Badge>
      </p>
    ) : null}
  </header>
);

export const Home = () => {
  const account = useAppSelector(state => state.authentication.account);
  const isAuthenticated = useAppSelector(state => state.authentication.isAuthenticated);
  const pageLocation = useLocation();
  const navigate = useNavigate();

  useEffect(() => {
    const redirectURL = localStorage.getItem(REDIRECT_URL);
    if (redirectURL) {
      localStorage.removeItem(REDIRECT_URL);
      // Avoid a redundant full page reload when the stored target is the page we are
      // already on (e.g. login was initiated from the home page itself).
      if (redirectURL !== `${location.pathname}${location.search}`) {
        location.href = `${location.origin}${redirectURL}`;
      }
    }
  }, [pageLocation]);

  return (
    <div className="mfg-home">
      <Hero login={isAuthenticated ? account?.login : undefined} />
      {!isAuthenticated ? (
        <p className="text-body-secondary">
          <Translate contentKey="home.login.prompt">Sign in to explore your cards, offers and savings.</Translate>
        </p>
      ) : null}
      {!isAuthenticated ? (
        <button
          type="button"
          className="btn btn-primary"
          onClick={() =>
            navigate(getLoginUrl(), {
              state: { from: pageLocation },
            })
          }
        >
          <Translate contentKey="global.menu.account.login">Sign in</Translate>
        </button>
      ) : null}
    </div>
  );
};

export default Home;
