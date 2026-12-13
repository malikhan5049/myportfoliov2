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

describe('SavingsEvent e2e test', () => {
  const savingsEventPageUrl = '/mfg/savings-event';
  let username: string;
  let password: string;
  const savingsEventSample = { userKey: 'however colour', amount: 27103.54, grade: 'VERIFIED', occurredAt: '2026-12-13T01:04:13.965Z' };

  let savingsEvent;

  before(() => {
    cy.credentials().then(credentials => {
      ({ username, password } = credentials);
    });
  });

  beforeEach(() => {
    cy.login(username, password);
  });

  beforeEach(() => {
    cy.intercept('GET', '/services/mfg/api/savings-events+(?*|)').as('entitiesRequest');
    cy.intercept('POST', '/services/mfg/api/savings-events').as('postEntityRequest');
    cy.intercept('DELETE', '/services/mfg/api/savings-events/*').as('deleteEntityRequest');
  });

  afterEach(() => {
    if (savingsEvent) {
      cy.authenticatedRequest({
        method: 'DELETE',
        url: `/services/mfg/api/savings-events/${savingsEvent.id}`,
      }).then(() => {
        savingsEvent = undefined;
      });
    }
  });

  it('SavingsEvents menu should load SavingsEvents page', () => {
    cy.visit('/');
    cy.clickOnEntityMenuItem('mfg/savings-event');
    cy.wait('@entitiesRequest').then(({ response }) => {
      if (response?.body.length === 0) {
        cy.get(entityTableSelector).should('not.exist');
      } else {
        cy.get(entityTableSelector).should('exist');
      }
    });
    cy.getEntityHeading('SavingsEvent').should('exist');
    cy.location('pathname').should('eq', savingsEventPageUrl);
  });

  describe('SavingsEvent page', () => {
    it('should have translated page title', () => {
      cy.visit(savingsEventPageUrl);
      cy.getEntityHeading('SavingsEvent').should('not.contain', 'mfgApp.mfgSavingsEvent.home.title');
    });

    describe('create button click', () => {
      beforeEach(() => {
        cy.visit(savingsEventPageUrl);
        cy.wait('@entitiesRequest');
      });

      it('should load create SavingsEvent page', () => {
        cy.get(entityCreateButtonSelector).click();
        cy.location('pathname').should('eq', `${savingsEventPageUrl}/new`);
        cy.getEntityCreateUpdateHeading('SavingsEvent');
        cy.get(entityCreateSaveButtonSelector).should('exist');
        cy.get(entityCreateCancelButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', savingsEventPageUrl);
      });
    });

    describe('with existing value', () => {
      beforeEach(() => {
        cy.authenticatedRequest({
          method: 'POST',
          url: '/services/mfg/api/savings-events',
          body: savingsEventSample,
        }).then(({ body }) => {
          savingsEvent = body;

          cy.intercept(
            {
              method: 'GET',
              url: '/services/mfg/api/savings-events+(?*|)',
              times: 1,
            },
            {
              statusCode: 200,
              headers: {
                link: '<http://localhost/services/mfg/api/savings-events?page=0&size=20>; rel="last",<http://localhost/services/mfg/api/savings-events?page=0&size=20>; rel="first"',
              },
              body: [savingsEvent],
            },
          ).as('entitiesRequestInternal');
        });

        cy.visit(savingsEventPageUrl);

        cy.wait('@entitiesRequestInternal');
      });

      it('detail button click should load details SavingsEvent page', () => {
        cy.get(entityDetailsButtonSelector).first().click();
        cy.getEntityDetailsHeading('savingsEvent');
        cy.get(entityDetailsBackButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', savingsEventPageUrl);
      });

      it('edit button click should load edit SavingsEvent page and go back', () => {
        cy.get(entityEditButtonSelector).first().click();
        cy.getEntityCreateUpdateHeading('SavingsEvent');
        cy.get(entityCreateSaveButtonSelector).should('exist');
        cy.get(entityCreateCancelButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', savingsEventPageUrl);
      });

      it('edit button click should load edit SavingsEvent page and save', () => {
        cy.get(entityEditButtonSelector).first().click();
        cy.getEntityCreateUpdateHeading('SavingsEvent');
        cy.get(entityCreateSaveButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', savingsEventPageUrl);
      });

      it('last delete button click should delete instance of SavingsEvent', () => {
        cy.intercept('GET', '/services/mfg/api/savings-events/*').as('dialogDeleteRequest');
        cy.get(entityDeleteButtonSelector).last().click();
        cy.wait('@dialogDeleteRequest');
        cy.getEntityDeleteDialogHeading('savingsEvent').should('exist');
        cy.get(entityConfirmDeleteButtonSelector).click();
        cy.wait('@deleteEntityRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(204);
        });
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', savingsEventPageUrl);

        savingsEvent = undefined;
      });
    });
  });

  describe('new SavingsEvent page', () => {
    beforeEach(() => {
      cy.visit(savingsEventPageUrl);
      cy.get(entityCreateButtonSelector).click();
      cy.getEntityCreateUpdateHeading('SavingsEvent');
    });

    it('should create an instance of SavingsEvent', () => {
      cy.get(`[data-cy="userKey"]`).type('yum');
      cy.get(`[data-cy="userKey"]`).should('have.value', 'yum');

      cy.get(`[data-cy="amount"]`).type('14975.7');
      cy.get(`[data-cy="amount"]`).should('have.value', '14975.7');

      cy.get(`[data-cy="grade"]`).select('VERIFIED');

      cy.get(`[data-cy="evidenceRef"]`).type('iridescence');
      cy.get(`[data-cy="evidenceRef"]`).should('have.value', 'iridescence');

      cy.get(`[data-cy="occurredAt"]`).type('2026-12-12T06:35');
      cy.get(`[data-cy="occurredAt"]`).blur();
      cy.get(`[data-cy="occurredAt"]`).should('have.value', '2026-12-12T06:35');

      cy.get(entityCreateSaveButtonSelector).click();

      cy.wait('@postEntityRequest').then(({ response }) => {
        expect(response?.statusCode).to.equal(201);
        savingsEvent = response.body;
      });
      cy.wait('@entitiesRequest').then(({ response }) => {
        expect(response?.statusCode).to.equal(200);
      });
      cy.location('pathname').should('eq', savingsEventPageUrl);
    });
  });
});
