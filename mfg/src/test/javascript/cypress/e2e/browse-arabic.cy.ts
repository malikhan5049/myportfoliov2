const baseUrl = (Cypress.config('baseUrl') as string) ?? 'http://localhost:8080/';
const parsedBaseUrl = new URL(baseUrl);
const isMfgStandalone = /:9005(?:\/|$)/.test(baseUrl);
const mfgStandaloneOrigin = `${parsedBaseUrl.protocol}//${parsedBaseUrl.hostname}:9005`;
// The gateway has no ar-ly bundle, so the Arabic spec targets the mfg standalone webapp where the
// existing ar-ly locale bundle and sessionStorage `locale` mechanism are wired up.
const browseUrl = isMfgStandalone ? '/browse' : `${mfgStandaloneOrigin}/browse`;

const LULU_TITLE_AR = 'كوبون لولو هايبرماركت';
const LULU_BRAND_AR = 'لولو هايبرماركت';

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

const visitArabicBrowse = () => {
  cy.visit(browseUrl, {
    onBeforeLoad(win) {
      // Same storage mechanism as the mfg header locale switcher (react-jhipster Storage.session.set('locale', 'ar-ly')).
      win.sessionStorage.setItem('locale', JSON.stringify('ar-ly'));
      denyGeolocation(win);
    },
  });
};

const externalRequests: string[] = [];

const transparentPngBase64 = 'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==';
const transparentPng = () => Cypress.Buffer.from(transparentPngBase64, 'base64');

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

// Registered after the guard so tile requests are stubbed locally and never routed to the live tile hosts.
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

describe('public browse Arabic locale e2e', () => {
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

  it('renders ar-ly browse RTL with Arabic titles, translated chrome and D17 English-only badges', () => {
    visitArabicBrowse();

    cy.wait('@nearby').then(({ response }) => {
      expect(response?.statusCode).to.equal(200);
    });
    cy.wait('@taxonomy');
    cy.wait('@insights');

    cy.location('pathname').should('match', /\/browse\/?$/);
    cy.location('pathname').should('not.contain', '/sign-in');
    cy.get('html').should('have.attr', 'dir', 'rtl');

    cy.get('[data-cy="browse-results"]').should('be.visible');
    cy.get('[data-cy="results-nearby"] [data-cy="result-card"]').should('have.length', 5);
    cy.get('[data-cy="results-online"] [data-cy="result-card"]').should('have.length', 1);
    cy.get('[data-cy="results-unmatched"] [data-cy="result-card"]').should('have.length', 1);

    // Arabic titles are shown for offers that provide Arabic copy; the unmatched offer falls back with the badge.
    cy.contains('[data-cy="results-nearby"] [data-cy="result-card"]', LULU_TITLE_AR).within(() => {
      cy.get('[data-cy="offer-title"]').should('have.text', LULU_TITLE_AR);
      cy.get('[data-cy="english-only-badge"]').should('not.exist');
      cy.get('[data-testid="match-reason-text"]').should('contain.text', LULU_BRAND_AR).and('not.contain.text', 'brand match');
      cy.get('[data-testid="osm-attribution"]')
        .should('have.attr', 'href', 'https://www.openstreetmap.org/copyright')
        .and('have.attr', 'target', '_blank');
      cy.get('[data-testid="category-path"]').should('not.contain.text', 'mfgBrowse.');
      cy.get('[data-testid="offer-type-badge"]').should('not.contain.text', 'mfgApp.');
    });
    cy.contains('[data-cy="results-unmatched"] [data-cy="result-card"]', 'Unmatched catalog offer').within(() => {
      cy.get('[data-cy="english-only-badge"]').should('be.visible');
    });
    cy.get('[data-cy="result-card"] [data-cy="english-only-badge"]').should('have.length.at.least', 1);

    // Translated chrome: no English-only UI strings and no raw i18n keys.
    cy.get('[data-cy="radius-slider-control"] label')
      .invoke('text')
      .should('not.match', /Within \d+ km/)
      .and('not.contain', 'mfgBrowse.')
      .and('contain', '10');
    cy.get('[data-cy="results-count"]')
      .invoke('text')
      .should('not.match', /Showing \d+ of \d+ offers/)
      .and('match', /\d/);
    cy.get('[data-testid="offer-insights"]').should('be.visible');
    cy.get('[data-testid="offer-insights"] h2').invoke('text').should('not.equal', 'Offer insights');
    cy.get('[data-testid="insight-chart"]').should('have.length', 4);
    cy.get('[data-testid="offer-insights-total"]').should('not.contain.text', 'offers');

    cy.get('[data-cy="facet-domain-food_drink"]').should('not.be.disabled');
    cy.get('[data-cy="facet-domain-travel"]').should('be.disabled');
    cy.get('[data-cy="facet-group-domain"]').invoke('text').should('not.contain', 'mfgBrowse.');

    cy.get('body')
      .invoke('text')
      .then(text => {
        expect(text).not.to.match(/mfgBrowse\.|mfgHome\.|mfgApp\.|\[translation-not-found/);
        for (const englishLeak of [
          'Within 10 km',
          'Offer insights',
          'Browse offers',
          'Active filters',
          'Load more',
          'No matching offers',
        ]) {
          expect(text, `English UI string leaked in ar-ly: ${englishLeak}`).not.to.contain(englishLeak);
        }
      });
  });

  it('keeps the localized title and match context on the offer detail screen in ar-ly', () => {
    visitArabicBrowse();
    cy.wait('@nearby');
    cy.get('[data-cy="results-nearby"] [data-cy="result-card"]').should('have.length.greaterThan', 0);

    cy.contains('[data-cy="results-nearby"] [data-cy="result-card"]', LULU_TITLE_AR).click();
    cy.wait('@offerDetail').then(({ response }) => {
      expect(response?.statusCode).to.equal(200);
    });

    cy.location('pathname').should('match', /\/offers\/101$/);
    cy.get('html').should('have.attr', 'dir', 'rtl');
    cy.get('[data-cy="offer-detail"]').should('be.visible');
    cy.get('[data-cy="offer-title"]').should('have.text', LULU_TITLE_AR);
    cy.get('[data-cy="offer-detail"] [data-cy="english-only-badge"]').should('not.exist');
    cy.get('[data-cy="offer-detail"] [data-testid="match-reason-text"]')
      .should('contain.text', LULU_BRAND_AR)
      .and('not.contain.text', 'brand match');
    cy.get('[data-cy="offer-detail"] [data-testid="category-path"]').should('not.contain.text', 'mfgBrowse.');
    cy.get('[data-cy="offer-detail"]')
      .invoke('text')
      .then(text => {
        expect(text).not.to.match(/mfgBrowse\.|mfgHome\.|mfgApp\.|\[translation-not-found/);
        expect(text).not.to.contain('brand match');
      });
  });

  it('never renders or bundles a full-bilingual claim string', () => {
    visitArabicBrowse();
    cy.wait('@nearby');
    cy.get('[data-cy="browse-results"]').should('be.visible');

    cy.get('body')
      .invoke('text')
      .then(text => {
        expect(text).not.to.match(/bilingual/i);
      });

    for (const localePath of ['src/main/webapp/i18n/en/mfgBrowse.json', 'src/main/webapp/i18n/ar-ly/mfgBrowse.json']) {
      cy.readFile(localePath).then(contents => {
        expect(JSON.stringify(contents)).not.to.match(/bilingual/i);
      });
    }
  });
});
