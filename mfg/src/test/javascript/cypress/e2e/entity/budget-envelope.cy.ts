import {
  entityConfirmDeleteButtonSelector,
  entityCreateButtonSelector,
  entityCreateCancelButtonSelector,
  entityCreateSaveButtonSelector,
  entityDeleteButtonSelector,
  entityDetailsBackButtonSelector,
  entityDetailsButtonSelector,
  entityEditButtonSelector,
  entityTableSelector,
} from '../../support/entity';

describe('BudgetEnvelope e2e test', () => {
  const budgetEnvelopePageUrl = '/mfg/budget-envelope';
  let username: string;
  let password: string;
  const budgetEnvelopeSample = {
    userKey: 'democratize marimba yippee',
    category: 'GROCERY',
    periodStart: '2026-12-12T03:51:01.923Z',
    periodEnd: '2026-12-12T04:57:29.976Z',
    amount: 28726.18,
  };

  let budgetEnvelope;

  before(() => {
    cy.credentials().then(credentials => {
      ({ username, password } = credentials);
    });
  });

  beforeEach(() => {
    cy.login(username, password);
  });

  beforeEach(() => {
    cy.intercept('GET', '/services/mfg/api/budget-envelopes+(?*|)').as('entitiesRequest');
    cy.intercept('POST', '/services/mfg/api/budget-envelopes').as('postEntityRequest');
    cy.intercept('DELETE', '/services/mfg/api/budget-envelopes/*').as('deleteEntityRequest');
  });

  afterEach(() => {
    if (budgetEnvelope) {
      cy.authenticatedRequest({
        method: 'DELETE',
        url: `/services/mfg/api/budget-envelopes/${budgetEnvelope.id}`,
      }).then(() => {
        budgetEnvelope = undefined;
      });
    }
  });

  it('BudgetEnvelopes menu should load BudgetEnvelopes page', () => {
    cy.visit('/');
    cy.clickOnEntityMenuItem('mfg/budget-envelope');
    cy.wait('@entitiesRequest').then(({ response }) => {
      if (response?.body.length === 0) {
        cy.get(entityTableSelector).should('not.exist');
      } else {
        cy.get(entityTableSelector).should('exist');
      }
    });
    cy.getEntityHeading('BudgetEnvelope').should('exist');
    cy.location('pathname').should('eq', budgetEnvelopePageUrl);
  });

  describe('BudgetEnvelope page', () => {
    it('should have translated page title', () => {
      cy.visit(budgetEnvelopePageUrl);
      cy.getEntityHeading('BudgetEnvelope').should('not.contain', 'mfgApp.mfgBudgetEnvelope.home.title');
    });

    describe('create button click', () => {
      beforeEach(() => {
        cy.visit(budgetEnvelopePageUrl);
        cy.wait('@entitiesRequest');
      });

      it('should load create BudgetEnvelope page', () => {
        cy.get(entityCreateButtonSelector).click();
        cy.location('pathname').should('eq', `${budgetEnvelopePageUrl}/new`);
        cy.getEntityCreateUpdateHeading('BudgetEnvelope');
        cy.get(entityCreateSaveButtonSelector).should('exist');
        cy.get(entityCreateCancelButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', budgetEnvelopePageUrl);
      });
    });

    describe('with existing value', () => {
      beforeEach(() => {
        cy.authenticatedRequest({
          method: 'POST',
          url: '/services/mfg/api/budget-envelopes',
          body: budgetEnvelopeSample,
        }).then(({ body }) => {
          budgetEnvelope = body;

          cy.intercept(
            {
              method: 'GET',
              url: '/services/mfg/api/budget-envelopes+(?*|)',
              times: 1,
            },
            {
              statusCode: 200,
              headers: {
                link: '<http://localhost/services/mfg/api/budget-envelopes?page=0&size=20>; rel="last",<http://localhost/services/mfg/api/budget-envelopes?page=0&size=20>; rel="first"',
              },
              body: [budgetEnvelope],
            },
          ).as('entitiesRequestInternal');
        });

        cy.visit(budgetEnvelopePageUrl);

        cy.wait('@entitiesRequestInternal');
      });

      it('detail button click should load details BudgetEnvelope page', () => {
        cy.get(entityDetailsButtonSelector).first().click();
        cy.getEntityDetailsHeading('budgetEnvelope');
        cy.get(entityDetailsBackButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', budgetEnvelopePageUrl);
      });

      it('edit button click should load edit BudgetEnvelope page and go back', () => {
        cy.get(entityEditButtonSelector).first().click();
        cy.getEntityCreateUpdateHeading('BudgetEnvelope');
        cy.get(entityCreateSaveButtonSelector).should('exist');
        cy.get(entityCreateCancelButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', budgetEnvelopePageUrl);
      });

      it('edit button click should load edit BudgetEnvelope page and save', () => {
        cy.get(entityEditButtonSelector).first().click();
        cy.getEntityCreateUpdateHeading('BudgetEnvelope');
        cy.get(entityCreateSaveButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', budgetEnvelopePageUrl);
      });

      it('last delete button click should delete instance of BudgetEnvelope', () => {
        cy.intercept('GET', '/services/mfg/api/budget-envelopes/*').as('dialogDeleteRequest');
        cy.get(entityDeleteButtonSelector).last().click();
        cy.wait('@dialogDeleteRequest');
        cy.getEntityDeleteDialogHeading('budgetEnvelope').should('exist');
        cy.get(entityConfirmDeleteButtonSelector).click();
        cy.wait('@deleteEntityRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(204);
        });
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', budgetEnvelopePageUrl);

        budgetEnvelope = undefined;
      });
    });
  });

  describe('new BudgetEnvelope page', () => {
    beforeEach(() => {
      cy.visit(budgetEnvelopePageUrl);
      cy.get(entityCreateButtonSelector).click();
      cy.getEntityCreateUpdateHeading('BudgetEnvelope');
    });

    it('should create an instance of BudgetEnvelope', () => {
      cy.get(`[data-cy="userKey"]`).type('excess psst oh');
      cy.get(`[data-cy="userKey"]`).should('have.value', 'excess psst oh');

      cy.get(`[data-cy="category"]`).select('DINING');

      cy.get(`[data-cy="periodStart"]`).type('2026-12-12T05:52');
      cy.get(`[data-cy="periodStart"]`).blur();
      cy.get(`[data-cy="periodStart"]`).should('have.value', '2026-12-12T05:52');

      cy.get(`[data-cy="periodEnd"]`).type('2026-12-12T06:58');
      cy.get(`[data-cy="periodEnd"]`).blur();
      cy.get(`[data-cy="periodEnd"]`).should('have.value', '2026-12-12T06:58');

      cy.get(`[data-cy="amount"]`).type('7782.65');
      cy.get(`[data-cy="amount"]`).should('have.value', '7782.65');

      cy.get(entityCreateSaveButtonSelector).click();

      cy.wait('@postEntityRequest').then(({ response }) => {
        expect(response?.statusCode).to.equal(201);
        budgetEnvelope = response.body;
      });
      cy.wait('@entitiesRequest').then(({ response }) => {
        expect(response?.statusCode).to.equal(200);
      });
      cy.location('pathname').should('eq', budgetEnvelopePageUrl);
    });
  });
});
