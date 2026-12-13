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

describe('Offer e2e test', () => {
  const offerPageUrl = '/mfg/offer';
  let username: string;
  let password: string;
  const offerSample = {
    offerKey: 'uncork to until',
    titleEn: 'sans flood gee',
    channel: 'ONLINE',
    category: 'DINING',
    status: 'ACTIVE',
    sourceTier: 'AFFILIATE',
    sourceUrl: 'er repentant between',
    lastVerifiedAt: '2026-12-13T00:32:29.789Z',
  };

  let offer;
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
        nameEn: 'pointless barring aboard',
        nameAr: 'till commandeer',
        slug: 'while whereas tail',
        category: 'ENTERTAINMENT',
        logo: 'allegation unless even',
        website: 'furthermore quixotic',
        phone: '1-942-500-8061 x75627',
        appUrl: 'yum valuable manage',
      },
    }).then(({ body }) => {
      merchant = body;
    });
  });

  beforeEach(() => {
    cy.intercept('GET', '/services/mfg/api/offers+(?*|)').as('entitiesRequest');
    cy.intercept('POST', '/services/mfg/api/offers').as('postEntityRequest');
    cy.intercept('DELETE', '/services/mfg/api/offers/*').as('deleteEntityRequest');
  });

  beforeEach(() => {
    // Simulate relationships api for better performance and reproducibility.
    cy.intercept('GET', '/services/mfg/api/merchants', {
      statusCode: 200,
      body: [merchant],
    });

    cy.intercept('GET', '/services/mfg/api/branches', {
      statusCode: 200,
      body: [],
    });

    cy.intercept('GET', '/services/mfg/api/offer-windows', {
      statusCode: 200,
      body: [],
    });

    cy.intercept('GET', '/services/mfg/api/eligibility-rules', {
      statusCode: 200,
      body: [],
    });

    cy.intercept('GET', '/services/mfg/api/commitment-items', {
      statusCode: 200,
      body: [],
    });

    cy.intercept('GET', '/services/mfg/api/savings-events', {
      statusCode: 200,
      body: [],
    });
  });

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

  it('Offers menu should load Offers page', () => {
    cy.visit('/');
    cy.clickOnEntityMenuItem('mfg/offer');
    cy.wait('@entitiesRequest').then(({ response }) => {
      if (response?.body.length === 0) {
        cy.get(entityTableSelector).should('not.exist');
      } else {
        cy.get(entityTableSelector).should('exist');
      }
    });
    cy.getEntityHeading('Offer').should('exist');
    cy.location('pathname').should('eq', offerPageUrl);
  });

  describe('Offer page', () => {
    it('should have translated page title', () => {
      cy.visit(offerPageUrl);
      cy.getEntityHeading('Offer').should('not.contain', 'mfgApp.mfgOffer.home.title');
    });

    describe('create button click', () => {
      beforeEach(() => {
        cy.visit(offerPageUrl);
        cy.wait('@entitiesRequest');
      });

      it('should load create Offer page', () => {
        cy.get(entityCreateButtonSelector).click();
        cy.location('pathname').should('eq', `${offerPageUrl}/new`);
        cy.getEntityCreateUpdateHeading('Offer');
        cy.get(entityCreateSaveButtonSelector).should('exist');
        cy.get(entityCreateCancelButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', offerPageUrl);
      });
    });

    describe('with existing value', () => {
      beforeEach(() => {
        cy.authenticatedRequest({
          method: 'POST',
          url: '/services/mfg/api/offers',
          body: {
            ...offerSample,
            merchant,
          },
        }).then(({ body }) => {
          offer = body;

          cy.intercept(
            {
              method: 'GET',
              url: '/services/mfg/api/offers+(?*|)',
              times: 1,
            },
            {
              statusCode: 200,
              headers: {
                link: '<http://localhost/services/mfg/api/offers?page=0&size=20>; rel="last",<http://localhost/services/mfg/api/offers?page=0&size=20>; rel="first"',
              },
              body: [offer],
            },
          ).as('entitiesRequestInternal');
        });

        cy.visit(offerPageUrl);

        cy.wait('@entitiesRequestInternal');
      });

      it('detail button click should load details Offer page', () => {
        cy.get(entityDetailsButtonSelector).first().click();
        cy.getEntityDetailsHeading('offer');
        cy.get(entityDetailsBackButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', offerPageUrl);
      });

      it('edit button click should load edit Offer page and go back', () => {
        cy.get(entityEditButtonSelector).first().click();
        cy.getEntityCreateUpdateHeading('Offer');
        cy.get(entityCreateSaveButtonSelector).should('exist');
        cy.get(entityCreateCancelButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', offerPageUrl);
      });

      it('edit button click should load edit Offer page and save', () => {
        cy.get(entityEditButtonSelector).first().click();
        cy.getEntityCreateUpdateHeading('Offer');
        cy.get(entityCreateSaveButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', offerPageUrl);
      });

      it('last delete button click should delete instance of Offer', () => {
        cy.intercept('GET', '/services/mfg/api/offers/*').as('dialogDeleteRequest');
        cy.get(entityDeleteButtonSelector).last().click();
        cy.wait('@dialogDeleteRequest');
        cy.getEntityDeleteDialogHeading('offer').should('exist');
        cy.get(entityConfirmDeleteButtonSelector).click();
        cy.wait('@deleteEntityRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(204);
        });
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', offerPageUrl);

        offer = undefined;
      });
    });
  });

  describe('new Offer page', () => {
    beforeEach(() => {
      cy.visit(offerPageUrl);
      cy.get(entityCreateButtonSelector).click();
      cy.getEntityCreateUpdateHeading('Offer');
    });

    it('should create an instance of Offer', () => {
      cy.get(`[data-cy="offerKey"]`).type('elementary than');
      cy.get(`[data-cy="offerKey"]`).should('have.value', 'elementary than');

      cy.get(`[data-cy="titleEn"]`).type('outside junior vision');
      cy.get(`[data-cy="titleEn"]`).should('have.value', 'outside junior vision');

      cy.get(`[data-cy="titleAr"]`).type('fraternise');
      cy.get(`[data-cy="titleAr"]`).should('have.value', 'fraternise');

      cy.get(`[data-cy="summaryEn"]`).type('how newsprint honestly');
      cy.get(`[data-cy="summaryEn"]`).should('have.value', 'how newsprint honestly');

      cy.get(`[data-cy="summaryAr"]`).type('strict fake');
      cy.get(`[data-cy="summaryAr"]`).should('have.value', 'strict fake');

      cy.get(`[data-cy="channel"]`).select('ONLINE');

      cy.get(`[data-cy="category"]`).select('GROCERY');

      cy.get(`[data-cy="condition"]`).select('USED');

      cy.get(`[data-cy="price"]`).type('19163.44');
      cy.get(`[data-cy="price"]`).should('have.value', '19163.44');

      cy.get(`[data-cy="originalPrice"]`).type('28741.37');
      cy.get(`[data-cy="originalPrice"]`).should('have.value', '28741.37');

      cy.get(`[data-cy="currency"]`).type('eyeliner asset');
      cy.get(`[data-cy="currency"]`).should('have.value', 'eyeliner asset');

      cy.get(`[data-cy="externalId"]`).type('failing spiteful');
      cy.get(`[data-cy="externalId"]`).should('have.value', 'failing spiteful');

      cy.get(`[data-cy="status"]`).select('ACTIVE');

      cy.get(`[data-cy="sourceTier"]`).select('SEED');

      cy.get(`[data-cy="sourceUrl"]`).type('because');
      cy.get(`[data-cy="sourceUrl"]`).should('have.value', 'because');

      cy.get(`[data-cy="lastVerifiedAt"]`).type('2026-12-13T01:13');
      cy.get(`[data-cy="lastVerifiedAt"]`).blur();
      cy.get(`[data-cy="lastVerifiedAt"]`).should('have.value', '2026-12-13T01:13');

      cy.get(`[data-cy="confidence"]`).select('MEDIUM');

      cy.get(`[data-cy="deepLink"]`).type('partial');
      cy.get(`[data-cy="deepLink"]`).should('have.value', 'partial');

      cy.get(`[data-cy="flyerUrl"]`).type('beside');
      cy.get(`[data-cy="flyerUrl"]`).should('have.value', 'beside');

      cy.get(`[data-cy="flyerPages"]`).type('17822');
      cy.get(`[data-cy="flyerPages"]`).should('have.value', '17822');

      cy.get(`[data-cy="merchant"]`).select(1);

      cy.get(entityCreateSaveButtonSelector).click();

      cy.wait('@postEntityRequest').then(({ response }) => {
        expect(response?.statusCode).to.equal(201);
        offer = response.body;
      });
      cy.wait('@entitiesRequest').then(({ response }) => {
        expect(response?.statusCode).to.equal(200);
      });
      cy.location('pathname').should('eq', offerPageUrl);
    });
  });
});
