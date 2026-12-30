const baseUrl = (Cypress.config('baseUrl') as string) ?? '';
const isMfgStandalone = /:9005(?:\/|$)/.test(baseUrl);
const browsePath = isMfgStandalone ? '/browse' : '/mfg/browse';

const denyGeolocation = (win: Window) => {
  Object.defineProperty(win.navigator, 'geolocation', {
    configurable: true,
    value: {
      getCurrentPosition: (_success: PositionCallback, error?: PositionErrorCallback) => {
        error?.({ code: 1, message: 'Permission denied' } as GeolocationPositionError);
      },
      watchPosition: () => 0,
      clearWatch: () => undefined,
    },
  });
};

const visitBrowse = () => {
  cy.visit(browsePath, {
    onBeforeLoad(win) {
      denyGeolocation(win);
    },
  });
};

const queryParam = (url: string, key: string): string | null => new URL(url).searchParams.get(key);

const transparentPngBase64 = 'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==';
const transparentPng = () => Cypress.Buffer.from(transparentPngBase64, 'base64');

const externalRequests: string[] = [];

// Registered before the tile/API stubs so the later, more specific intercepts take precedence. Any request that
// still reaches an Overpass endpoint or a non-local host is recorded and refused; afterEach asserts none occurred.
const guardExternalNetwork = () => {
  externalRequests.length = 0;
  cy.intercept(
    /overpass|^https?:\/\/(?!127\.0\.0\.1(?::\d+)?(?:\/|$)|localhost(?::\d+)?(?:\/|$))(?!api\.maptiler\.com|tile\.openstreetmap\.org)/i,
    req => {
      externalRequests.push(req.url);
      req.reply({ statusCode: 503, body: {} });
    },
  );
};

const stubMapNetwork = () => {
  cy.intercept('GET', /https?:\/\/api\.maptiler\.com\//i, req => {
    if (req.url.includes('style.json')) {
      req.reply({
        statusCode: 200,
        headers: { 'content-type': 'application/json' },
        body: { version: 8, sources: {}, layers: [] },
      });
    } else {
      req.reply({
        statusCode: 200,
        headers: { 'content-type': 'image/png' },
        body: transparentPng(),
      });
    }
  });
  cy.intercept('GET', /https?:\/\/tile\.openstreetmap\.org\//i, {
    statusCode: 200,
    headers: { 'content-type': 'image/png' },
    body: transparentPng(),
  });
};

const registerFixtures = () => {
  cy.intercept('GET', '**/services/mfg/api/public/offers/*/social-proof*', {
    statusCode: 200,
    body: { offerId: 101, distinctSavers: null, threshold: 10, visible: false, demoData: false },
  });
  cy.intercept('GET', '**/services/mfg/api/public/offers/*/timing*', {
    statusCode: 200,
    body: { offerId: 101, answer: 'UNKNOWN', reasonCode: 'NO_SIGNAL', confidence: 'LOW', evaluatedOn: '2026-12-29' },
  });
  cy.intercept('GET', '**/services/mfg/api/public/offers/*', { fixture: 'offer-detail-matched.json' }).as('offerDetail');
  // Taxonomy is registered after the generic offer detail pattern so it wins for /public/offers/taxonomy.
  cy.intercept('GET', '**/services/mfg/api/public/offers/taxonomy*', { fixture: 'taxonomy.json' }).as('taxonomy');
  cy.intercept('GET', '**/services/mfg/api/offers/insights*', { fixture: 'insights.json' }).as('insights');
  cy.intercept('GET', '**/services/mfg/api/offers/nearby*', { fixture: 'nearby-matched.json' }).as('nearby');
};

describe('public browse e2e', () => {
  beforeEach(() => {
    cy.clearAllCookies();
    cy.clearAllLocalStorage();
    cy.clearAllSessionStorage();
    guardExternalNetwork();
    stubMapNetwork();
    registerFixtures();
  });

  afterEach(() => {
    cy.then(() => {
      expect(externalRequests, 'no Overpass or external feed requests may leave the app').to.deep.equal([]);
    });
  });

  it('renders cards-only results with the 10 km radius, live count, facets and insights without external calls', () => {
    visitBrowse();

    cy.wait('@nearby').then(({ request, response }) => {
      expect(response?.statusCode).to.equal(200);
      expect(Number(queryParam(request.url, 'lat'))).to.be.closeTo(24.7136, 0.001);
      expect(Number(queryParam(request.url, 'lon'))).to.be.closeTo(46.6753, 0.001);
      expect(Number(queryParam(request.url, 'radius'))).to.equal(10000);
    });
    cy.wait('@taxonomy');
    cy.wait('@insights');

    cy.location('pathname').should('not.contain', '/sign-in');
    cy.location('pathname').should('match', /\/(?:mfg\/)?browse\/?$/);
    cy.get('[data-cy="browse-results"]').should('be.visible');

    // Cards-only: no map toggle, no map view and no city picker on browse.
    cy.get('[data-cy="offer-view-toggle"]').should('not.exist');
    cy.get('[data-cy="offer-view-map"]').should('not.exist');
    cy.get('[data-cy="offer-map"]').should('not.exist');
    cy.get('[data-cy="location-picker"]').should('not.exist');
    cy.get('[data-cy="city-search"]').should('not.exist');
    cy.get('[data-testid="browse-filter-rail"]').should('be.visible');

    cy.get('[data-cy="radius-slider-control"] label').should('have.text', 'Within 10 km');
    cy.get('[data-cy="radius-slider"]')
      .should('have.attr', 'min', '1')
      .and('have.attr', 'max', '50')
      .and('have.attr', 'step', '1')
      .and('have.value', '10');
    cy.get('[data-cy="results-count"]').should('have.attr', 'aria-live', 'polite').and('have.text', 'Showing 7 of 7 offers');
    cy.get('[data-cy="results-nearby"] [data-cy="result-card"]').should('have.length', 5);
    cy.get('[data-cy="results-online"] [data-cy="result-card"]').should('have.length', 1);
    cy.get('[data-cy="results-unmatched"] [data-cy="result-card"]').should('have.length', 1);

    // Facets: zero-count terms are disabled, positive terms are enabled.
    cy.get('[data-cy="facet-domain-food_drink"]').should('not.be.disabled').and('not.be.checked');
    cy.get('[data-cy="facet-count-domain-food_drink"]').should('contain.text', '3');
    cy.get('[data-cy="facet-domain-travel"]').should('be.disabled');
    cy.get('[data-cy="facet-count-domain-travel"]').should('contain.text', '0');
    cy.get('[data-cy="facet-offer-type-cashback"]').should('be.disabled');
    cy.get('[data-cy="facet-offer-type-coupon_code"]').should('not.be.disabled');

    // LuLu card: match reason, distance, taxonomy breadcrumb/badges, OSM attribution, promo code and source credit.
    cy.contains('[data-cy="results-nearby"] [data-cy="result-card"]', 'LuLu hypermarket coupon').within(() => {
      cy.get('[data-cy="result-card-distance"]').should('have.text', '820 m');
      cy.get('[data-cy="offer-category"]').should('exist');
      cy.get('[data-testid="category-path"]').should('contain.text', 'Food & drink').and('contain.text', 'Groceries');
      cy.get('[data-testid="offer-type-badge"]').should('have.text', 'Coupon code');
      cy.get('[data-testid="match-reason-text"]').should('have.text', 'LuLu Hypermarket brand match');
      cy.get('[data-testid="match-distance"]').should('have.text', '820 m away');
      cy.get('[data-testid="osm-attribution"]')
        .should('have.attr', 'href', 'https://www.openstreetmap.org/copyright')
        .and('have.attr', 'target', '_blank')
        .invoke('text')
        .should('not.match', /mfgBrowse\./);
      cy.get('[data-cy="offer-code"]').should('have.text', 'LULU25');
      cy.get('[data-cy="offer-source-credit"]').should('contain.text', 'LuLu offers');
    });

    // Insights: visible charts with numeric labels and an accessible hidden data table.
    cy.get('[data-testid="offer-insights"]').should('be.visible');
    cy.get('[data-testid="offer-insights-total"]').should('have.text', '12 offers');
    cy.get('[data-testid="insight-chart"]').should('have.length', 4);
    cy.get('[data-chart="mfgBrowse.insights.banks"] [data-testid="insight-bar"]').should('have.length', 2);
    cy.get('[data-chart="mfgBrowse.insights.banks"] [data-testid="insight-bar"]')
      .first()
      .within(() => {
        cy.get('.insight-chart__label').should('have.text', 'Al Rajhi Bank');
        cy.get('[data-testid="insight-bar-value"]').should('have.text', '5');
      });
    cy.get('[data-chart="mfgBrowse.insights.banks"] [data-testid="insight-table"]')
      .should('have.attr', 'data-testid', 'insight-table')
      .within(() => {
        cy.get('caption').should('contain.text', 'Banks');
        cy.get('thead th').should('have.length', 2);
        cy.get('tbody tr').should('have.length', 2);
        cy.get('tbody tr')
          .first()
          .within(() => {
            cy.get('th').should('have.text', 'Al Rajhi Bank');
            cy.get('td').should('have.text', '5');
          });
      });
    cy.get('[data-cy="insights-toggle"]').should('have.attr', 'aria-expanded', 'true').click();
    cy.get('[data-cy="insights-toggle"]').should('have.attr', 'aria-expanded', 'false');
    cy.get('[data-testid="insight-chart"]').should('not.exist');
  });

  it('expands a parent facet into the category comma list and manages active filter chips', () => {
    visitBrowse();
    cy.wait('@nearby');

    cy.get('[data-cy="facet-domain-food_drink"]').check();
    cy.wait('@nearby').then(({ request }) => {
      expect(queryParam(request.url, 'category')).to.equal('food_drink,food_drink.grocery,food_drink.dining,food_drink.bakery');
    });
    cy.get('[data-cy="facet-domain-food_drink"]').should('be.checked');
    cy.get('[data-cy="facet-domain-food_drink.grocery"]').should('be.checked');

    cy.get('[data-cy="active-filters"]').should('be.visible');
    cy.get('[data-cy="active-chip-category-food_drink"]').should('contain.text', 'Food & drink');
    cy.get('[data-cy="active-chip-category-food_drink.grocery"]').should('contain.text', 'Groceries');
    cy.get('[data-cy="active-chip-remove-category-food_drink"]').should('have.attr', 'aria-label').and('contain', 'Remove');

    cy.get('[data-cy="active-chip-remove-category-food_drink"]').click();
    cy.wait('@nearby').then(({ request }) => {
      expect(queryParam(request.url, 'category')).to.equal('food_drink.grocery,food_drink.dining,food_drink.bakery');
    });
    cy.get('[data-cy="active-chip-category-food_drink"]').should('not.exist');

    cy.get('[data-cy="active-filters-clear-all"]').click();
    cy.wait('@nearby').then(({ request }) => {
      expect(queryParam(request.url, 'category')).to.equal(null);
    });
    cy.get('[data-cy="active-filters"]').should('not.exist');
  });

  it('appends page 2 when load more is clicked and sends the next offset', () => {
    cy.fixture('nearby-matched.json').then(matched => {
      cy.fixture('nearby-page2.json').then(page2 => {
        cy.intercept('GET', '**/services/mfg/api/offers/nearby*', req => {
          const offset = Number(new URL(req.url).searchParams.get('offset') ?? '0');
          const body = offset > 0 ? page2 : { ...matched, hasMore: true, nextOffset: 5, returned: 5, total: 7 };
          req.reply({ statusCode: 200, body });
        }).as('nearbyPaged');
      });
    });

    visitBrowse();
    cy.wait('@nearbyPaged');
    cy.get('[data-cy="results-count"]').should('have.text', 'Showing 5 of 7 offers');
    cy.get('[data-cy="results-nearby"] [data-cy="result-card"]').should('have.length', 5);

    cy.get('[data-cy="load-more"]').should('be.visible').click();
    cy.wait('@nearbyPaged').then(({ request }) => {
      expect(Number(queryParam(request.url, 'offset'))).to.equal(5);
    });
    cy.get('[data-cy="results-nearby"] [data-cy="result-card"]').should('have.length', 7);
    cy.contains('[data-cy="results-nearby"] [data-cy="result-card"]', 'Extra bakery offer').should('be.visible');
    cy.get('[data-cy="results-count"]').should('have.text', 'Showing 7 of 7 offers');
    cy.get('[data-cy="load-more"]').should('not.exist');
  });

  it('shows the approximate-area fallback notice on geolocation denial and retries without a city list', () => {
    visitBrowse();
    cy.wait('@nearby').then(({ request }) => {
      expect(Number(queryParam(request.url, 'lat'))).to.be.closeTo(24.7136, 0.001);
      expect(Number(queryParam(request.url, 'lon'))).to.be.closeTo(46.6753, 0.001);
    });

    cy.get('[data-testid="location-fallback-notice"]').should('be.visible').and('contain.text', 'Approximate area');
    cy.get('[data-cy="location-fallback-retry"]').should('be.visible').and('have.text', 'Use my location');
    cy.get('[data-cy="location-picker"]').should('not.exist');
    cy.get('[data-cy="city-search"]').should('not.exist');
    cy.get('[data-cy="city-option-mecca"]').should('not.exist');

    cy.get('[data-cy="location-fallback-retry"]').click();
    cy.wait('@nearby');
    cy.get('[data-testid="location-fallback-notice"]').should('be.visible').and('contain.text', 'Approximate area');
    cy.get('[data-cy="location-picker"]').should('not.exist');
    cy.get('[data-cy="city-search"]').should('not.exist');
    cy.get('[data-cy="results-nearby"] [data-cy="result-card"]').should('have.length', 5);
  });

  it('opens the matched offer detail with location context, match reason, taxonomy and attribution', () => {
    visitBrowse();
    cy.wait('@nearby');

    cy.contains('[data-cy="results-nearby"] [data-cy="result-card"]', 'LuLu hypermarket coupon').click();
    cy.wait('@offerDetail').then(({ request, response }) => {
      expect(request.url).to.contain('/services/mfg/api/public/offers/101');
      expect(Number(queryParam(request.url, 'lat'))).to.be.closeTo(24.7136, 0.001);
      expect(Number(queryParam(request.url, 'lon'))).to.be.closeTo(46.6753, 0.001);
      expect(Number(queryParam(request.url, 'radius'))).to.equal(10000);
      expect(response?.statusCode).to.equal(200);
    });

    cy.location('pathname').should('match', /\/offers\/101$/);
    cy.get('[data-cy="offer-detail"]').should('be.visible');
    cy.get('[data-cy="offer-title"]').should('have.text', 'LuLu hypermarket coupon');
    cy.get('[data-cy="offer-detail"] [data-testid="match-reason-text"]').should('have.text', 'LuLu Hypermarket brand match');
    cy.get('[data-cy="offer-detail"] [data-testid="osm-attribution"]').should(
      'have.attr',
      'href',
      'https://www.openstreetmap.org/copyright',
    );
    cy.get('[data-cy="offer-detail"] [data-testid="category-path"]').should('contain.text', 'Groceries');
    cy.get('[data-cy="offer-detail"] [data-testid="offer-type-badge"]').should('have.text', 'Coupon code');
    cy.get('[data-cy="offer-source-link"]')
      .should('have.attr', 'href', 'https://example.test/offers/lulu-coupon-101')
      .and('have.attr', 'target', '_blank');
    cy.get('[data-cy="offer-verified"]').should('contain.text', 'Verified');
    cy.get('[data-cy="offer-eligibility"]').should('be.visible');
    cy.get('[data-cy="detail-promo-code-value"]').should('have.text', 'LULU25');
  });
});
