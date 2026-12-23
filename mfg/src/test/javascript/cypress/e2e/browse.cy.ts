interface OfferSummary {
  id: number;
  titleEn: string;
  titleAr?: string | null;
  summaryEn?: string | null;
  summaryAr?: string | null;
  merchantNameEn?: string | null;
  merchantNameAr?: string | null;
  category: string;
  channel: string;
  branchLatitude?: number | null;
  branchLongitude?: number | null;
  eligibilityKind?: string | null;
  eligibilityTextEn?: string | null;
  sourceUrl: string;
  lastVerifiedAt: string;
}

interface NearbySearchResponse {
  nearby: OfferSummary[];
  online: OfferSummary[];
}

interface EligibilityRuleView {
  id: number;
  kind: string;
  textEn?: string | null;
  textAr?: string | null;
}

interface OfferDetail {
  id: number;
  titleEn: string;
  titleAr?: string | null;
  sourceUrl: string;
  lastVerifiedAt: string;
  merchantNameEn?: string | null;
  branchAddressEn?: string | null;
  eligibility: EligibilityRuleView[];
}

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
    },
  });
};

const visitBrowse = (preset?: (win: Window) => void) => {
  cy.visit(browsePath, {
    onBeforeLoad(win) {
      denyGeolocation(win);
      preset?.(win);
    },
  });
};

const queryParam = (url: string, key: string): string | null => new URL(url).searchParams.get(key);

const renderedTitles = ($elements: JQuery<HTMLElement>): string[] => [...$elements].map(element => (element.textContent ?? '').trim());

const transparentPngBase64 = 'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==';
const transparentPng = () => Cypress.Buffer.from(transparentPngBase64, 'base64');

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

describe('public browse e2e', () => {
  beforeEach(() => {
    cy.clearAllCookies();
    cy.clearAllLocalStorage();
    cy.clearAllSessionStorage();
    cy.intercept('GET', '**/services/mfg/api/offers/nearby*').as('nearby');
    cy.intercept('GET', '**/services/mfg/api/public/offers/*').as('offerDetail');
  });

  it('renders results anonymously at /mfg/browse without redirecting to sign-in', () => {
    visitBrowse();

    cy.wait('@nearby').then(({ response }) => {
      expect(response?.statusCode).to.equal(200);
    });

    cy.location('pathname').should('not.contain', '/sign-in');
    cy.location('pathname').should('match', /\/(?:mfg\/)?browse\/?$/);
    cy.get('[data-cy="browse-results"]').should('be.visible');
    cy.get('[data-cy="location-label"]')
      .invoke('text')
      .should('match', /Near Riyadh\s*[-—]\s*set your location/);
    cy.get('[data-cy="result-card"]').should('have.length.greaterThan', 0);
  });

  it('uses the stored Khobar choice for the location label and request centre', () => {
    visitBrowse(win => win.localStorage.setItem('mfg.browse.city', 'KHOBAR'));

    cy.wait('@nearby').then(({ request }) => {
      expect(Number(queryParam(request.url, 'lat'))).to.be.closeTo(26.2172, 0.001);
      expect(Number(queryParam(request.url, 'lon'))).to.be.closeTo(50.1971, 0.001);
    });

    cy.get('[data-cy="location-label"]')
      .invoke('text')
      .should('match', /Near Khobar\s*[-—]\s*set your location/);
  });

  it('narrows nearby results through the Eat chip categories query', () => {
    visitBrowse();

    cy.wait('@nearby').then(({ response }) => {
      const body = response?.body as NearbySearchResponse;
      expect(body.nearby.length).to.be.greaterThan(0);
    });

    cy.get('[data-cy="intent-button"]').click();
    cy.get('[data-cy="intent-panel"]').should('be.visible');
    cy.get('[data-cy="intent-chip-eat"]').click();

    cy.wait('@nearby').then(({ request, response }) => {
      expect(queryParam(request.url, 'categories')).to.equal('DINING,GROCERY');
      const body = response?.body as NearbySearchResponse;
      expect(body.nearby.length).to.be.greaterThan(0);
      expect(body.nearby.every(offer => ['DINING', 'GROCERY'].includes(offer.category))).to.equal(true);

      cy.get('[data-cy="results-nearby"] [data-cy="result-card"]').should('have.length', body.nearby.length);
      cy.get('[data-cy="results-nearby"] [data-cy="offer-title"]').then($titles => {
        const expected = body.nearby.map(offer => offer.titleEn.trim()).sort();
        expect(renderedTitles($titles).sort()).to.deep.equal(expected);
      });
    });
  });

  it('keeps Nearby and Online groups separate and never shows distance on online cards', () => {
    visitBrowse();

    cy.wait('@nearby').then(({ response }) => {
      const body = response?.body as NearbySearchResponse;
      expect(body.nearby.length).to.be.greaterThan(0);
      expect(body.online.length).to.be.greaterThan(0);

      cy.get('[data-cy="results-nearby"]').should('be.visible');
      cy.get('[data-cy="results-online"]').should('be.visible');
      cy.get('[data-cy="results-nearby"] [data-cy="result-card"]').should('have.length', body.nearby.length);
      cy.get('[data-cy="results-online"] [data-cy="result-card"]').should('have.length', body.online.length);
      cy.get('[data-cy="results-online"] [data-cy="result-card-distance"]').should('not.exist');
      cy.get('[data-cy="results-online"] [data-cy="offer-title"]').then($titles => {
        const expected = body.online.map(offer => offer.titleEn.trim()).sort();
        expect(renderedTitles($titles).sort()).to.deep.equal(expected);
      });
    });
  });

  it('opens offer detail with address or online fallback, eligibility, verified text and source link', () => {
    visitBrowse();

    let target: OfferSummary | undefined;
    let targetIndex = -1;

    cy.wait('@nearby').then(({ response }) => {
      const body = response?.body as NearbySearchResponse;
      expect(body.nearby.length).to.be.greaterThan(0);
      target = body.nearby.find(offer => offer.eligibilityKind && offer.eligibilityKind !== 'NONE') ?? body.nearby[0];
      targetIndex = body.nearby.indexOf(target);
      cy.get('[data-cy="results-nearby"] [data-cy="result-card"]').eq(targetIndex).click();
    });

    cy.wait('@offerDetail').then(({ request, response }) => {
      expect(request.url).to.contain(`/api/public/offers/${target!.id}`);
      expect(response?.statusCode).to.equal(200);
      const detail = response?.body as OfferDetail;

      cy.location('pathname').should('match', new RegExp(`/offers/${target!.id}$`));
      cy.get('[data-cy="offer-detail"]').should('be.visible');
      cy.get('[data-cy="offer-title"]')
        .invoke('text')
        .then(text => {
          const rendered = text.trim();
          expect(rendered.length).to.be.greaterThan(0);
          expect(rendered).to.equal(detail.titleEn.trim());
        });

      cy.get('[data-cy="offer-source-link"]').should('have.attr', 'href', detail.sourceUrl).and('have.attr', 'target', '_blank');
      cy.get('[data-cy="offer-verified"]')
        .invoke('text')
        .then(text => {
          expect(text.trim().length).to.be.greaterThan(0);
          expect(text).to.match(/Verified/);
        });

      const address = (detail.branchAddressEn ?? '').trim();
      if (address) {
        cy.get('[data-cy="branch-info"]').should('be.visible');
        cy.get('[data-cy="branch-address"]')
          .invoke('text')
          .then(text => {
            expect(text).to.contain(address);
          });
      } else {
        cy.get('[data-cy="branch-info"]').should('not.exist');
      }

      expect(detail.eligibility.length).to.be.greaterThan(0);
      cy.get('[data-cy="offer-eligibility"]').should('be.visible');
      cy.get('[data-cy="offer-detail"]')
        .invoke('text')
        .then(text => {
          for (const rule of detail.eligibility) {
            const ruleText = (rule.textEn ?? '').trim();
            if (ruleText) {
              expect(text).to.contain(ruleText);
            }
          }
        });
    });
  });

  it('returns the same deterministic order across consecutive reloads', () => {
    visitBrowse();

    let expectedOrder: string[] = [];
    let firstOrder: string[] = [];

    cy.wait('@nearby').then(({ response }) => {
      const body = response?.body as NearbySearchResponse;
      expectedOrder = [...body.nearby.map(offer => offer.titleEn.trim()), ...body.online.map(offer => offer.titleEn.trim())];
      expect(expectedOrder.length).to.be.greaterThan(0);
    });

    cy.get('[data-cy="result-card"] [data-cy="offer-title"]').then($titles => {
      firstOrder = renderedTitles($titles);
    });
    cy.then(() => {
      expect(firstOrder).to.deep.equal(expectedOrder);
    });

    cy.reload();
    cy.wait('@nearby');
    cy.get('[data-cy="result-card"] [data-cy="offer-title"]').then($titles => {
      expect(renderedTitles($titles)).to.deep.equal(firstOrder);
    });
  });

  it('narrows results for a free-text query derived from the response', () => {
    visitBrowse();

    let token = '';
    let initialIds: number[] = [];
    let expectedIds: number[] = [];

    cy.wait('@nearby').then(({ response }) => {
      const body = response?.body as NearbySearchResponse;
      const all = [...body.nearby, ...body.online];
      expect(all.length).to.be.greaterThan(0);
      initialIds = all.map(offer => offer.id);

      const searchableText = (offer: OfferSummary): string =>
        [offer.titleEn, offer.titleAr, offer.merchantNameEn, offer.merchantNameAr, offer.summaryEn, offer.summaryAr]
          .map(value => (value ?? '').toString().toLowerCase())
          .join(' ');
      const renderedText = (offer: OfferSummary): string => `${offer.titleEn ?? ''} ${offer.merchantNameEn ?? ''}`.toLowerCase();

      // Pick a discriminating token that appears in some offers' rendered title/merchant, is not present
      // in every offer, and matches the same offers when checked against all searchable API fields.
      const candidates: string[] = [];
      for (const offer of all) {
        const words = `${offer.titleEn ?? ''} ${offer.merchantNameEn ?? ''}`.split(/\s+/);
        for (const word of words) {
          const cleaned = word.replace(/[^A-Za-z0-9]/g, '');
          if (cleaned.length >= 4 && !candidates.some(existing => existing.toLowerCase() === cleaned.toLowerCase())) {
            candidates.push(cleaned);
          }
        }
      }

      let chosenExpectedIds: number[] | undefined;
      for (const candidate of candidates) {
        const needle = candidate.toLowerCase();
        const matchedIds = all.filter(offer => searchableText(offer).includes(needle)).map(offer => offer.id);
        const renderedMatchedIds = all.filter(offer => renderedText(offer).includes(needle)).map(offer => offer.id);
        const sameMatch = matchedIds.length === renderedMatchedIds.length && matchedIds.every(id => renderedMatchedIds.includes(id));
        if (matchedIds.length > 0 && matchedIds.length < all.length && sameMatch) {
          token = candidate;
          chosenExpectedIds = matchedIds;
          break;
        }
      }

      expect(token.length, 'a discriminating free-text token must exist in the seed response').to.be.greaterThan(0);
      expect(chosenExpectedIds).to.not.equal(undefined);
      expectedIds = chosenExpectedIds as number[];
      expect(expectedIds.length).to.be.greaterThan(0);
      expect(expectedIds.length).to.be.lessThan(initialIds.length);
    });

    cy.get('[data-cy="intent-button"]').click();
    cy.get('[data-cy="intent-text"]').type(token);
    cy.get('[data-cy="intent-text-apply"]').click();

    cy.wait('@nearby').then(({ request, response }) => {
      expect(queryParam(request.url, 'q')).to.equal(token);
      const body = response?.body as NearbySearchResponse;
      const narrowed = [...body.nearby, ...body.online];
      const narrowedIds = narrowed.map(offer => offer.id).sort((a, b) => a - b);
      const expectedSortedIds = expectedIds.slice().sort((a, b) => a - b);

      // A backend ignoring q would return the full initial set; require the strict decrease and exact match.
      expect(narrowedIds).to.deep.equal(expectedSortedIds);
      expect(narrowedIds.length).to.be.lessThan(initialIds.length);
      expect(narrowedIds.length).to.be.greaterThan(0);

      cy.get('[data-cy="result-card"]').should('have.length', narrowed.length);
      cy.get('[data-cy="result-card"]').then($cards => {
        for (const card of [...$cards]) {
          const cardText = (card.textContent ?? '').toLowerCase();
          expect(cardText, `card must match the free-text token "${token}"`).to.contain(token.toLowerCase());
        }
      });
      cy.get('[data-cy="results-empty"]').should('not.exist');
    });
  });

  it('toggles cards and map, pins nearby offers only, opens detail from a popup and persists the view', () => {
    stubMapNetwork();
    visitBrowse();

    let nearbyOffers: OfferSummary[] = [];
    let onlineOffer: OfferSummary | undefined;

    cy.wait('@nearby').then(({ response }) => {
      const body = response?.body as NearbySearchResponse;
      expect(body.nearby.length).to.be.at.least(2);
      expect(body.online.length).to.be.at.least(1);

      nearbyOffers = body.nearby.slice(0, 2).map((offer, index) => ({
        ...offer,
        channel: offer.channel === 'ONLINE' ? 'IN_STORE' : offer.channel,
        branchLatitude: 24.690727 + index * 0.01,
        branchLongitude: 46.682072 + index * 0.01,
      }));
      onlineOffer = {
        ...body.online[0],
        channel: 'ONLINE',
        branchLatitude: null,
        branchLongitude: null,
      };

      cy.intercept('GET', '**/services/mfg/api/offers/nearby*', {
        statusCode: 200,
        body: { nearby: nearbyOffers, online: [onlineOffer] },
      }).as('nearbyMap');

      visitBrowse();
    });

    cy.wait('@nearbyMap');

    cy.then(() => {
      const pinnedOffer = nearbyOffers[0];
      expect(pinnedOffer, 'a nearby offer fixture must exist').to.not.equal(undefined);
      expect(onlineOffer, 'an online-only offer fixture must exist').to.not.equal(undefined);
      const onlineOfferId = onlineOffer!.id;

      cy.get('[data-cy="results-nearby"]').should('be.visible');
      cy.get('[data-cy="results-nearby"] [data-cy="result-card"]').should('have.length', 2);
      cy.get('[data-cy="offer-map"]').should('not.exist');

      cy.get('[data-cy="offer-view-map"]').click();
      cy.get('[data-cy="offer-map"]').should('be.visible');
      cy.window().then(win => {
        expect(win.localStorage.getItem('mfg.browse.view')).to.equal('map');
      });

      // WebGL may be unavailable in headless test browsers; wait for either map content or the fallback status.
      cy.get('[data-cy="offer-map-pin"], [data-cy="offer-map-unavailable"]', { timeout: 20000 }).should('have.length.at.least', 1);

      cy.get('body').then($body => {
        if ($body.find('[data-cy="offer-map-unavailable"]').length > 0) {
          cy.get('[data-cy="offer-map-unavailable"]')
            .should('be.visible')
            .invoke('text')
            .then(text => {
              expect(text.trim().length, 'the unavailable status must render translated text').to.be.greaterThan(0);
              expect(text).to.not.match(/mfgBrowse\./);
            });
        } else {
          cy.get('[data-cy="offer-map-pin"]', { timeout: 20000 }).should('have.length', 2);
          cy.get(`[data-cy="offer-map-pin"][data-offer-id="${onlineOfferId}"]`).should('not.exist');

          cy.get(`[data-cy="offer-map-pin"][data-offer-id="${pinnedOffer.id}"]`).click({ force: true });
          cy.get('[data-cy="offer-map-popup"]').should('be.visible');
          cy.get('[data-cy="offer-map-popup"] [data-cy="offer-title"]')
            .invoke('text')
            .then(text => {
              expect(text.trim()).to.equal(pinnedOffer.titleEn.trim());
            });

          cy.get('[data-cy="offer-map-popup"] [data-cy="result-card"]').click();
          cy.wait('@offerDetail').then(({ request, response }) => {
            expect(request.url).to.contain(`/api/public/offers/${pinnedOffer.id}`);
            expect(response?.statusCode).to.equal(200);
          });
          cy.location('pathname').should('match', new RegExp(`/offers/${pinnedOffer.id}$`));
          cy.get('[data-cy="offer-detail"]').should('be.visible');
        }
      });

      visitBrowse();
      cy.wait('@nearbyMap');
      cy.get('[data-cy="offer-map"]').should('be.visible');
      cy.get('[data-cy="offer-map-pin"], [data-cy="offer-map-unavailable"]', { timeout: 20000 }).should('have.length.at.least', 1);
      cy.window().then(win => {
        expect(win.localStorage.getItem('mfg.browse.view')).to.equal('map');
      });

      cy.get('body').then($body => {
        if ($body.find('[data-cy="offer-map-unavailable"]').length > 0) {
          cy.get('[data-cy="offer-map-unavailable"]').should('be.visible');
          cy.get('[data-cy="offer-map-pin"]').should('not.exist');
        } else {
          cy.get('[data-cy="offer-map-pin"]', { timeout: 20000 }).should('have.length', 2);
          cy.get(`[data-cy="offer-map-pin"][data-offer-id="${onlineOfferId}"]`).should('not.exist');
        }
      });

      cy.get('[data-cy="offer-view-cards"]').click();
      cy.get('[data-cy="results-nearby"]').should('be.visible');
      cy.get('[data-cy="offer-map"]').should('not.exist');
      cy.window().then(win => {
        expect(win.localStorage.getItem('mfg.browse.view')).to.equal('cards');
      });
    });
  });

  it('selects a registry city through the searchable location picker', () => {
    visitBrowse();

    cy.wait('@nearby');
    cy.get('[data-cy="location-picker"]').should('be.visible');
    cy.get('[data-cy="city-search"]').type('mecca');
    cy.get('[data-cy="city-option-mecca"]').click();

    cy.wait('@nearby').then(({ request }) => {
      expect(Number(queryParam(request.url, 'lat'))).to.be.closeTo(21.3891, 0.001);
      expect(Number(queryParam(request.url, 'lon'))).to.be.closeTo(39.8579, 0.001);
    });

    cy.get('[data-cy="location-label"]').invoke('text').should('match', /Mecca/);
    cy.get('[data-cy="city-option-mecca"]').should('have.attr', 'aria-pressed', 'true');
    cy.window().then(win => {
      expect(win.localStorage.getItem('mfg.browse.city')).to.equal('MECCA');
    });
  });
});
