import './home.scss';

import React, { useEffect, useState } from 'react';
import { Alert, Badge, Card, Col, ListGroup, Row } from 'react-bootstrap';
import { Translate } from 'react-jhipster';
import { Link, useLocation, useNavigate } from 'react-router';

import { useAppSelector } from 'app/config/store';
import { REDIRECT_URL, getLoginUrl } from 'app/shared/util/url-utils';

type TabKey = 'overview' | 'activity';

const TABS: { key: TabKey; labelKey: string }[] = [
  { key: 'overview', labelKey: 'paymentsHome.tabs.overview' },
  { key: 'activity', labelKey: 'paymentsHome.tabs.activity' },
];

// Static capability cards, not data: payments has no entities yet, so the landing page
// describes the service instead of inventing a feed.
const FEATURES: { id: string; titleKey: string; bodyKey: string }[] = [
  { id: 'identity', titleKey: 'paymentsHome.overview.features.identity.title', bodyKey: 'paymentsHome.overview.features.identity.body' },
  { id: 'discovery', titleKey: 'paymentsHome.overview.features.discovery.title', bodyKey: 'paymentsHome.overview.features.discovery.body' },
  {
    id: 'operations',
    titleKey: 'paymentsHome.overview.features.operations.title',
    bodyKey: 'paymentsHome.overview.features.operations.body',
  },
];

const Hero = ({ login }: { login?: string }) => (
  <header className="mb-4" data-testid="payments-hero">
    <h1 className="display-5 fw-bold">
      <Translate contentKey="paymentsHome.landing.title">Reactive Payments</Translate>
    </h1>
    <p className="lead mb-2">
      <Translate contentKey="paymentsHome.landing.subtitle">Payments for the portfolio platform</Translate>
    </p>
    <p className="text-body-secondary mb-3">
      <Translate contentKey="paymentsHome.landing.intro" />
    </p>
    {login ? (
      <p className="mb-0">
        <Badge bg="success" className="fw-normal">
          <Translate contentKey="paymentsHome.logged.message" interpolate={{ username: login }} />
        </Badge>
      </p>
    ) : null}
  </header>
);

const OverviewPanel = () => (
  <div id="payments-panel-overview" role="tabpanel" aria-labelledby="payments-tab-overview" data-testid="payments-overview-panel">
    <h2 className="h4 mb-2">
      <Translate contentKey="paymentsHome.overview.title" />
    </h2>
    <p className="text-body-secondary mb-4">
      <Translate contentKey="paymentsHome.overview.intro" />
    </p>
    <Row className="g-3 mb-4">
      {FEATURES.map(feature => (
        <Col md={6} xl={4} key={feature.id}>
          <Card className="h-100 border-0 shadow-sm">
            <Card.Body>
              <Card.Title as="h3" className="h6 text-uppercase text-body-secondary">
                <Translate contentKey={feature.titleKey} />
              </Card.Title>
              <Card.Text>
                <Translate contentKey={feature.bodyKey} />
              </Card.Text>
            </Card.Body>
          </Card>
        </Col>
      ))}
    </Row>
    <h3 className="h6 text-uppercase text-body-secondary mb-2">
      <Translate contentKey="paymentsHome.overview.quickLinks.title" />
    </h3>
    <ListGroup className="quick-links" data-testid="payments-quick-links">
      <ListGroup.Item action as={Link} to="admin" data-testid="payments-quick-link-admin">
        <Translate contentKey="paymentsHome.overview.quickLinks.admin" />
      </ListGroup.Item>
      <ListGroup.Item
        action
        as="a"
        href="/services/payments/swagger-ui/index.html"
        target="_blank"
        rel="noopener noreferrer"
        data-testid="payments-quick-link-docs"
      >
        <Translate contentKey="paymentsHome.overview.quickLinks.docs" />
      </ListGroup.Item>
    </ListGroup>
  </div>
);

const ActivityPanel = () => (
  <div id="payments-panel-activity" role="tabpanel" aria-labelledby="payments-tab-activity" data-testid="payments-activity-panel">
    <h2 className="h4 mb-3">
      <Translate contentKey="paymentsHome.activity.title" />
    </h2>
    <Card className="border-0 shadow-sm" data-testid="payments-empty-state">
      <Card.Body>
        <Card.Title as="p" className="mb-1">
          <Translate contentKey="paymentsHome.activity.empty" />
        </Card.Title>
        <Card.Text className="text-body-secondary mb-0">
          <Translate contentKey="paymentsHome.activity.hint" />
        </Card.Text>
      </Card.Body>
    </Card>
  </div>
);

export const Home = () => {
  const account = useAppSelector(state => state.authentication.account);
  const isAuthenticated = useAppSelector(state => state.authentication.isAuthenticated);
  const pageLocation = useLocation();
  const navigate = useNavigate();
  const [activeTab, setActiveTab] = useState<TabKey>('overview');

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
    <div className="payments-home" data-testid="payments-home">
      <Hero login={isAuthenticated ? account?.login : undefined} />
      {!isAuthenticated ? (
        <Alert variant="warning">
          <Translate contentKey="paymentsHome.login.prompt" />{' '}
          <a
            className="alert-link"
            href="#"
            onClick={event => {
              event.preventDefault();
              navigate(getLoginUrl(), { state: { from: pageLocation } });
            }}
          >
            <Translate contentKey="paymentsHome.login.link" />
          </a>
        </Alert>
      ) : null}
      <ul className="nav nav-pills gap-2 mb-4" role="tablist" data-testid="payments-tabs">
        {TABS.map(tab => (
          <li className="nav-item" role="presentation" key={tab.key}>
            <button
              type="button"
              role="tab"
              id={`payments-tab-${tab.key}`}
              aria-selected={activeTab === tab.key}
              aria-controls={`payments-panel-${tab.key}`}
              className={`nav-link${activeTab === tab.key ? ' active' : ''}`}
              data-testid={`payments-tab-${tab.key}`}
              onClick={() => setActiveTab(tab.key)}
            >
              <Translate contentKey={tab.labelKey} />
            </button>
          </li>
        ))}
      </ul>
      {activeTab === 'overview' ? <OverviewPanel /> : <ActivityPanel />}
    </div>
  );
};

export default Home;
