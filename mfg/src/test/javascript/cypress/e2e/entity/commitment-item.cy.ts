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

describe('CommitmentItem e2e test', () => {
  const commitmentItemPageUrl = '/mfg/commitment-item';
  let username: string;
  let password: string;
  const commitmentItemSample = {};

  let commitmentItem;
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
    // create an instance at the required relationship entity:
    cy.authenticatedRequest({
      method: 'POST',
      url: '/services/mfg/api/commitments',
      body: {
        userKey: 'up',
        kind: 'OCCASION',
        status: 'towards folklore boastfully',
        startsAt: '2026-12-12T21:58:36.321Z',
        deadline: '2026-12-12T19:15:46.111Z',
        city: 'Lewisville',
        budgetAmount: 18768.9,
      },
    }).then(({ body }) => {
      commitment = body;
    });
  });

  beforeEach(() => {
    cy.intercept('GET', '/services/mfg/api/commitment-items+(?*|)').as('entitiesRequest');
    cy.intercept('POST', '/services/mfg/api/commitment-items').as('postEntityRequest');
    cy.intercept('DELETE', '/services/mfg/api/commitment-items/*').as('deleteEntityRequest');
  });

  beforeEach(() => {
    // Simulate relationships api for better performance and reproducibility.
    cy.intercept('GET', '/services/mfg/api/commitments', {
      statusCode: 200,
      body: [commitment],
    });

    cy.intercept('GET', '/services/mfg/api/offers', {
      statusCode: 200,
      body: [],
    });

    cy.intercept('GET', '/services/mfg/api/savings-events', {
      statusCode: 200,
      body: [],
    });
  });

  afterEach(() => {
    if (commitmentItem) {
      cy.authenticatedRequest({
        method: 'DELETE',
        url: `/services/mfg/api/commitment-items/${commitmentItem.id}`,
      }).then(() => {
        commitmentItem = undefined;
      });
    }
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

  it('CommitmentItems menu should load CommitmentItems page', () => {
    cy.visit('/');
    cy.clickOnEntityMenuItem('mfg/commitment-item');
    cy.wait('@entitiesRequest').then(({ response }) => {
      if (response?.body.length === 0) {
        cy.get(entityTableSelector).should('not.exist');
      } else {
        cy.get(entityTableSelector).should('exist');
      }
    });
    cy.getEntityHeading('CommitmentItem').should('exist');
    cy.location('pathname').should('eq', commitmentItemPageUrl);
  });

  describe('CommitmentItem page', () => {
    it('should have translated page title', () => {
      cy.visit(commitmentItemPageUrl);
      cy.getEntityHeading('CommitmentItem').should('not.contain', 'mfgApp.mfgCommitmentItem.home.title');
    });

    describe('create button click', () => {
      beforeEach(() => {
        cy.visit(commitmentItemPageUrl);
        cy.wait('@entitiesRequest');
      });

      it('should load create CommitmentItem page', () => {
        cy.get(entityCreateButtonSelector).click();
        cy.location('pathname').should('eq', `${commitmentItemPageUrl}/new`);
        cy.getEntityCreateUpdateHeading('CommitmentItem');
        cy.get(entityCreateSaveButtonSelector).should('exist');
        cy.get(entityCreateCancelButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', commitmentItemPageUrl);
      });
    });

    describe('with existing value', () => {
      beforeEach(() => {
        cy.authenticatedRequest({
          method: 'POST',
          url: '/services/mfg/api/commitment-items',
          body: {
            ...commitmentItemSample,
            commitment,
          },
        }).then(({ body }) => {
          commitmentItem = body;

          cy.intercept(
            {
              method: 'GET',
              url: '/services/mfg/api/commitment-items+(?*|)',
              times: 1,
            },
            {
              statusCode: 200,
              headers: {
                link: '<http://localhost/services/mfg/api/commitment-items?page=0&size=20>; rel="last",<http://localhost/services/mfg/api/commitment-items?page=0&size=20>; rel="first"',
              },
              body: [commitmentItem],
            },
          ).as('entitiesRequestInternal');
        });

        cy.visit(commitmentItemPageUrl);

        cy.wait('@entitiesRequestInternal');
      });

      it('detail button click should load details CommitmentItem page', () => {
        cy.get(entityDetailsButtonSelector).first().click();
        cy.getEntityDetailsHeading('commitmentItem');
        cy.get(entityDetailsBackButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', commitmentItemPageUrl);
      });

      it('edit button click should load edit CommitmentItem page and go back', () => {
        cy.get(entityEditButtonSelector).first().click();
        cy.getEntityCreateUpdateHeading('CommitmentItem');
        cy.get(entityCreateSaveButtonSelector).should('exist');
        cy.get(entityCreateCancelButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', commitmentItemPageUrl);
      });

      it('edit button click should load edit CommitmentItem page and save', () => {
        cy.get(entityEditButtonSelector).first().click();
        cy.getEntityCreateUpdateHeading('CommitmentItem');
        cy.get(entityCreateSaveButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', commitmentItemPageUrl);
      });

      it('last delete button click should delete instance of CommitmentItem', () => {
        cy.intercept('GET', '/services/mfg/api/commitment-items/*').as('dialogDeleteRequest');
        cy.get(entityDeleteButtonSelector).last().click();
        cy.wait('@dialogDeleteRequest');
        cy.getEntityDeleteDialogHeading('commitmentItem').should('exist');
        cy.get(entityConfirmDeleteButtonSelector).click();
        cy.wait('@deleteEntityRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(204);
        });
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', commitmentItemPageUrl);

        commitmentItem = undefined;
      });
    });
  });

  describe('new CommitmentItem page', () => {
    beforeEach(() => {
      cy.visit(commitmentItemPageUrl);
      cy.get(entityCreateButtonSelector).click();
      cy.getEntityCreateUpdateHeading('CommitmentItem');
    });

    it('should create an instance of CommitmentItem', () => {
      cy.get(`[data-cy="plannedAmount"]`).type('485.84');
      cy.get(`[data-cy="plannedAmount"]`).should('have.value', '485.84');

      cy.get(`[data-cy="outcome"]`).type('good-natured laughter');
      cy.get(`[data-cy="outcome"]`).should('have.value', 'good-natured laughter');

      cy.get(`[data-cy="resolvedAt"]`).type('2026-12-12T06:42');
      cy.get(`[data-cy="resolvedAt"]`).blur();
      cy.get(`[data-cy="resolvedAt"]`).should('have.value', '2026-12-12T06:42');

      cy.get(`[data-cy="commitment"]`).select(1);

      cy.get(entityCreateSaveButtonSelector).click();

      cy.wait('@postEntityRequest').then(({ response }) => {
        expect(response?.statusCode).to.equal(201);
        commitmentItem = response.body;
      });
      cy.wait('@entitiesRequest').then(({ response }) => {
        expect(response?.statusCode).to.equal(200);
      });
      cy.location('pathname').should('eq', commitmentItemPageUrl);
    });
  });
});
