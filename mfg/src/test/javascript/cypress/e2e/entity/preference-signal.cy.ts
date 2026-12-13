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

describe('PreferenceSignal e2e test', () => {
  const preferenceSignalPageUrl = '/mfg/preference-signal';
  let username: string;
  let password: string;
  const preferenceSignalSample = { userKey: 'um handy stealthily' };

  let preferenceSignal;

  before(() => {
    cy.credentials().then(credentials => {
      ({ username, password } = credentials);
    });
  });

  beforeEach(() => {
    cy.login(username, password);
  });

  beforeEach(() => {
    cy.intercept('GET', '/services/mfg/api/preference-signals+(?*|)').as('entitiesRequest');
    cy.intercept('POST', '/services/mfg/api/preference-signals').as('postEntityRequest');
    cy.intercept('DELETE', '/services/mfg/api/preference-signals/*').as('deleteEntityRequest');
  });

  afterEach(() => {
    if (preferenceSignal) {
      cy.authenticatedRequest({
        method: 'DELETE',
        url: `/services/mfg/api/preference-signals/${preferenceSignal.id}`,
      }).then(() => {
        preferenceSignal = undefined;
      });
    }
  });

  it('PreferenceSignals menu should load PreferenceSignals page', () => {
    cy.visit('/');
    cy.clickOnEntityMenuItem('mfg/preference-signal');
    cy.wait('@entitiesRequest').then(({ response }) => {
      if (response?.body.length === 0) {
        cy.get(entityTableSelector).should('not.exist');
      } else {
        cy.get(entityTableSelector).should('exist');
      }
    });
    cy.getEntityHeading('PreferenceSignal').should('exist');
    cy.location('pathname').should('eq', preferenceSignalPageUrl);
  });

  describe('PreferenceSignal page', () => {
    it('should have translated page title', () => {
      cy.visit(preferenceSignalPageUrl);
      cy.getEntityHeading('PreferenceSignal').should('not.contain', 'mfgApp.mfgPreferenceSignal.home.title');
    });

    describe('create button click', () => {
      beforeEach(() => {
        cy.visit(preferenceSignalPageUrl);
        cy.wait('@entitiesRequest');
      });

      it('should load create PreferenceSignal page', () => {
        cy.get(entityCreateButtonSelector).click();
        cy.location('pathname').should('eq', `${preferenceSignalPageUrl}/new`);
        cy.getEntityCreateUpdateHeading('PreferenceSignal');
        cy.get(entityCreateSaveButtonSelector).should('exist');
        cy.get(entityCreateCancelButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', preferenceSignalPageUrl);
      });
    });

    describe('with existing value', () => {
      beforeEach(() => {
        cy.authenticatedRequest({
          method: 'POST',
          url: '/services/mfg/api/preference-signals',
          body: preferenceSignalSample,
        }).then(({ body }) => {
          preferenceSignal = body;

          cy.intercept(
            {
              method: 'GET',
              url: '/services/mfg/api/preference-signals+(?*|)',
              times: 1,
            },
            {
              statusCode: 200,
              headers: {
                link: '<http://localhost/services/mfg/api/preference-signals?page=0&size=20>; rel="last",<http://localhost/services/mfg/api/preference-signals?page=0&size=20>; rel="first"',
              },
              body: [preferenceSignal],
            },
          ).as('entitiesRequestInternal');
        });

        cy.visit(preferenceSignalPageUrl);

        cy.wait('@entitiesRequestInternal');
      });

      it('detail button click should load details PreferenceSignal page', () => {
        cy.get(entityDetailsButtonSelector).first().click();
        cy.getEntityDetailsHeading('preferenceSignal');
        cy.get(entityDetailsBackButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', preferenceSignalPageUrl);
      });

      it('edit button click should load edit PreferenceSignal page and go back', () => {
        cy.get(entityEditButtonSelector).first().click();
        cy.getEntityCreateUpdateHeading('PreferenceSignal');
        cy.get(entityCreateSaveButtonSelector).should('exist');
        cy.get(entityCreateCancelButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', preferenceSignalPageUrl);
      });

      it('edit button click should load edit PreferenceSignal page and save', () => {
        cy.get(entityEditButtonSelector).first().click();
        cy.getEntityCreateUpdateHeading('PreferenceSignal');
        cy.get(entityCreateSaveButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', preferenceSignalPageUrl);
      });

      it('last delete button click should delete instance of PreferenceSignal', () => {
        cy.intercept('GET', '/services/mfg/api/preference-signals/*').as('dialogDeleteRequest');
        cy.get(entityDeleteButtonSelector).last().click();
        cy.wait('@dialogDeleteRequest');
        cy.getEntityDeleteDialogHeading('preferenceSignal').should('exist');
        cy.get(entityConfirmDeleteButtonSelector).click();
        cy.wait('@deleteEntityRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(204);
        });
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', preferenceSignalPageUrl);

        preferenceSignal = undefined;
      });
    });
  });

  describe('new PreferenceSignal page', () => {
    beforeEach(() => {
      cy.visit(preferenceSignalPageUrl);
      cy.get(entityCreateButtonSelector).click();
      cy.getEntityCreateUpdateHeading('PreferenceSignal');
    });

    it('should create an instance of PreferenceSignal', () => {
      cy.get(`[data-cy="userKey"]`).type('strident grade similar');
      cy.get(`[data-cy="userKey"]`).should('have.value', 'strident grade similar');

      cy.get(`[data-cy="category"]`).select('GROCERY');

      cy.get(`[data-cy="attribute"]`).type('fraudster rosemary but');
      cy.get(`[data-cy="attribute"]`).should('have.value', 'fraudster rosemary but');

      cy.get(`[data-cy="weight"]`).type('30441.52');
      cy.get(`[data-cy="weight"]`).should('have.value', '30441.52');

      cy.get(`[data-cy="updatedAt"]`).type('2026-12-12T05:13');
      cy.get(`[data-cy="updatedAt"]`).blur();
      cy.get(`[data-cy="updatedAt"]`).should('have.value', '2026-12-12T05:13');

      cy.get(entityCreateSaveButtonSelector).click();

      cy.wait('@postEntityRequest').then(({ response }) => {
        expect(response?.statusCode).to.equal(201);
        preferenceSignal = response.body;
      });
      cy.wait('@entitiesRequest').then(({ response }) => {
        expect(response?.statusCode).to.equal(200);
      });
      cy.location('pathname').should('eq', preferenceSignalPageUrl);
    });
  });
});
