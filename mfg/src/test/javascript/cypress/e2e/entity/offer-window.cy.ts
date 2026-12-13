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

describe('OfferWindow e2e test', () => {
  const offerWindowPageUrl = '/mfg/offer-window';
  let username: string;
  let password: string;
  // const offerWindowSample = {};

  let offerWindow;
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
      body: {"offerKey":"mmm profuse absentmindedly","titleEn":"unlike unfortunately ski","titleAr":"possession compete","summaryEn":"suspiciously indeed why","summaryAr":"than remorseful","channel":"IN_STORE","category":"DINING","condition":"REFURBISHED","price":20749.26,"originalPrice":14566.49,"currency":"whether","externalId":"handle brown","status":"WITHDRAWN","sourceTier":"AFFILIATE","sourceUrl":"ridge bruised aw","lastVerifiedAt":"2026-12-12T10:09:25.073Z","confidence":"MEDIUM","deepLink":"towards","flyerUrl":"eek stock insignificant","flyerPages":25794},
    }).then(({ body }) => {
      offer = body;
    });
  });
   */

  beforeEach(() => {
    cy.intercept('GET', '/services/mfg/api/offer-windows+(?*|)').as('entitiesRequest');
    cy.intercept('POST', '/services/mfg/api/offer-windows').as('postEntityRequest');
    cy.intercept('DELETE', '/services/mfg/api/offer-windows/*').as('deleteEntityRequest');
  });

  /* Disabled due to incompatibility
  beforeEach(() => {
    // Simulate relationships api for better performance and reproducibility.
    cy.intercept('GET', '/services/mfg/api/offers', {
      statusCode: 200,
      body: [offer],
    });

  });
   */

  afterEach(() => {
    if (offerWindow) {
      cy.authenticatedRequest({
        method: 'DELETE',
        url: `/services/mfg/api/offer-windows/${offerWindow.id}`,
      }).then(() => {
        offerWindow = undefined;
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

  it('OfferWindows menu should load OfferWindows page', () => {
    cy.visit('/');
    cy.clickOnEntityMenuItem('mfg/offer-window');
    cy.wait('@entitiesRequest').then(({ response }) => {
      if (response?.body.length === 0) {
        cy.get(entityTableSelector).should('not.exist');
      } else {
        cy.get(entityTableSelector).should('exist');
      }
    });
    cy.getEntityHeading('OfferWindow').should('exist');
    cy.location('pathname').should('eq', offerWindowPageUrl);
  });

  describe('OfferWindow page', () => {
    it('should have translated page title', () => {
      cy.visit(offerWindowPageUrl);
      cy.getEntityHeading('OfferWindow').should('not.contain', 'mfgApp.mfgOfferWindow.home.title');
    });

    describe('create button click', () => {
      beforeEach(() => {
        cy.visit(offerWindowPageUrl);
        cy.wait('@entitiesRequest');
      });

      it('should load create OfferWindow page', () => {
        cy.get(entityCreateButtonSelector).click();
        cy.location('pathname').should('eq', `${offerWindowPageUrl}/new`);
        cy.getEntityCreateUpdateHeading('OfferWindow');
        cy.get(entityCreateSaveButtonSelector).should('exist');
        cy.get(entityCreateCancelButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', offerWindowPageUrl);
      });
    });

    describe('with existing value', () => {
      /* Disabled due to incompatibility
      beforeEach(() => {
        cy.authenticatedRequest({
          method: 'POST',
          url: '/services/mfg/api/offer-windows',
          body: {
            ...offerWindowSample,
            offer: offer,
          },
        }).then(({ body }) => {
          offerWindow = body;

          cy.intercept(
            {
              method: 'GET',
              url: '/services/mfg/api/offer-windows+(?*|)',
              times: 1,
            },
            {
              statusCode: 200,
              headers: {
                link: '<http://localhost/services/mfg/api/offer-windows?page=0&size=20>; rel="last",<http://localhost/services/mfg/api/offer-windows?page=0&size=20>; rel="first"',
              },
              body: [offerWindow],
            }
          ).as('entitiesRequestInternal');
        });

        cy.visit(offerWindowPageUrl);

        cy.wait('@entitiesRequestInternal');
      });
       */

      beforeEach(function () {
        cy.visit(offerWindowPageUrl);

        cy.wait('@entitiesRequest').then(({ response }) => {
          if (response?.body.length === 0) {
            this.skip();
          }
        });
      });

      it('detail button click should load details OfferWindow page', () => {
        cy.get(entityDetailsButtonSelector).first().click();
        cy.getEntityDetailsHeading('offerWindow');
        cy.get(entityDetailsBackButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', offerWindowPageUrl);
      });

      it('edit button click should load edit OfferWindow page and go back', () => {
        cy.get(entityEditButtonSelector).first().click();
        cy.getEntityCreateUpdateHeading('OfferWindow');
        cy.get(entityCreateSaveButtonSelector).should('exist');
        cy.get(entityCreateCancelButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', offerWindowPageUrl);
      });

      it('edit button click should load edit OfferWindow page and save', () => {
        cy.get(entityEditButtonSelector).first().click();
        cy.getEntityCreateUpdateHeading('OfferWindow');
        cy.get(entityCreateSaveButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', offerWindowPageUrl);
      });

      // Reason: cannot create a required entity with relationship with required relationships.
      it.skip('last delete button click should delete instance of OfferWindow', () => {
        cy.intercept('GET', '/services/mfg/api/offer-windows/*').as('dialogDeleteRequest');
        cy.get(entityDeleteButtonSelector).last().click();
        cy.wait('@dialogDeleteRequest');
        cy.getEntityDeleteDialogHeading('offerWindow').should('exist');
        cy.get(entityConfirmDeleteButtonSelector).click();
        cy.wait('@deleteEntityRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(204);
        });
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', offerWindowPageUrl);

        offerWindow = undefined;
      });
    });
  });

  describe('new OfferWindow page', () => {
    beforeEach(() => {
      cy.visit(offerWindowPageUrl);
      cy.get(entityCreateButtonSelector).click();
      cy.getEntityCreateUpdateHeading('OfferWindow');
    });

    // Reason: cannot create a required entity with relationship with required relationships.
    it.skip('should create an instance of OfferWindow', () => {
      cy.get(`[data-cy="validFrom"]`).type('2026-12-12T03:47');
      cy.get(`[data-cy="validFrom"]`).blur();
      cy.get(`[data-cy="validFrom"]`).should('have.value', '2026-12-12T03:47');

      cy.get(`[data-cy="validTo"]`).type('2026-12-12T18:27');
      cy.get(`[data-cy="validTo"]`).blur();
      cy.get(`[data-cy="validTo"]`).should('have.value', '2026-12-12T18:27');

      cy.get(`[data-cy="daysOfWeek"]`).type('natural');
      cy.get(`[data-cy="daysOfWeek"]`).should('have.value', 'natural');

      cy.get(`[data-cy="startTime"]`).type('21:44:00');
      cy.get(`[data-cy="startTime"]`).invoke('val').should('match', new RegExp('21:44:00'));

      cy.get(`[data-cy="endTime"]`).type('20:49:00');
      cy.get(`[data-cy="endTime"]`).invoke('val').should('match', new RegExp('20:49:00'));

      cy.get(`[data-cy="timezone"]`).type('patiently archaeology governance');
      cy.get(`[data-cy="timezone"]`).should('have.value', 'patiently archaeology governance');

      cy.get(`[data-cy="offer"]`).select(1);

      cy.get(entityCreateSaveButtonSelector).click();

      cy.wait('@postEntityRequest').then(({ response }) => {
        expect(response?.statusCode).to.equal(201);
        offerWindow = response.body;
      });
      cy.wait('@entitiesRequest').then(({ response }) => {
        expect(response?.statusCode).to.equal(200);
      });
      cy.location('pathname').should('eq', offerWindowPageUrl);
    });
  });
});
