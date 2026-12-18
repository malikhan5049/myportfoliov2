interface OfferSummary {
  id: number;
  titleEn: string;
  titleAr?: string | null;
  merchantNameEn?: string | null;
  merchantNameAr?: string | null;
  category: string;
  channel: string;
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

    cy.wait('@nearby').then(({ response }) => {
      const body = response?.body as NearbySearchResponse;
      const all = [...body.nearby, ...body.online];
      expect(all.length).to.be.greaterThan(0);
      initialIds = all.map(offer => offer.id);
      const first = body.nearby[0] ?? all[0];
      token =
        (first.titleEn ?? '')
          .split(/\s+/)
          .map(word => word.replace(/[^A-Za-z0-9]/g, ''))
          .find(word => word.length >= 4) ?? '';
      expect(token.length).to.be.greaterThan(0);
    });

    cy.get('[data-cy="intent-button"]').click();
    cy.get('[data-cy="intent-text"]').type(token);
    cy.get('[data-cy="intent-text-apply"]').click();

    cy.wait('@nearby').then(({ request, response }) => {
      expect(queryParam(request.url, 'q')).to.equal(token);
      const body = response?.body as NearbySearchResponse;
      const narrowed = [...body.nearby, ...body.online];
      expect(narrowed.length).to.be.greaterThan(0);
      expect(narrowed.length).to.be.at.most(initialIds.length);
      expect(narrowed.every(offer => initialIds.includes(offer.id))).to.equal(true);

      cy.get('[data-cy="result-card"]').should('have.length', narrowed.length);
      cy.get('[data-cy="results-empty"]').should('not.exist');
    });
  });
});
