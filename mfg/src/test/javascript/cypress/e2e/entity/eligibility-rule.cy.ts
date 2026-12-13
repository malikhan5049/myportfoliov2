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

describe('EligibilityRule e2e test', () => {
  const eligibilityRulePageUrl = '/mfg/eligibility-rule';
  let username: string;
  let password: string;
  // const eligibilityRuleSample = {"kind":"PROGRAMME"};

  let eligibilityRule;
  // let offer;

  before(() => {
    cy.credentials().then(credentials => {
      ({ username, password } = credentials);
    });
  });

  beforeEach(() => {
    cy.login(username, password);
  });

  /* Disabled due to incompatibility
  beforeEach(() => {
    // create an instance at the required relationship entity:
    cy.authenticatedRequest({
      method: 'POST',
      url: '/services/mfg/api/offers',
      body: {"offerKey":"kowtow","titleEn":"glass","titleAr":"gosh trial","summaryEn":"vengeful","summaryAr":"although","channel":"IN_STORE","category":"SHOPPING","condition":"REFURBISHED","price":9908.25,"originalPrice":22663.46,"currency":"gifted hierarchy","externalId":"amongst apt","status":"WITHDRAWN","sourceTier":"CARD_NETWORK","sourceUrl":"flimsy carnival fooey","lastVerifiedAt":"2026-12-12T17:28:39.327Z","confidence":"MEDIUM","deepLink":"cautiously trim sheepishly","flyerUrl":"within provider","flyerPages":5890},
    }).then(({ body }) => {
      offer = body;
    });
  });
   */

  beforeEach(() => {
    cy.intercept('GET', '/services/mfg/api/eligibility-rules+(?*|)').as('entitiesRequest');
    cy.intercept('POST', '/services/mfg/api/eligibility-rules').as('postEntityRequest');
    cy.intercept('DELETE', '/services/mfg/api/eligibility-rules/*').as('deleteEntityRequest');
  });

  /* Disabled due to incompatibility
  beforeEach(() => {
    // Simulate relationships api for better performance and reproducibility.
    cy.intercept('GET', '/services/mfg/api/offers', {
      statusCode: 200,
      body: [offer],
    });

    cy.intercept('GET', '/services/mfg/api/card-products', {
      statusCode: 200,
      body: [],
    });

    cy.intercept('GET', '/services/mfg/api/membership-programmes', {
      statusCode: 200,
      body: [],
    });

  });
   */

  afterEach(() => {
    if (eligibilityRule) {
      cy.authenticatedRequest({
        method: 'DELETE',
        url: `/services/mfg/api/eligibility-rules/${eligibilityRule.id}`,
      }).then(() => {
        eligibilityRule = undefined;
      });
    }
  });

  /* Disabled due to incompatibility
  afterEach(() => {
    if (offer) {
      cy.authenticatedRequest({
        method: 'DELETE',
        url: `/services/mfg/api/offers/${offer.id}`,
      }).then(() => {
        offer = undefined;
      });
    }
  });
   */

  it('EligibilityRules menu should load EligibilityRules page', () => {
    cy.visit('/');
    cy.clickOnEntityMenuItem('mfg/eligibility-rule');
    cy.wait('@entitiesRequest').then(({ response }) => {
      if (response?.body.length === 0) {
        cy.get(entityTableSelector).should('not.exist');
      } else {
        cy.get(entityTableSelector).should('exist');
      }
    });
    cy.getEntityHeading('EligibilityRule').should('exist');
    cy.location('pathname').should('eq', eligibilityRulePageUrl);
  });

  describe('EligibilityRule page', () => {
    it('should have translated page title', () => {
      cy.visit(eligibilityRulePageUrl);
      cy.getEntityHeading('EligibilityRule').should('not.contain', 'mfgApp.mfgEligibilityRule.home.title');
    });

    describe('create button click', () => {
      beforeEach(() => {
        cy.visit(eligibilityRulePageUrl);
        cy.wait('@entitiesRequest');
      });

      it('should load create EligibilityRule page', () => {
        cy.get(entityCreateButtonSelector).click();
        cy.location('pathname').should('eq', `${eligibilityRulePageUrl}/new`);
        cy.getEntityCreateUpdateHeading('EligibilityRule');
        cy.get(entityCreateSaveButtonSelector).should('exist');
        cy.get(entityCreateCancelButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', eligibilityRulePageUrl);
      });
    });

    describe('with existing value', () => {
      /* Disabled due to incompatibility
      beforeEach(() => {
        cy.authenticatedRequest({
          method: 'POST',
          url: '/services/mfg/api/eligibility-rules',
          body: {
            ...eligibilityRuleSample,
            offer: offer,
          },
        }).then(({ body }) => {
          eligibilityRule = body;

          cy.intercept(
            {
              method: 'GET',
              url: '/services/mfg/api/eligibility-rules+(?*|)',
              times: 1,
            },
            {
              statusCode: 200,
              headers: {
                link: '<http://localhost/services/mfg/api/eligibility-rules?page=0&size=20>; rel="last",<http://localhost/services/mfg/api/eligibility-rules?page=0&size=20>; rel="first"',
              },
              body: [eligibilityRule],
            }
          ).as('entitiesRequestInternal');
        });

        cy.visit(eligibilityRulePageUrl);

        cy.wait('@entitiesRequestInternal');
      });
       */

      beforeEach(function () {
        cy.visit(eligibilityRulePageUrl);

        cy.wait('@entitiesRequest').then(({ response }) => {
          if (response?.body.length === 0) {
            this.skip();
          }
        });
      });

      it('detail button click should load details EligibilityRule page', () => {
        cy.get(entityDetailsButtonSelector).first().click();
        cy.getEntityDetailsHeading('eligibilityRule');
        cy.get(entityDetailsBackButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', eligibilityRulePageUrl);
      });

      it('edit button click should load edit EligibilityRule page and go back', () => {
        cy.get(entityEditButtonSelector).first().click();
        cy.getEntityCreateUpdateHeading('EligibilityRule');
        cy.get(entityCreateSaveButtonSelector).should('exist');
        cy.get(entityCreateCancelButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', eligibilityRulePageUrl);
      });

      it('edit button click should load edit EligibilityRule page and save', () => {
        cy.get(entityEditButtonSelector).first().click();
        cy.getEntityCreateUpdateHeading('EligibilityRule');
        cy.get(entityCreateSaveButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', eligibilityRulePageUrl);
      });

      // Reason: cannot create a required entity with relationship with required relationships.
      it.skip('last delete button click should delete instance of EligibilityRule', () => {
        cy.intercept('GET', '/services/mfg/api/eligibility-rules/*').as('dialogDeleteRequest');
        cy.get(entityDeleteButtonSelector).last().click();
        cy.wait('@dialogDeleteRequest');
        cy.getEntityDeleteDialogHeading('eligibilityRule').should('exist');
        cy.get(entityConfirmDeleteButtonSelector).click();
        cy.wait('@deleteEntityRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(204);
        });
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', eligibilityRulePageUrl);

        eligibilityRule = undefined;
      });
    });
  });

  describe('new EligibilityRule page', () => {
    beforeEach(() => {
      cy.visit(eligibilityRulePageUrl);
      cy.get(entityCreateButtonSelector).click();
      cy.getEntityCreateUpdateHeading('EligibilityRule');
    });

    // Reason: cannot create a required entity with relationship with required relationships.
    it.skip('should create an instance of EligibilityRule', () => {
      cy.get(`[data-cy="kind"]`).select('CARD');

      cy.get(`[data-cy="textEn"]`).type('per gorgeous retention');
      cy.get(`[data-cy="textEn"]`).should('have.value', 'per gorgeous retention');

      cy.get(`[data-cy="textAr"]`).type('finally behind');
      cy.get(`[data-cy="textAr"]`).should('have.value', 'finally behind');

      cy.get(`[data-cy="offer"]`).select(1);

      cy.get(entityCreateSaveButtonSelector).click();

      cy.wait('@postEntityRequest').then(({ response }) => {
        expect(response?.statusCode).to.equal(201);
        eligibilityRule = response.body;
      });
      cy.wait('@entitiesRequest').then(({ response }) => {
        expect(response?.statusCode).to.equal(200);
      });
      cy.location('pathname').should('eq', eligibilityRulePageUrl);
    });
  });
});
