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

describe('UserCard e2e test', () => {
  const userCardPageUrl = '/mfg/user-card';
  let username: string;
  let password: string;
  const userCardSample = { userKey: 'proud finger' };

  let userCard;
  let cardProduct;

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
      url: '/services/mfg/api/card-products',
      body: {
        issuer: 'corner boo instead',
        name: 'not fooey',
        network: 'opposite of',
        type: 'zowie beside',
        tier: 'boo duh through',
        imageUrl: 'vice after',
      },
    }).then(({ body }) => {
      cardProduct = body;
    });
  });

  beforeEach(() => {
    cy.intercept('GET', '/services/mfg/api/user-cards+(?*|)').as('entitiesRequest');
    cy.intercept('POST', '/services/mfg/api/user-cards').as('postEntityRequest');
    cy.intercept('DELETE', '/services/mfg/api/user-cards/*').as('deleteEntityRequest');
  });

  beforeEach(() => {
    // Simulate relationships api for better performance and reproducibility.
    cy.intercept('GET', '/services/mfg/api/card-products', {
      statusCode: 200,
      body: [cardProduct],
    });
  });

  afterEach(() => {
    if (userCard) {
      cy.authenticatedRequest({
        method: 'DELETE',
        url: `/services/mfg/api/user-cards/${userCard.id}`,
      }).then(() => {
        userCard = undefined;
      });
    }
  });

  afterEach(() => {
    if (cardProduct) {
      cy.authenticatedRequest({
        method: 'DELETE',
        url: `/services/mfg/api/card-products/${cardProduct.id}`,
      }).then(() => {
        cardProduct = undefined;
      });
    }
  });

  it('UserCards menu should load UserCards page', () => {
    cy.visit('/');
    cy.clickOnEntityMenuItem('mfg/user-card');
    cy.wait('@entitiesRequest').then(({ response }) => {
      if (response?.body.length === 0) {
        cy.get(entityTableSelector).should('not.exist');
      } else {
        cy.get(entityTableSelector).should('exist');
      }
    });
    cy.getEntityHeading('UserCard').should('exist');
    cy.location('pathname').should('eq', userCardPageUrl);
  });

  describe('UserCard page', () => {
    it('should have translated page title', () => {
      cy.visit(userCardPageUrl);
      cy.getEntityHeading('UserCard').should('not.contain', 'mfgApp.mfgUserCard.home.title');
    });

    describe('create button click', () => {
      beforeEach(() => {
        cy.visit(userCardPageUrl);
        cy.wait('@entitiesRequest');
      });

      it('should load create UserCard page', () => {
        cy.get(entityCreateButtonSelector).click();
        cy.location('pathname').should('eq', `${userCardPageUrl}/new`);
        cy.getEntityCreateUpdateHeading('UserCard');
        cy.get(entityCreateSaveButtonSelector).should('exist');
        cy.get(entityCreateCancelButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', userCardPageUrl);
      });
    });

    describe('with existing value', () => {
      beforeEach(() => {
        cy.authenticatedRequest({
          method: 'POST',
          url: '/services/mfg/api/user-cards',
          body: {
            ...userCardSample,
            cardProduct,
          },
        }).then(({ body }) => {
          userCard = body;

          cy.intercept(
            {
              method: 'GET',
              url: '/services/mfg/api/user-cards+(?*|)',
              times: 1,
            },
            {
              statusCode: 200,
              headers: {
                link: '<http://localhost/services/mfg/api/user-cards?page=0&size=20>; rel="last",<http://localhost/services/mfg/api/user-cards?page=0&size=20>; rel="first"',
              },
              body: [userCard],
            },
          ).as('entitiesRequestInternal');
        });

        cy.visit(userCardPageUrl);

        cy.wait('@entitiesRequestInternal');
      });

      it('detail button click should load details UserCard page', () => {
        cy.get(entityDetailsButtonSelector).first().click();
        cy.getEntityDetailsHeading('userCard');
        cy.get(entityDetailsBackButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', userCardPageUrl);
      });

      it('edit button click should load edit UserCard page and go back', () => {
        cy.get(entityEditButtonSelector).first().click();
        cy.getEntityCreateUpdateHeading('UserCard');
        cy.get(entityCreateSaveButtonSelector).should('exist');
        cy.get(entityCreateCancelButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', userCardPageUrl);
      });

      it('edit button click should load edit UserCard page and save', () => {
        cy.get(entityEditButtonSelector).first().click();
        cy.getEntityCreateUpdateHeading('UserCard');
        cy.get(entityCreateSaveButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', userCardPageUrl);
      });

      it('last delete button click should delete instance of UserCard', () => {
        cy.intercept('GET', '/services/mfg/api/user-cards/*').as('dialogDeleteRequest');
        cy.get(entityDeleteButtonSelector).last().click();
        cy.wait('@dialogDeleteRequest');
        cy.getEntityDeleteDialogHeading('userCard').should('exist');
        cy.get(entityConfirmDeleteButtonSelector).click();
        cy.wait('@deleteEntityRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(204);
        });
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', userCardPageUrl);

        userCard = undefined;
      });
    });
  });

  describe('new UserCard page', () => {
    beforeEach(() => {
      cy.visit(userCardPageUrl);
      cy.get(entityCreateButtonSelector).click();
      cy.getEntityCreateUpdateHeading('UserCard');
    });

    it('should create an instance of UserCard', () => {
      cy.get(`[data-cy="userKey"]`).type('mmm pace');
      cy.get(`[data-cy="userKey"]`).should('have.value', 'mmm pace');

      cy.get(`[data-cy="label"]`).type('ravel');
      cy.get(`[data-cy="label"]`).should('have.value', 'ravel');

      cy.get(`[data-cy="cardProduct"]`).select(1);

      cy.get(entityCreateSaveButtonSelector).click();

      cy.wait('@postEntityRequest').then(({ response }) => {
        expect(response?.statusCode).to.equal(201);
        userCard = response.body;
      });
      cy.wait('@entitiesRequest').then(({ response }) => {
        expect(response?.statusCode).to.equal(200);
      });
      cy.location('pathname').should('eq', userCardPageUrl);
    });
  });
});
