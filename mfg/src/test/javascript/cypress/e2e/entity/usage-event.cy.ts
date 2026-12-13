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

describe('UsageEvent e2e test', () => {
  const usageEventPageUrl = '/mfg/usage-event';
  let username: string;
  let password: string;
  const usageEventSample = { feature: 'stool stock phooey', costUnits: 7860, occurredAt: '2026-12-12T06:48:46.545Z' };

  let usageEvent;

  before(() => {
    cy.credentials().then(credentials => {
      ({ username, password } = credentials);
    });
  });

  beforeEach(() => {
    cy.login(username, password);
  });

  beforeEach(() => {
    cy.intercept('GET', '/services/mfg/api/usage-events+(?*|)').as('entitiesRequest');
    cy.intercept('POST', '/services/mfg/api/usage-events').as('postEntityRequest');
    cy.intercept('DELETE', '/services/mfg/api/usage-events/*').as('deleteEntityRequest');
  });

  afterEach(() => {
    if (usageEvent) {
      cy.authenticatedRequest({
        method: 'DELETE',
        url: `/services/mfg/api/usage-events/${usageEvent.id}`,
      }).then(() => {
        usageEvent = undefined;
      });
    }
  });

  it('UsageEvents menu should load UsageEvents page', () => {
    cy.visit('/');
    cy.clickOnEntityMenuItem('mfg/usage-event');
    cy.wait('@entitiesRequest').then(({ response }) => {
      if (response?.body.length === 0) {
        cy.get(entityTableSelector).should('not.exist');
      } else {
        cy.get(entityTableSelector).should('exist');
      }
    });
    cy.getEntityHeading('UsageEvent').should('exist');
    cy.location('pathname').should('eq', usageEventPageUrl);
  });

  describe('UsageEvent page', () => {
    it('should have translated page title', () => {
      cy.visit(usageEventPageUrl);
      cy.getEntityHeading('UsageEvent').should('not.contain', 'mfgApp.mfgUsageEvent.home.title');
    });

    describe('create button click', () => {
      beforeEach(() => {
        cy.visit(usageEventPageUrl);
        cy.wait('@entitiesRequest');
      });

      it('should load create UsageEvent page', () => {
        cy.get(entityCreateButtonSelector).click();
        cy.location('pathname').should('eq', `${usageEventPageUrl}/new`);
        cy.getEntityCreateUpdateHeading('UsageEvent');
        cy.get(entityCreateSaveButtonSelector).should('exist');
        cy.get(entityCreateCancelButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', usageEventPageUrl);
      });
    });

    describe('with existing value', () => {
      beforeEach(() => {
        cy.authenticatedRequest({
          method: 'POST',
          url: '/services/mfg/api/usage-events',
          body: usageEventSample,
        }).then(({ body }) => {
          usageEvent = body;

          cy.intercept(
            {
              method: 'GET',
              url: '/services/mfg/api/usage-events+(?*|)',
              times: 1,
            },
            {
              statusCode: 200,
              headers: {
                link: '<http://localhost/services/mfg/api/usage-events?page=0&size=20>; rel="last",<http://localhost/services/mfg/api/usage-events?page=0&size=20>; rel="first"',
              },
              body: [usageEvent],
            },
          ).as('entitiesRequestInternal');
        });

        cy.visit(usageEventPageUrl);

        cy.wait('@entitiesRequestInternal');
      });

      it('detail button click should load details UsageEvent page', () => {
        cy.get(entityDetailsButtonSelector).first().click();
        cy.getEntityDetailsHeading('usageEvent');
        cy.get(entityDetailsBackButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', usageEventPageUrl);
      });

      it('edit button click should load edit UsageEvent page and go back', () => {
        cy.get(entityEditButtonSelector).first().click();
        cy.getEntityCreateUpdateHeading('UsageEvent');
        cy.get(entityCreateSaveButtonSelector).should('exist');
        cy.get(entityCreateCancelButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', usageEventPageUrl);
      });

      it('edit button click should load edit UsageEvent page and save', () => {
        cy.get(entityEditButtonSelector).first().click();
        cy.getEntityCreateUpdateHeading('UsageEvent');
        cy.get(entityCreateSaveButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', usageEventPageUrl);
      });

      it('last delete button click should delete instance of UsageEvent', () => {
        cy.intercept('GET', '/services/mfg/api/usage-events/*').as('dialogDeleteRequest');
        cy.get(entityDeleteButtonSelector).last().click();
        cy.wait('@dialogDeleteRequest');
        cy.getEntityDeleteDialogHeading('usageEvent').should('exist');
        cy.get(entityConfirmDeleteButtonSelector).click();
        cy.wait('@deleteEntityRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(204);
        });
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', usageEventPageUrl);

        usageEvent = undefined;
      });
    });
  });

  describe('new UsageEvent page', () => {
    beforeEach(() => {
      cy.visit(usageEventPageUrl);
      cy.get(entityCreateButtonSelector).click();
      cy.getEntityCreateUpdateHeading('UsageEvent');
    });

    it('should create an instance of UsageEvent', () => {
      cy.get(`[data-cy="feature"]`).type('recompense');
      cy.get(`[data-cy="feature"]`).should('have.value', 'recompense');

      cy.get(`[data-cy="costUnits"]`).type('27451');
      cy.get(`[data-cy="costUnits"]`).should('have.value', '27451');

      cy.get(`[data-cy="occurredAt"]`).type('2026-12-12T12:18');
      cy.get(`[data-cy="occurredAt"]`).blur();
      cy.get(`[data-cy="occurredAt"]`).should('have.value', '2026-12-12T12:18');

      cy.get(entityCreateSaveButtonSelector).click();

      cy.wait('@postEntityRequest').then(({ response }) => {
        expect(response?.statusCode).to.equal(201);
        usageEvent = response.body;
      });
      cy.wait('@entitiesRequest').then(({ response }) => {
        expect(response?.statusCode).to.equal(200);
      });
      cy.location('pathname').should('eq', usageEventPageUrl);
    });
  });
});
