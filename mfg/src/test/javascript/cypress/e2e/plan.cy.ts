interface OfferSummary {
  id: number;
  titleEn: string;
  category: string;
  channel: string;
}

interface NearbySearchResponse {
  nearby: OfferSummary[];
  online: OfferSummary[];
}

const baseUrl = (Cypress.config('baseUrl') as string) ?? '';
const isMfgStandalone = /:9005(?:\/|$)/.test(baseUrl);
const browsePath = isMfgStandalone ? '/browse' : '/mfg/browse';
const planPath = isMfgStandalone ? '/plan' : '/mfg/plan';
const confirmAmount = 125.5;

const parseAmount = (text: string): number => {
  const match = text.replace(/,/g, '').match(/-?\d+(?:\.\d+)?/);
  return match ? Number(match[0]) : 0;
};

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

const visitBrowse = () => {
  cy.visit(browsePath, {
    onBeforeLoad(win) {
      denyGeolocation(win);
    },
  });
};

const openFirstOfferAndPlan = () => {
  cy.intercept('GET', '**/services/mfg/api/offers/nearby*').as('nearby');
  cy.intercept('GET', '**/services/mfg/api/public/offers/*').as('offerDetail');
  visitBrowse();
  cy.wait('@nearby').then(({ response }) => {
    const body = response?.body as NearbySearchResponse;
    expect([...body.nearby, ...body.online].length).to.be.greaterThan(0);
  });
  cy.get('[data-cy="result-card"]').first().click();
  cy.wait('@offerDetail');
  cy.get('[data-cy="offer-detail"]').should('be.visible');
  cy.get('[data-cy="offer-plan-button"]').click();
};

const waitForPlan = () => {
  cy.location('pathname').should('match', new RegExp(`${planPath.replace(/\//g, '\\/')}(?:/|$)`));
  cy.get('[data-testid="plan-page"]').should('be.visible');
  cy.get('[data-cy="plan-loading"]').should('not.exist');
};

const ledgerSnapshot = (): Cypress.Chainable<{ total: number; events: number }> => {
  return cy.get('body').then($body => {
    const totalElement = $body.find('[data-cy="ledger-total"]');
    const eventElements = $body.find('[data-cy="ledger-events"] li');
    return {
      total: totalElement.length ? parseAmount(totalElement.text()) : 0,
      events: eventElements.length,
    };
  });
};

describe('plan to ledger e2e', () => {
  let username: string;
  let password: string;

  before(() => {
    cy.credentials().then(credentials => {
      ({ username, password } = credentials);
    });
  });

  beforeEach(() => {
    cy.login(username, password);
  });

  it('opens an offer, plans it, confirms it used and increments the savings ledger once', () => {
    openFirstOfferAndPlan();
    waitForPlan();
    cy.get('[data-cy="ledger-total"]').should('be.visible');

    ledgerSnapshot().then(before => {
      cy.intercept('POST', '**/services/mfg/api/me/commitment-items/*/confirm').as('confirm');
      cy.get('[data-cy^="confirm-used-"]').then($buttons => {
        const $button = $buttons.first();
        const itemId = ($button.attr('data-cy') ?? '').replace('confirm-used-', '');
        cy.get(`[data-cy="confirm-amount-${itemId}"]`).clear();
        cy.get(`[data-cy="confirm-amount-${itemId}"]`).type(String(confirmAmount));
        cy.wrap($button).click();
        cy.wait('@confirm');
        cy.get('[data-cy="ledger-total"]').should($el => {
          expect(parseAmount($el.text())).to.be.closeTo(before.total + confirmAmount, 0.001);
        });
        cy.get('[data-cy="ledger-events"] li').should('have.length', before.events + 1);
        cy.get('[data-cy="ledger-events"]').should('contain.text', confirmAmount.toFixed(2));
        cy.get(`[data-cy="plan-item-${itemId}"]`).should('have.attr', 'data-outcome', 'USED');
        cy.reload();
        waitForPlan();
        cy.get('[data-cy="ledger-total"]').should($el => {
          expect(parseAmount($el.text())).to.be.closeTo(before.total + confirmAmount, 0.001);
        });
        cy.get('[data-cy="ledger-events"] li').should('have.length', before.events + 1);
      });
    });
  });
});

describe('anonymous plan flow e2e', () => {
  let username: string;
  let password: string;

  before(() => {
    cy.credentials().then(credentials => {
      ({ username, password } = credentials);
    });
  });

  beforeEach(() => {
    cy.clearAllCookies();
    cy.clearAllLocalStorage();
    cy.clearAllSessionStorage();
    cy.intercept('POST', '**/services/mfg/api/identity/anonymous').as('anonymousIdentity');
  });

  it('shows the sign-in prompt before login and keeps the anonymous commitment after login', () => {
    openFirstOfferAndPlan();
    cy.wait('@anonymousIdentity');
    waitForPlan();
    cy.get('[data-cy="plan-sign-in"]').should('be.visible');
    cy.get('[data-cy="ledger-total"]').should('not.exist');
    cy.get('[data-cy="commitments"] [data-cy^="commitment-"]').should('have.length.greaterThan', 0);

    cy.login(username, password);
    cy.visit(planPath);
    waitForPlan();
    cy.get('[data-cy="plan-sign-in"]').should('not.exist');
    cy.get('[data-cy="commitments"] [data-cy^="commitment-"]').should('have.length.greaterThan', 0);
  });
});
