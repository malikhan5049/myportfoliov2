interface OfferSummary {
  id: number;
  titleEn: string;
  titleAr?: string | null;
  merchantNameEn?: string | null;
  merchantNameAr?: string | null;
  summaryEn?: string | null;
  summaryAr?: string | null;
  category: string;
  channel: string;
  branchLatitude?: number | null;
  branchLongitude?: number | null;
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
  merchantNameEn?: string | null;
  merchantNameAr?: string | null;
  summaryEn?: string | null;
  summaryAr?: string | null;
  branchAddressEn?: string | null;
  branchAddressAr?: string | null;
  eligibility: EligibilityRuleView[];
}

const baseUrl = (Cypress.config('baseUrl') as string) ?? 'http://localhost:8080/';
const parsedBaseUrl = new URL(baseUrl);
const mfgStandaloneOrigin = `${parsedBaseUrl.protocol}//${parsedBaseUrl.hostname}:9005`;
// The gateway has no ar-ly bundle, so the Arabic spec targets the mfg standalone webapp where the
// existing ar-ly locale bundle and sessionStorage `locale` mechanism are wired up.
const browseUrl = /:9005(?:\/|$)/.test(baseUrl) ? '/browse' : `${mfgStandaloneOrigin}/browse`;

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

const visitArabicBrowse = () => {
  cy.visit(browseUrl, {
    onBeforeLoad(win) {
      // Same storage mechanism as the mfg header locale switcher (react-jhipster Storage.session.set('locale', 'ar-ly')).
      win.sessionStorage.setItem('locale', JSON.stringify('ar-ly'));
      denyGeolocation(win);
    },
  });
};

const hasArabic = (value?: string | null): boolean => (value ?? '').trim().length > 0;

const localizedTitle = (offer: { titleEn: string; titleAr?: string | null }): string => {
  const arabic = (offer.titleAr ?? '').trim();
  return arabic || (offer.titleEn ?? '').trim();
};

const cardExpectsEnglishBadge = (offer: OfferSummary): boolean => {
  if (!hasArabic(offer.titleAr)) {
    return true;
  }
  return !hasArabic(offer.merchantNameAr) && (offer.merchantNameEn ?? '').trim().length > 0;
};

const splitTitleAndBadge = (element: Element): string => {
  const title = (element.querySelector('[data-cy="offer-title"]')?.textContent ?? '').trim();
  const badge = element.querySelector('[data-cy="english-only-badge"]');
  return `${title}|||${badge ? 'badge' : 'no-badge'}`;
};

describe('public browse Arabic locale e2e', () => {
  beforeEach(() => {
    cy.clearAllCookies();
    cy.clearAllLocalStorage();
    cy.clearAllSessionStorage();
    cy.intercept('GET', '**/services/mfg/api/offers/nearby*').as('nearby');
    cy.intercept('GET', '**/services/mfg/api/public/offers/*').as('offerDetail');
  });

  it('renders ar-ly anonymously with RTL, non-empty titles and D17 English-only badges', () => {
    visitArabicBrowse();

    cy.wait('@nearby').then(({ response }) => {
      expect(response?.statusCode).to.equal(200);
      const body = response?.body as NearbySearchResponse;
      const offers = [...body.nearby, ...body.online];
      expect(offers.length).to.be.greaterThan(0);

      cy.location('pathname').should('match', /\/browse\/?$/);
      cy.location('pathname').should('not.contain', '/sign-in');
      cy.get('html').should('have.attr', 'dir', 'rtl');
      cy.get('[data-cy="result-card"]').should('have.length', offers.length);

      cy.get('[data-cy="result-card"]').then($cards => {
        const cards = [...$cards];
        const pairs = cards.map(card => splitTitleAndBadge(card));
        for (const card of cards) {
          const title = (card.querySelector('[data-cy="offer-title"]')?.textContent ?? '').trim();
          expect(title.length, 'card title must never be empty in ar-ly').to.be.greaterThan(0);
        }
        const expectedPairs = offers.map(offer => `${localizedTitle(offer)}|||${cardExpectsEnglishBadge(offer) ? 'badge' : 'no-badge'}`);
        expect(pairs.sort()).to.deep.equal(expectedPairs.sort());
      });

      const missingArabicTitle = offers.filter(offer => !hasArabic(offer.titleAr));
      expect(missingArabicTitle.length).to.be.greaterThan(0);
      cy.get('[data-cy="result-card"] [data-cy="english-only-badge"]').should('have.length.greaterThan', 0);
      cy.get('[data-cy="result-card"] [data-cy="english-only-badge"]').should('have.length.at.least', missingArabicTitle.length);

      // Every offer with a missing Arabic title falls back to its English source title with the badge.
      for (const offer of missingArabicTitle.slice(0, 3)) {
        cy.contains('[data-cy="result-card"]', offer.titleEn.trim()).should('be.visible');
      }

      const arabicOffers = offers.filter(offer => hasArabic(offer.titleAr));
      if (arabicOffers.length > 0) {
        for (const offer of arabicOffers) {
          cy.contains('[data-cy="result-card"] [data-cy="offer-title"]', (offer.titleAr ?? '').trim()).should('be.visible');
        }
        const fullyArabicOffers = arabicOffers.filter(
          offer => hasArabic(offer.titleAr) && hasArabic(offer.merchantNameAr) && !cardExpectsEnglishBadge(offer),
        );
        if (fullyArabicOffers.length > 0) {
          const arabicTitle = (fullyArabicOffers[0].titleAr ?? '').trim();
          cy.contains('[data-cy="result-card"] [data-cy="offer-title"]', arabicTitle).should('be.visible');
          cy.contains('[data-cy="result-card"]', arabicTitle).find('[data-cy="english-only-badge"]').should('not.exist');
        }
      }
    });
  });

  it('keeps the title and D17 badge invariant on the offer detail screen', () => {
    visitArabicBrowse();

    cy.wait('@nearby');
    cy.get('[data-cy="result-card"]').should('have.length.greaterThan', 0);
    cy.get('[data-cy="result-card"]').first().click();

    cy.wait('@offerDetail').then(({ response }) => {
      expect(response?.statusCode).to.equal(200);
      const detail = response?.body as OfferDetail;
      const expectedTitle = localizedTitle(detail);
      expect(expectedTitle.length).to.be.greaterThan(0);

      cy.location('pathname').should('match', new RegExp(`/offers/${detail.id}$`));
      cy.get('[data-cy="offer-detail"]').should('be.visible');
      cy.get('[data-cy="offer-title"]')
        .invoke('text')
        .then(text => {
          const rendered = text.trim();
          expect(rendered.length, 'detail title must never be empty in ar-ly').to.be.greaterThan(0);
          expect(rendered).to.equal(expectedTitle);
        });

      if (!hasArabic(detail.titleAr)) {
        cy.get('[data-cy="offer-title"]').parent().find('[data-cy="english-only-badge"]').should('exist');
      } else {
        cy.get('[data-cy="offer-title"]').parent().find('[data-cy="english-only-badge"]').should('not.exist');
      }

      const detailNeedsBadge =
        !hasArabic(detail.titleAr) ||
        (!hasArabic(detail.merchantNameAr) && (detail.merchantNameEn ?? '').trim().length > 0) ||
        (!hasArabic(detail.summaryAr) && (detail.summaryEn ?? '').trim().length > 0) ||
        (!hasArabic(detail.branchAddressAr) && (detail.branchAddressEn ?? '').trim().length > 0) ||
        (Array.isArray(detail.eligibility) &&
          detail.eligibility.some(rule => !hasArabic(rule.textAr) && (rule.textEn ?? '').trim().length > 0));
      if (detailNeedsBadge) {
        cy.get('[data-cy="offer-detail"] [data-cy="english-only-badge"]').should('have.length.greaterThan', 0);
      }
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
