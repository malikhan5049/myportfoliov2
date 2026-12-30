const baseUrl = (Cypress.config('baseUrl') as string) ?? '';
const isMfgStandalone = /:9005(?:\/|$)/.test(baseUrl);
const browsePath = isMfgStandalone ? '/browse' : '/mfg/browse';
const homePath = isMfgStandalone ? '/' : '/mfg';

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

const visitHome = () => {
  cy.visit(homePath, {
    onBeforeLoad(win) {
      denyGeolocation(win);
    },
  });
};

const queryParam = (url: string, key: string): string | null => new URL(url).searchParams.get(key);

const setRangeValue = (selector: string, value: string) => {
  cy.get(selector).then($el => {
    const input = $el[0] as HTMLInputElement;
    const setter = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value')?.set;
    setter?.call(input, value);
    input.dispatchEvent(new Event('input', { bubbles: true }));
  });
};

const transparentPngBase64 = 'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==';
const transparentPng = () => Cypress.Buffer.from(transparentPngBase64, 'base64');

const externalRequests: string[] = [];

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
  cy.intercept('GET', '**/services/mfg/api/public/offers/taxonomy*', { fixture: 'taxonomy.json' }).as('taxonomy');
  cy.intercept('GET', '**/services/mfg/api/offers/insights*', { fixture: 'insights.json' }).as('insights');
  cy.intercept('GET', '**/services/mfg/api/offers/nearby*', { fixture: 'nearby-matched.json' }).as('nearby');
};

const waitForMapOrFallback = () => {
  cy.get('[data-cy="offer-map-pin"], [data-cy="offer-map-cluster"], [data-cy="offer-map-unavailable"]', { timeout: 20000 }).should(
    'have.length.at.least',
    1,
  );
  return cy.get('body').then($body => $body.find('[data-cy="offer-map-unavailable"]').length === 0);
};

describe('offer matching e2e', () => {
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

  // Scenario 1 (spec §12.4): lulu_coupon_appears_in_browse_and_home_map_when_lulu_business_is_inside_radius
  it('shows the LuLu coupon as a B2B/OSM brand match in browse and on the home map', () => {
    visitBrowse();
    cy.wait('@nearby');
    cy.wait('@taxonomy');
    cy.wait('@insights');

    cy.get('[data-cy="results-nearby"] [data-cy="result-card"]').should('have.length', 5);
    cy.contains('[data-cy="results-nearby"] [data-cy="result-card"]', 'LuLu hypermarket coupon').within(() => {
      cy.get('[data-cy="result-card-distance"]').should('have.text', '820 m');
      cy.get('[data-testid="category-path"]').should('contain.text', 'Food & drink').and('contain.text', 'Groceries');
      cy.get('[data-testid="offer-type-badge"]').should('have.text', 'Coupon code');
      cy.get('[data-testid="match-reason-text"]').should('have.text', 'LuLu Hypermarket brand match');
      cy.get('[data-testid="match-distance"]').should('have.text', '820 m away');
      cy.get('[data-testid="osm-attribution"]').should('have.attr', 'href', 'https://www.openstreetmap.org/copyright');
    });

    visitHome();
    cy.wait('@nearby');
    cy.contains('[data-cy="landing-matched-offers"] [data-cy="result-card"]', 'LuLu hypermarket coupon').within(() => {
      cy.get('[data-testid="match-reason-text"]').should('have.text', 'LuLu Hypermarket brand match');
      cy.get('[data-testid="osm-attribution"]').should('have.attr', 'href', 'https://www.openstreetmap.org/copyright');
    });

    waitForMapOrFallback().then(mapAvailable => {
      if (mapAvailable) {
        cy.get('[data-cy="landing-map"] [data-cy="offer-map-pin"][data-offer-id="101"]').should('be.visible');
        cy.get('[data-cy="landing-map"] [data-cy="osm-attribution"]')
          .should('be.visible')
          .and('have.attr', 'href', 'https://www.openstreetmap.org/copyright');
        cy.get('[data-cy="landing-map"] [data-cy="offer-map-pin"][data-offer-id="101"]').click({ force: true });
        cy.get('[data-cy="offer-map-popup"]').should('be.visible').and('have.attr', 'role', 'dialog');
        cy.get('[data-cy="offer-map-popup"]').should('contain.text', 'LuLu hypermarket coupon');
        cy.get('[data-cy="offer-map-popup"] [data-testid="match-reason-text"]').should('have.text', 'LuLu Hypermarket brand match');
      } else {
        cy.get('[data-cy="offer-map-unavailable"]')
          .should('be.visible')
          .invoke('text')
          .should('not.match', /mfgBrowse\./);
      }
    });
  });

  // Scenario 2 (spec §12.4): explicit_branch_or_city_offer_disappears_outside_its_restriction
  it('hides explicit branch and city offers once they are outside the changed radius', () => {
    interface RestrictionCarrier {
      match?: { restriction?: string };
    }
    cy.fixture('nearby-restricted.json').then((raw: unknown) => {
      const restricted = raw as { nearby: (RestrictionCarrier & Record<string, unknown>)[] } & Record<string, unknown>;
      const openOnly = {
        ...restricted,
        nearby: restricted.nearby.filter(offer => offer.match?.restriction === 'NONE'),
        total: 1,
        returned: 1,
        nextOffset: 1,
      };
      cy.intercept('GET', '**/services/mfg/api/offers/nearby*', req => {
        const radius = Number(new URL(req.url).searchParams.get('radius') ?? '0');
        req.reply({ statusCode: 200, body: radius >= 50000 ? openOnly : restricted });
      }).as('nearbyRestricted');
    });

    visitBrowse();
    cy.wait('@nearbyRestricted').then(({ request }) => {
      expect(Number(queryParam(request.url, 'radius'))).to.equal(10000);
    });

    cy.get('[data-cy="results-nearby"] [data-cy="result-card"]').should('have.length', 3);
    cy.contains('[data-cy="results-nearby"] [data-cy="result-card"]', 'Branch-only offer').should('be.visible');
    cy.contains('[data-cy="results-nearby"] [data-cy="result-card"]', 'City-only offer').should('be.visible');
    cy.contains('[data-cy="results-nearby"] [data-cy="result-card"]', 'Open grocery offer').should('be.visible');
    cy.get('[data-cy="results-online"]').should('not.exist');
    cy.get('[data-cy="results-unmatched"]').should('not.exist');

    setRangeValue('[data-cy="radius-slider"]', '50');
    cy.wait('@nearbyRestricted').then(({ request }) => {
      expect(Number(queryParam(request.url, 'radius'))).to.equal(50000);
    });

    cy.get('[data-cy="radius-slider-control"] label').should('have.text', 'Within 50 km');
    cy.get('[data-cy="results-nearby"] [data-cy="result-card"]').should('have.length', 1);
    cy.contains('[data-cy="results-nearby"] [data-cy="result-card"]', 'Open grocery offer').should('be.visible');
    cy.contains('[data-cy="result-card"]', 'Branch-only offer').should('not.exist');
    cy.contains('[data-cy="result-card"]', 'City-only offer').should('not.exist');
    cy.get('[data-cy="results-online"] [data-cy="result-card"]').should('have.length', 0);
    cy.get('[data-cy="results-unmatched"]').should('not.exist');
  });

  // Scenario 3 (spec §12.4): browse_is_cards_only_with_radius_count_facets_and_graphs
  it('keeps browse cards-only with radius, count, facets, graphs and load more', () => {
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
    cy.wait('@taxonomy');
    cy.wait('@insights');

    cy.get('[data-cy="offer-view-toggle"]').should('not.exist');
    cy.get('[data-cy="offer-map"]').should('not.exist');
    cy.get('[data-cy="location-picker"]').should('not.exist');
    cy.get('[data-cy="city-search"]').should('not.exist');
    cy.get('[data-cy="radius-slider-control"] label').should('have.text', 'Within 10 km');
    cy.get('[data-cy="results-count"]').should('have.attr', 'aria-live', 'polite').and('have.text', 'Showing 5 of 7 offers');

    cy.get('[data-cy="facet-domain-food_drink"]').should('not.be.disabled');
    cy.get('[data-cy="facet-domain-travel"]').should('be.disabled');
    cy.get('[data-testid="offer-insights"]').should('be.visible');
    cy.get('[data-testid="insight-chart"]').should('have.length', 4);
    cy.get('[data-testid="insight-bar-value"]').should('have.length.greaterThan', 0);
    cy.get('[data-testid="insight-table"]').should('have.length', 4);
    cy.get('[data-testid="insight-table"] tbody tr').should('have.length.at.least', 4);

    cy.get('[data-cy="facet-domain-food_drink"]').check();
    cy.wait('@nearbyPaged').then(({ request }) => {
      expect(queryParam(request.url, 'category')).to.equal('food_drink,food_drink.grocery,food_drink.dining,food_drink.bakery');
    });
    cy.get('[data-cy="active-chip-category-food_drink"]').should('be.visible');

    cy.get('[data-cy="load-more"]').should('be.visible').click();
    cy.wait('@nearbyPaged').then(({ request }) => {
      expect(Number(queryParam(request.url, 'offset'))).to.equal(5);
    });
    cy.get('[data-cy="results-nearby"] [data-cy="result-card"]').should('have.length', 7);
    cy.get('[data-cy="results-count"]').should('have.text', 'Showing 7 of 7 offers');
    cy.get('[data-cy="load-more"]').should('not.exist');
  });

  // Scenario 4 (spec §12.4): home_map_shows_grocery_dining_card_coupon_and_membership_matches
  it('pins the five matched offers on the home map and keeps online/unmatched only under More offers', () => {
    visitHome();
    cy.wait('@nearby');

    cy.get('[data-cy="landing-matched-offers"]').should('be.visible');
    cy.get('[data-cy="landing-matched-offers"] [data-cy="result-card"]').should('have.length', 5);
    for (const title of [
      'LuLu hypermarket coupon',
      'Panda dining discount',
      'Bank card welcome offer',
      'Tamimi coupon',
      'Tamimi loyalty membership',
    ]) {
      cy.contains('[data-cy="landing-matched-offers"] [data-cy="result-card"]', title).should('be.visible');
    }

    cy.get('[data-cy="landing-more-offers"]').should('be.visible');
    cy.get('[data-cy="landing-more-offers"] [data-cy="result-card"]').should('have.length', 2);
    cy.get('[data-cy="landing-more-offers"]').should('contain.text', 'Online card welcome offer');
    cy.get('[data-cy="landing-more-offers"]').should('contain.text', 'Unmatched catalog offer');
    cy.get('[data-cy="landing-matched-offers"]').should('not.contain.text', 'Online card welcome offer');
    cy.get('[data-cy="landing-matched-offers"]').should('not.contain.text', 'Unmatched catalog offer');

    waitForMapOrFallback().then(mapAvailable => {
      if (mapAvailable) {
        cy.get('[data-cy="offer-map-pin"]').should('have.length', 3);
        cy.get('[data-cy="offer-map-cluster"]').should('have.length', 1).and('have.text', '2');
        cy.get('[data-cy="offer-map-pin"][data-offer-id="201"]').should('not.exist');
        cy.get('[data-cy="offer-map-pin"][data-offer-id="301"]').should('not.exist');
        cy.get('[data-cy="landing-map"] [data-cy="osm-attribution"]').should('be.visible');

        cy.get('[data-cy="offer-map-cluster"]').click({ force: true });
        cy.get('[data-cy="offer-map-popup"]').should('be.visible').and('have.attr', 'role', 'dialog');
        cy.get('[data-testid="offer-map-cluster-title"]').should('have.text', '2 offers');
        cy.get('[data-testid="offer-map-cluster-item"]').should('have.length', 2);
        cy.get('[data-testid="cluster-offer-open"]').should('have.length', 2);
        cy.get('[data-testid="cluster-browse-link"]')
          .should('have.attr', 'href')
          .and('match', /\/browse\?brandKeys=tamimi$/);
        cy.get('[data-cy="offer-map-popup-close"]').click();
        cy.get('[data-cy="offer-map-popup"]').should('not.exist');
      } else {
        cy.get('[data-cy="offer-map-unavailable"]').should('be.visible');
        cy.get('[data-cy="offer-map-pin"]').should('not.exist');
      }
    });
  });

  // Scenario 5 (spec §12.4): location_denial_shows_fallback_notice_and_retries
  it('shows the approximate-area fallback notice when geolocation is denied and keeps it after retry', () => {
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
    cy.contains('[data-cy="results-nearby"] [data-cy="result-card"]', 'LuLu hypermarket coupon').should('be.visible');

    cy.get('[data-cy="location-fallback-retry"]').click();
    cy.wait('@nearby');
    cy.get('[data-testid="location-fallback-notice"]').should('be.visible').and('contain.text', 'Approximate area');
    cy.get('[data-cy="location-picker"]').should('not.exist');
    cy.get('[data-cy="city-search"]').should('not.exist');
    cy.get('[data-cy="results-nearby"] [data-cy="result-card"]').should('have.length', 5);
  });
});
