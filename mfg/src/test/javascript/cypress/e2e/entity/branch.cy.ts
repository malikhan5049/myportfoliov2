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

describe('Branch e2e test', () => {
  const branchPageUrl = '/mfg/branch';
  let username: string;
  let password: string;
  const branchSample = { city: 'Harrisfield', latitude: 16001.04, longitude: 29842.71 };

  let branch;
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
    // create an instance at the required relationship entity:
    cy.authenticatedRequest({
      method: 'POST',
      url: '/services/mfg/api/merchants',
      body: {
        nameEn: 'now after',
        nameAr: 'outstanding',
        slug: 'across disrespect',
        category: 'SHOPPING',
        logo: 'furthermore till',
        website: 'legend um',
        phone: '753-871-8444 x49988',
        appUrl: 'season',
      },
    }).then(({ body }) => {
      merchant = body;
    });
  });

  beforeEach(() => {
    cy.intercept('GET', '/services/mfg/api/branches+(?*|)').as('entitiesRequest');
    cy.intercept('POST', '/services/mfg/api/branches').as('postEntityRequest');
    cy.intercept('DELETE', '/services/mfg/api/branches/*').as('deleteEntityRequest');
  });

  beforeEach(() => {
    // Simulate relationships api for better performance and reproducibility.
    cy.intercept('GET', '/services/mfg/api/merchants', {
      statusCode: 200,
      body: [merchant],
    });

    cy.intercept('GET', '/services/mfg/api/offers', {
      statusCode: 200,
      body: [],
    });
  });

  afterEach(() => {
    if (branch) {
      cy.authenticatedRequest({
        method: 'DELETE',
        url: `/services/mfg/api/branches/${branch.id}`,
      }).then(() => {
        branch = undefined;
      });
    }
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

  it('Branches menu should load Branches page', () => {
    cy.visit('/');
    cy.clickOnEntityMenuItem('mfg/branch');
    cy.wait('@entitiesRequest').then(({ response }) => {
      if (response?.body.length === 0) {
        cy.get(entityTableSelector).should('not.exist');
      } else {
        cy.get(entityTableSelector).should('exist');
      }
    });
    cy.getEntityHeading('Branch').should('exist');
    cy.location('pathname').should('eq', branchPageUrl);
  });

  describe('Branch page', () => {
    it('should have translated page title', () => {
      cy.visit(branchPageUrl);
      cy.getEntityHeading('Branch').should('not.contain', 'mfgApp.mfgBranch.home.title');
    });

    describe('create button click', () => {
      beforeEach(() => {
        cy.visit(branchPageUrl);
        cy.wait('@entitiesRequest');
      });

      it('should load create Branch page', () => {
        cy.get(entityCreateButtonSelector).click();
        cy.location('pathname').should('eq', `${branchPageUrl}/new`);
        cy.getEntityCreateUpdateHeading('Branch');
        cy.get(entityCreateSaveButtonSelector).should('exist');
        cy.get(entityCreateCancelButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', branchPageUrl);
      });
    });

    describe('with existing value', () => {
      beforeEach(() => {
        cy.authenticatedRequest({
          method: 'POST',
          url: '/services/mfg/api/branches',
          body: {
            ...branchSample,
            merchant,
          },
        }).then(({ body }) => {
          branch = body;

          cy.intercept(
            {
              method: 'GET',
              url: '/services/mfg/api/branches+(?*|)',
              times: 1,
            },
            {
              statusCode: 200,
              headers: {
                link: '<http://localhost/services/mfg/api/branches?page=0&size=20>; rel="last",<http://localhost/services/mfg/api/branches?page=0&size=20>; rel="first"',
              },
              body: [branch],
            },
          ).as('entitiesRequestInternal');
        });

        cy.visit(branchPageUrl);

        cy.wait('@entitiesRequestInternal');
      });

      it('detail button click should load details Branch page', () => {
        cy.get(entityDetailsButtonSelector).first().click();
        cy.getEntityDetailsHeading('branch');
        cy.get(entityDetailsBackButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', branchPageUrl);
      });

      it('edit button click should load edit Branch page and go back', () => {
        cy.get(entityEditButtonSelector).first().click();
        cy.getEntityCreateUpdateHeading('Branch');
        cy.get(entityCreateSaveButtonSelector).should('exist');
        cy.get(entityCreateCancelButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', branchPageUrl);
      });

      it('edit button click should load edit Branch page and save', () => {
        cy.get(entityEditButtonSelector).first().click();
        cy.getEntityCreateUpdateHeading('Branch');
        cy.get(entityCreateSaveButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', branchPageUrl);
      });

      it('last delete button click should delete instance of Branch', () => {
        cy.intercept('GET', '/services/mfg/api/branches/*').as('dialogDeleteRequest');
        cy.get(entityDeleteButtonSelector).last().click();
        cy.wait('@dialogDeleteRequest');
        cy.getEntityDeleteDialogHeading('branch').should('exist');
        cy.get(entityConfirmDeleteButtonSelector).click();
        cy.wait('@deleteEntityRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(204);
        });
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', branchPageUrl);

        branch = undefined;
      });
    });
  });

  describe('new Branch page', () => {
    beforeEach(() => {
      cy.visit(branchPageUrl);
      cy.get(entityCreateButtonSelector).click();
      cy.getEntityCreateUpdateHeading('Branch');
    });

    it('should create an instance of Branch', () => {
      cy.get(`[data-cy="addressEn"]`).type('flawless');
      cy.get(`[data-cy="addressEn"]`).should('have.value', 'flawless');

      cy.get(`[data-cy="addressAr"]`).type('joshingly apropos');
      cy.get(`[data-cy="addressAr"]`).should('have.value', 'joshingly apropos');

      cy.get(`[data-cy="city"]`).type('Aglaeshire');
      cy.get(`[data-cy="city"]`).should('have.value', 'Aglaeshire');

      cy.get(`[data-cy="latitude"]`).type('31431.58');
      cy.get(`[data-cy="latitude"]`).should('have.value', '31431.58');

      cy.get(`[data-cy="longitude"]`).type('27203.6');
      cy.get(`[data-cy="longitude"]`).should('have.value', '27203.6');

      cy.get(`[data-cy="placeId"]`).type('off necklace');
      cy.get(`[data-cy="placeId"]`).should('have.value', 'off necklace');

      cy.get(`[data-cy="hours"]`).type('mmm next');
      cy.get(`[data-cy="hours"]`).should('have.value', 'mmm next');

      cy.get(`[data-cy="verifiedAt"]`).type('2026-12-12T23:50');
      cy.get(`[data-cy="verifiedAt"]`).blur();
      cy.get(`[data-cy="verifiedAt"]`).should('have.value', '2026-12-12T23:50');

      cy.get(`[data-cy="merchant"]`).select(1);

      cy.get(entityCreateSaveButtonSelector).click();

      cy.wait('@postEntityRequest').then(({ response }) => {
        expect(response?.statusCode).to.equal(201);
        branch = response.body;
      });
      cy.wait('@entitiesRequest').then(({ response }) => {
        expect(response?.statusCode).to.equal(200);
      });
      cy.location('pathname').should('eq', branchPageUrl);
    });
  });
});
