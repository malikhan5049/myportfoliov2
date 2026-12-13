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

describe('SaleSeason e2e test', () => {
  const saleSeasonPageUrl = '/mfg/sale-season';
  let username: string;
  let password: string;
  const saleSeasonSample = { key: 'oof premeditation elevation' };

  let saleSeason;

  before(() => {
    cy.credentials().then(credentials => {
      ({ username, password } = credentials);
    });
  });

  beforeEach(() => {
    cy.login(username, password);
  });

  beforeEach(() => {
    cy.intercept('GET', '/services/mfg/api/sale-seasons+(?*|)').as('entitiesRequest');
    cy.intercept('POST', '/services/mfg/api/sale-seasons').as('postEntityRequest');
    cy.intercept('DELETE', '/services/mfg/api/sale-seasons/*').as('deleteEntityRequest');
  });

  afterEach(() => {
    if (saleSeason) {
      cy.authenticatedRequest({
        method: 'DELETE',
        url: `/services/mfg/api/sale-seasons/${saleSeason.id}`,
      }).then(() => {
        saleSeason = undefined;
      });
    }
  });

  it('SaleSeasons menu should load SaleSeasons page', () => {
    cy.visit('/');
    cy.clickOnEntityMenuItem('mfg/sale-season');
    cy.wait('@entitiesRequest').then(({ response }) => {
      if (response?.body.length === 0) {
        cy.get(entityTableSelector).should('not.exist');
      } else {
        cy.get(entityTableSelector).should('exist');
      }
    });
    cy.getEntityHeading('SaleSeason').should('exist');
    cy.location('pathname').should('eq', saleSeasonPageUrl);
  });

  describe('SaleSeason page', () => {
    it('should have translated page title', () => {
      cy.visit(saleSeasonPageUrl);
      cy.getEntityHeading('SaleSeason').should('not.contain', 'mfgApp.mfgSaleSeason.home.title');
    });

    describe('create button click', () => {
      beforeEach(() => {
        cy.visit(saleSeasonPageUrl);
        cy.wait('@entitiesRequest');
      });

      it('should load create SaleSeason page', () => {
        cy.get(entityCreateButtonSelector).click();
        cy.location('pathname').should('eq', `${saleSeasonPageUrl}/new`);
        cy.getEntityCreateUpdateHeading('SaleSeason');
        cy.get(entityCreateSaveButtonSelector).should('exist');
        cy.get(entityCreateCancelButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', saleSeasonPageUrl);
      });
    });

    describe('with existing value', () => {
      beforeEach(() => {
        cy.authenticatedRequest({
          method: 'POST',
          url: '/services/mfg/api/sale-seasons',
          body: saleSeasonSample,
        }).then(({ body }) => {
          saleSeason = body;

          cy.intercept(
            {
              method: 'GET',
              url: '/services/mfg/api/sale-seasons+(?*|)',
              times: 1,
            },
            {
              statusCode: 200,
              headers: {
                link: '<http://localhost/services/mfg/api/sale-seasons?page=0&size=20>; rel="last",<http://localhost/services/mfg/api/sale-seasons?page=0&size=20>; rel="first"',
              },
              body: [saleSeason],
            },
          ).as('entitiesRequestInternal');
        });

        cy.visit(saleSeasonPageUrl);

        cy.wait('@entitiesRequestInternal');
      });

      it('detail button click should load details SaleSeason page', () => {
        cy.get(entityDetailsButtonSelector).first().click();
        cy.getEntityDetailsHeading('saleSeason');
        cy.get(entityDetailsBackButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', saleSeasonPageUrl);
      });

      it('edit button click should load edit SaleSeason page and go back', () => {
        cy.get(entityEditButtonSelector).first().click();
        cy.getEntityCreateUpdateHeading('SaleSeason');
        cy.get(entityCreateSaveButtonSelector).should('exist');
        cy.get(entityCreateCancelButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', saleSeasonPageUrl);
      });

      it('edit button click should load edit SaleSeason page and save', () => {
        cy.get(entityEditButtonSelector).first().click();
        cy.getEntityCreateUpdateHeading('SaleSeason');
        cy.get(entityCreateSaveButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', saleSeasonPageUrl);
      });

      it('last delete button click should delete instance of SaleSeason', () => {
        cy.intercept('GET', '/services/mfg/api/sale-seasons/*').as('dialogDeleteRequest');
        cy.get(entityDeleteButtonSelector).last().click();
        cy.wait('@dialogDeleteRequest');
        cy.getEntityDeleteDialogHeading('saleSeason').should('exist');
        cy.get(entityConfirmDeleteButtonSelector).click();
        cy.wait('@deleteEntityRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(204);
        });
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', saleSeasonPageUrl);

        saleSeason = undefined;
      });
    });
  });

  describe('new SaleSeason page', () => {
    beforeEach(() => {
      cy.visit(saleSeasonPageUrl);
      cy.get(entityCreateButtonSelector).click();
      cy.getEntityCreateUpdateHeading('SaleSeason');
    });

    it('should create an instance of SaleSeason', () => {
      cy.get(`[data-cy="key"]`).type('motivate');
      cy.get(`[data-cy="key"]`).should('have.value', 'motivate');

      cy.get(`[data-cy="nameEn"]`).type('faithfully however');
      cy.get(`[data-cy="nameEn"]`).should('have.value', 'faithfully however');

      cy.get(`[data-cy="nameAr"]`).type('for');
      cy.get(`[data-cy="nameAr"]`).should('have.value', 'for');

      cy.get(`[data-cy="startDate"]`).type('2026-12-12');
      cy.get(`[data-cy="startDate"]`).blur();
      cy.get(`[data-cy="startDate"]`).should('have.value', '2026-12-12');

      cy.get(`[data-cy="endDate"]`).type('2026-12-12');
      cy.get(`[data-cy="endDate"]`).blur();
      cy.get(`[data-cy="endDate"]`).should('have.value', '2026-12-12');

      cy.get(`[data-cy="region"]`).type('near swordfish that');
      cy.get(`[data-cy="region"]`).should('have.value', 'near swordfish that');

      cy.get(entityCreateSaveButtonSelector).click();

      cy.wait('@postEntityRequest').then(({ response }) => {
        expect(response?.statusCode).to.equal(201);
        saleSeason = response.body;
      });
      cy.wait('@entitiesRequest').then(({ response }) => {
        expect(response?.statusCode).to.equal(200);
      });
      cy.location('pathname').should('eq', saleSeasonPageUrl);
    });
  });
});
