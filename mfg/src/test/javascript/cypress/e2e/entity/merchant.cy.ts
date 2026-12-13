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

describe('Merchant e2e test', () => {
  const merchantPageUrl = '/mfg/merchant';
  let username: string;
  let password: string;
  const merchantSample = { nameEn: 'deny rationale', slug: 'glossy loaf past', category: 'ENTERTAINMENT' };

  let merchant;

  before(() => {
    cy.credentials().then(credentials => {
      ({ username, password } = credentials);
    });
  });

  beforeEach(() => {
    cy.login(username, password);
  });

  beforeEach(() => {
    cy.intercept('GET', '/services/mfg/api/merchants+(?*|)').as('entitiesRequest');
    cy.intercept('POST', '/services/mfg/api/merchants').as('postEntityRequest');
    cy.intercept('DELETE', '/services/mfg/api/merchants/*').as('deleteEntityRequest');
  });

  afterEach(() => {
    if (merchant) {
      cy.authenticatedRequest({
        method: 'DELETE',
        url: `/services/mfg/api/merchants/${merchant.id}`,
      }).then(() => {
        merchant = undefined;
      });
    }
  });

  it('Merchants menu should load Merchants page', () => {
    cy.visit('/');
    cy.clickOnEntityMenuItem('mfg/merchant');
    cy.wait('@entitiesRequest').then(({ response }) => {
      if (response?.body.length === 0) {
        cy.get(entityTableSelector).should('not.exist');
      } else {
        cy.get(entityTableSelector).should('exist');
      }
    });
    cy.getEntityHeading('Merchant').should('exist');
    cy.location('pathname').should('eq', merchantPageUrl);
  });

  describe('Merchant page', () => {
    it('should have translated page title', () => {
      cy.visit(merchantPageUrl);
      cy.getEntityHeading('Merchant').should('not.contain', 'mfgApp.mfgMerchant.home.title');
    });

    describe('create button click', () => {
      beforeEach(() => {
        cy.visit(merchantPageUrl);
        cy.wait('@entitiesRequest');
      });

      it('should load create Merchant page', () => {
        cy.get(entityCreateButtonSelector).click();
        cy.location('pathname').should('eq', `${merchantPageUrl}/new`);
        cy.getEntityCreateUpdateHeading('Merchant');
        cy.get(entityCreateSaveButtonSelector).should('exist');
        cy.get(entityCreateCancelButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', merchantPageUrl);
      });
    });

    describe('with existing value', () => {
      beforeEach(() => {
        cy.authenticatedRequest({
          method: 'POST',
          url: '/services/mfg/api/merchants',
          body: merchantSample,
        }).then(({ body }) => {
          merchant = body;

          cy.intercept(
            {
              method: 'GET',
              url: '/services/mfg/api/merchants+(?*|)',
              times: 1,
            },
            {
              statusCode: 200,
              headers: {
                link: '<http://localhost/services/mfg/api/merchants?page=0&size=20>; rel="last",<http://localhost/services/mfg/api/merchants?page=0&size=20>; rel="first"',
              },
              body: [merchant],
            },
          ).as('entitiesRequestInternal');
        });

        cy.visit(merchantPageUrl);

        cy.wait('@entitiesRequestInternal');
      });

      it('detail button click should load details Merchant page', () => {
        cy.get(entityDetailsButtonSelector).first().click();
        cy.getEntityDetailsHeading('merchant');
        cy.get(entityDetailsBackButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', merchantPageUrl);
      });

      it('edit button click should load edit Merchant page and go back', () => {
        cy.get(entityEditButtonSelector).first().click();
        cy.getEntityCreateUpdateHeading('Merchant');
        cy.get(entityCreateSaveButtonSelector).should('exist');
        cy.get(entityCreateCancelButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', merchantPageUrl);
      });

      it('edit button click should load edit Merchant page and save', () => {
        cy.get(entityEditButtonSelector).first().click();
        cy.getEntityCreateUpdateHeading('Merchant');
        cy.get(entityCreateSaveButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', merchantPageUrl);
      });

      it('last delete button click should delete instance of Merchant', () => {
        cy.intercept('GET', '/services/mfg/api/merchants/*').as('dialogDeleteRequest');
        cy.get(entityDeleteButtonSelector).last().click();
        cy.wait('@dialogDeleteRequest');
        cy.getEntityDeleteDialogHeading('merchant').should('exist');
        cy.get(entityConfirmDeleteButtonSelector).click();
        cy.wait('@deleteEntityRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(204);
        });
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', merchantPageUrl);

        merchant = undefined;
      });
    });
  });

  describe('new Merchant page', () => {
    beforeEach(() => {
      cy.visit(merchantPageUrl);
      cy.get(entityCreateButtonSelector).click();
      cy.getEntityCreateUpdateHeading('Merchant');
    });

    it('should create an instance of Merchant', () => {
      cy.get(`[data-cy="nameEn"]`).type('more phooey');
      cy.get(`[data-cy="nameEn"]`).should('have.value', 'more phooey');

      cy.get(`[data-cy="nameAr"]`).type('cheerfully whoa');
      cy.get(`[data-cy="nameAr"]`).should('have.value', 'cheerfully whoa');

      cy.get(`[data-cy="slug"]`).type('drat treble');
      cy.get(`[data-cy="slug"]`).should('have.value', 'drat treble');

      cy.get(`[data-cy="category"]`).select('ENTERTAINMENT');

      cy.get(`[data-cy="logo"]`).type('justly');
      cy.get(`[data-cy="logo"]`).should('have.value', 'justly');

      cy.get(`[data-cy="website"]`).type('illustrious via gah');
      cy.get(`[data-cy="website"]`).should('have.value', 'illustrious via gah');

      cy.get(`[data-cy="phone"]`).type('1-779-215-8923');
      cy.get(`[data-cy="phone"]`).should('have.value', '1-779-215-8923');

      cy.get(`[data-cy="appUrl"]`).type('fragrant');
      cy.get(`[data-cy="appUrl"]`).should('have.value', 'fragrant');

      cy.get(entityCreateSaveButtonSelector).click();

      cy.wait('@postEntityRequest').then(({ response }) => {
        expect(response?.statusCode).to.equal(201);
        merchant = response.body;
      });
      cy.wait('@entitiesRequest').then(({ response }) => {
        expect(response?.statusCode).to.equal(200);
      });
      cy.location('pathname').should('eq', merchantPageUrl);
    });
  });
});
