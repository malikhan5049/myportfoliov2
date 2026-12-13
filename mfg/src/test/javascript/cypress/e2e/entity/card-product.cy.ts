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

describe('CardProduct e2e test', () => {
  const cardProductPageUrl = '/mfg/card-product';
  let username: string;
  let password: string;
  const cardProductSample = { issuer: 'softly woot', name: 'glass' };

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
    cy.intercept('GET', '/services/mfg/api/card-products+(?*|)').as('entitiesRequest');
    cy.intercept('POST', '/services/mfg/api/card-products').as('postEntityRequest');
    cy.intercept('DELETE', '/services/mfg/api/card-products/*').as('deleteEntityRequest');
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

  it('CardProducts menu should load CardProducts page', () => {
    cy.visit('/');
    cy.clickOnEntityMenuItem('mfg/card-product');
    cy.wait('@entitiesRequest').then(({ response }) => {
      if (response?.body.length === 0) {
        cy.get(entityTableSelector).should('not.exist');
      } else {
        cy.get(entityTableSelector).should('exist');
      }
    });
    cy.getEntityHeading('CardProduct').should('exist');
    cy.location('pathname').should('eq', cardProductPageUrl);
  });

  describe('CardProduct page', () => {
    it('should have translated page title', () => {
      cy.visit(cardProductPageUrl);
      cy.getEntityHeading('CardProduct').should('not.contain', 'mfgApp.mfgCardProduct.home.title');
    });

    describe('create button click', () => {
      beforeEach(() => {
        cy.visit(cardProductPageUrl);
        cy.wait('@entitiesRequest');
      });

      it('should load create CardProduct page', () => {
        cy.get(entityCreateButtonSelector).click();
        cy.location('pathname').should('eq', `${cardProductPageUrl}/new`);
        cy.getEntityCreateUpdateHeading('CardProduct');
        cy.get(entityCreateSaveButtonSelector).should('exist');
        cy.get(entityCreateCancelButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', cardProductPageUrl);
      });
    });

    describe('with existing value', () => {
      beforeEach(() => {
        cy.authenticatedRequest({
          method: 'POST',
          url: '/services/mfg/api/card-products',
          body: cardProductSample,
        }).then(({ body }) => {
          cardProduct = body;

          cy.intercept(
            {
              method: 'GET',
              url: '/services/mfg/api/card-products+(?*|)',
              times: 1,
            },
            {
              statusCode: 200,
              headers: {
                link: '<http://localhost/services/mfg/api/card-products?page=0&size=20>; rel="last",<http://localhost/services/mfg/api/card-products?page=0&size=20>; rel="first"',
              },
              body: [cardProduct],
            },
          ).as('entitiesRequestInternal');
        });

        cy.visit(cardProductPageUrl);

        cy.wait('@entitiesRequestInternal');
      });

      it('detail button click should load details CardProduct page', () => {
        cy.get(entityDetailsButtonSelector).first().click();
        cy.getEntityDetailsHeading('cardProduct');
        cy.get(entityDetailsBackButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', cardProductPageUrl);
      });

      it('edit button click should load edit CardProduct page and go back', () => {
        cy.get(entityEditButtonSelector).first().click();
        cy.getEntityCreateUpdateHeading('CardProduct');
        cy.get(entityCreateSaveButtonSelector).should('exist');
        cy.get(entityCreateCancelButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', cardProductPageUrl);
      });

      it('edit button click should load edit CardProduct page and save', () => {
        cy.get(entityEditButtonSelector).first().click();
        cy.getEntityCreateUpdateHeading('CardProduct');
        cy.get(entityCreateSaveButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', cardProductPageUrl);
      });

      it('last delete button click should delete instance of CardProduct', () => {
        cy.intercept('GET', '/services/mfg/api/card-products/*').as('dialogDeleteRequest');
        cy.get(entityDeleteButtonSelector).last().click();
        cy.wait('@dialogDeleteRequest');
        cy.getEntityDeleteDialogHeading('cardProduct').should('exist');
        cy.get(entityConfirmDeleteButtonSelector).click();
        cy.wait('@deleteEntityRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(204);
        });
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', cardProductPageUrl);

        cardProduct = undefined;
      });
    });
  });

  describe('new CardProduct page', () => {
    beforeEach(() => {
      cy.visit(cardProductPageUrl);
      cy.get(entityCreateButtonSelector).click();
      cy.getEntityCreateUpdateHeading('CardProduct');
    });

    it('should create an instance of CardProduct', () => {
      cy.get(`[data-cy="issuer"]`).type('ha aboard sign');
      cy.get(`[data-cy="issuer"]`).should('have.value', 'ha aboard sign');

      cy.get(`[data-cy="name"]`).type('executor');
      cy.get(`[data-cy="name"]`).should('have.value', 'executor');

      cy.get(`[data-cy="network"]`).type('excitedly entrench');
      cy.get(`[data-cy="network"]`).should('have.value', 'excitedly entrench');

      cy.get(`[data-cy="type"]`).type('ostrich short-term verbally');
      cy.get(`[data-cy="type"]`).should('have.value', 'ostrich short-term verbally');

      cy.get(`[data-cy="tier"]`).type('strictly');
      cy.get(`[data-cy="tier"]`).should('have.value', 'strictly');

      cy.get(`[data-cy="imageUrl"]`).type('near because beyond');
      cy.get(`[data-cy="imageUrl"]`).should('have.value', 'near because beyond');

      cy.get(entityCreateSaveButtonSelector).click();

      cy.wait('@postEntityRequest').then(({ response }) => {
        expect(response?.statusCode).to.equal(201);
        cardProduct = response.body;
      });
      cy.wait('@entitiesRequest').then(({ response }) => {
        expect(response?.statusCode).to.equal(200);
      });
      cy.location('pathname').should('eq', cardProductPageUrl);
    });
  });
});
