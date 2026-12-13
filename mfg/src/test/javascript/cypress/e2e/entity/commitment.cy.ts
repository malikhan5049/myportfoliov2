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

describe('Commitment e2e test', () => {
  const commitmentPageUrl = '/mfg/commitment';
  let username: string;
  let password: string;
  const commitmentSample = { userKey: 'judgementally steel brr', kind: 'OCCASION' };

  let commitment;

  before(() => {
    cy.credentials().then(credentials => {
      ({ username, password } = credentials);
    });
  });

  beforeEach(() => {
    cy.login(username, password);
  });

  beforeEach(() => {
    cy.intercept('GET', '/services/mfg/api/commitments+(?*|)').as('entitiesRequest');
    cy.intercept('POST', '/services/mfg/api/commitments').as('postEntityRequest');
    cy.intercept('DELETE', '/services/mfg/api/commitments/*').as('deleteEntityRequest');
  });

  afterEach(() => {
    if (commitment) {
      cy.authenticatedRequest({
        method: 'DELETE',
        url: `/services/mfg/api/commitments/${commitment.id}`,
      }).then(() => {
        commitment = undefined;
      });
    }
  });

  it('Commitments menu should load Commitments page', () => {
    cy.visit('/');
    cy.clickOnEntityMenuItem('mfg/commitment');
    cy.wait('@entitiesRequest').then(({ response }) => {
      if (response?.body.length === 0) {
        cy.get(entityTableSelector).should('not.exist');
      } else {
        cy.get(entityTableSelector).should('exist');
      }
    });
    cy.getEntityHeading('Commitment').should('exist');
    cy.location('pathname').should('eq', commitmentPageUrl);
  });

  describe('Commitment page', () => {
    it('should have translated page title', () => {
      cy.visit(commitmentPageUrl);
      cy.getEntityHeading('Commitment').should('not.contain', 'mfgApp.mfgCommitment.home.title');
    });

    describe('create button click', () => {
      beforeEach(() => {
        cy.visit(commitmentPageUrl);
        cy.wait('@entitiesRequest');
      });

      it('should load create Commitment page', () => {
        cy.get(entityCreateButtonSelector).click();
        cy.location('pathname').should('eq', `${commitmentPageUrl}/new`);
        cy.getEntityCreateUpdateHeading('Commitment');
        cy.get(entityCreateSaveButtonSelector).should('exist');
        cy.get(entityCreateCancelButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', commitmentPageUrl);
      });
    });

    describe('with existing value', () => {
      beforeEach(() => {
        cy.authenticatedRequest({
          method: 'POST',
          url: '/services/mfg/api/commitments',
          body: commitmentSample,
        }).then(({ body }) => {
          commitment = body;

          cy.intercept(
            {
              method: 'GET',
              url: '/services/mfg/api/commitments+(?*|)',
              times: 1,
            },
            {
              statusCode: 200,
              headers: {
                link: '<http://localhost/services/mfg/api/commitments?page=0&size=20>; rel="last",<http://localhost/services/mfg/api/commitments?page=0&size=20>; rel="first"',
              },
              body: [commitment],
            },
          ).as('entitiesRequestInternal');
        });

        cy.visit(commitmentPageUrl);

        cy.wait('@entitiesRequestInternal');
      });

      it('detail button click should load details Commitment page', () => {
        cy.get(entityDetailsButtonSelector).first().click();
        cy.getEntityDetailsHeading('commitment');
        cy.get(entityDetailsBackButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', commitmentPageUrl);
      });

      it('edit button click should load edit Commitment page and go back', () => {
        cy.get(entityEditButtonSelector).first().click();
        cy.getEntityCreateUpdateHeading('Commitment');
        cy.get(entityCreateSaveButtonSelector).should('exist');
        cy.get(entityCreateCancelButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', commitmentPageUrl);
      });

      it('edit button click should load edit Commitment page and save', () => {
        cy.get(entityEditButtonSelector).first().click();
        cy.getEntityCreateUpdateHeading('Commitment');
        cy.get(entityCreateSaveButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', commitmentPageUrl);
      });

      it('last delete button click should delete instance of Commitment', () => {
        cy.intercept('GET', '/services/mfg/api/commitments/*').as('dialogDeleteRequest');
        cy.get(entityDeleteButtonSelector).last().click();
        cy.wait('@dialogDeleteRequest');
        cy.getEntityDeleteDialogHeading('commitment').should('exist');
        cy.get(entityConfirmDeleteButtonSelector).click();
        cy.wait('@deleteEntityRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(204);
        });
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', commitmentPageUrl);

        commitment = undefined;
      });
    });
  });

  describe('new Commitment page', () => {
    beforeEach(() => {
      cy.visit(commitmentPageUrl);
      cy.get(entityCreateButtonSelector).click();
      cy.getEntityCreateUpdateHeading('Commitment');
    });

    it('should create an instance of Commitment', () => {
      cy.get(`[data-cy="userKey"]`).type('petticoat hawk');
      cy.get(`[data-cy="userKey"]`).should('have.value', 'petticoat hawk');

      cy.get(`[data-cy="kind"]`).select('OCCASION');

      cy.get(`[data-cy="status"]`).type('adviser meanwhile');
      cy.get(`[data-cy="status"]`).should('have.value', 'adviser meanwhile');

      cy.get(`[data-cy="startsAt"]`).type('2026-12-12T06:54');
      cy.get(`[data-cy="startsAt"]`).blur();
      cy.get(`[data-cy="startsAt"]`).should('have.value', '2026-12-12T06:54');

      cy.get(`[data-cy="deadline"]`).type('2026-12-12T22:14');
      cy.get(`[data-cy="deadline"]`).blur();
      cy.get(`[data-cy="deadline"]`).should('have.value', '2026-12-12T22:14');

      cy.get(`[data-cy="city"]`).type("Lee's Summit");
      cy.get(`[data-cy="city"]`).should('have.value', "Lee's Summit");

      cy.get(`[data-cy="budgetAmount"]`).type('20981.65');
      cy.get(`[data-cy="budgetAmount"]`).should('have.value', '20981.65');

      cy.get(entityCreateSaveButtonSelector).click();

      cy.wait('@postEntityRequest').then(({ response }) => {
        expect(response?.statusCode).to.equal(201);
        commitment = response.body;
      });
      cy.wait('@entitiesRequest').then(({ response }) => {
        expect(response?.statusCode).to.equal(200);
      });
      cy.location('pathname').should('eq', commitmentPageUrl);
    });
  });
});
