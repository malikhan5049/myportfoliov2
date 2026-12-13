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

describe('MembershipProgramme e2e test', () => {
  const membershipProgrammePageUrl = '/mfg/membership-programme';
  let username: string;
  let password: string;
  const membershipProgrammeSample = { name: 'clean egg pleasing' };

  let membershipProgramme;

  before(() => {
    cy.credentials().then(credentials => {
      ({ username, password } = credentials);
    });
  });

  beforeEach(() => {
    cy.login(username, password);
  });

  beforeEach(() => {
    cy.intercept('GET', '/services/mfg/api/membership-programmes+(?*|)').as('entitiesRequest');
    cy.intercept('POST', '/services/mfg/api/membership-programmes').as('postEntityRequest');
    cy.intercept('DELETE', '/services/mfg/api/membership-programmes/*').as('deleteEntityRequest');
  });

  afterEach(() => {
    if (membershipProgramme) {
      cy.authenticatedRequest({
        method: 'DELETE',
        url: `/services/mfg/api/membership-programmes/${membershipProgramme.id}`,
      }).then(() => {
        membershipProgramme = undefined;
      });
    }
  });

  it('MembershipProgrammes menu should load MembershipProgrammes page', () => {
    cy.visit('/');
    cy.clickOnEntityMenuItem('mfg/membership-programme');
    cy.wait('@entitiesRequest').then(({ response }) => {
      if (response?.body.length === 0) {
        cy.get(entityTableSelector).should('not.exist');
      } else {
        cy.get(entityTableSelector).should('exist');
      }
    });
    cy.getEntityHeading('MembershipProgramme').should('exist');
    cy.location('pathname').should('eq', membershipProgrammePageUrl);
  });

  describe('MembershipProgramme page', () => {
    it('should have translated page title', () => {
      cy.visit(membershipProgrammePageUrl);
      cy.getEntityHeading('MembershipProgramme').should('not.contain', 'mfgApp.mfgMembershipProgramme.home.title');
    });

    describe('create button click', () => {
      beforeEach(() => {
        cy.visit(membershipProgrammePageUrl);
        cy.wait('@entitiesRequest');
      });

      it('should load create MembershipProgramme page', () => {
        cy.get(entityCreateButtonSelector).click();
        cy.location('pathname').should('eq', `${membershipProgrammePageUrl}/new`);
        cy.getEntityCreateUpdateHeading('MembershipProgramme');
        cy.get(entityCreateSaveButtonSelector).should('exist');
        cy.get(entityCreateCancelButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', membershipProgrammePageUrl);
      });
    });

    describe('with existing value', () => {
      beforeEach(() => {
        cy.authenticatedRequest({
          method: 'POST',
          url: '/services/mfg/api/membership-programmes',
          body: membershipProgrammeSample,
        }).then(({ body }) => {
          membershipProgramme = body;

          cy.intercept(
            {
              method: 'GET',
              url: '/services/mfg/api/membership-programmes+(?*|)',
              times: 1,
            },
            {
              statusCode: 200,
              headers: {
                link: '<http://localhost/services/mfg/api/membership-programmes?page=0&size=20>; rel="last",<http://localhost/services/mfg/api/membership-programmes?page=0&size=20>; rel="first"',
              },
              body: [membershipProgramme],
            },
          ).as('entitiesRequestInternal');
        });

        cy.visit(membershipProgrammePageUrl);

        cy.wait('@entitiesRequestInternal');
      });

      it('detail button click should load details MembershipProgramme page', () => {
        cy.get(entityDetailsButtonSelector).first().click();
        cy.getEntityDetailsHeading('membershipProgramme');
        cy.get(entityDetailsBackButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', membershipProgrammePageUrl);
      });

      it('edit button click should load edit MembershipProgramme page and go back', () => {
        cy.get(entityEditButtonSelector).first().click();
        cy.getEntityCreateUpdateHeading('MembershipProgramme');
        cy.get(entityCreateSaveButtonSelector).should('exist');
        cy.get(entityCreateCancelButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', membershipProgrammePageUrl);
      });

      it('edit button click should load edit MembershipProgramme page and save', () => {
        cy.get(entityEditButtonSelector).first().click();
        cy.getEntityCreateUpdateHeading('MembershipProgramme');
        cy.get(entityCreateSaveButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', membershipProgrammePageUrl);
      });

      it('last delete button click should delete instance of MembershipProgramme', () => {
        cy.intercept('GET', '/services/mfg/api/membership-programmes/*').as('dialogDeleteRequest');
        cy.get(entityDeleteButtonSelector).last().click();
        cy.wait('@dialogDeleteRequest');
        cy.getEntityDeleteDialogHeading('membershipProgramme').should('exist');
        cy.get(entityConfirmDeleteButtonSelector).click();
        cy.wait('@deleteEntityRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(204);
        });
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', membershipProgrammePageUrl);

        membershipProgramme = undefined;
      });
    });
  });

  describe('new MembershipProgramme page', () => {
    beforeEach(() => {
      cy.visit(membershipProgrammePageUrl);
      cy.get(entityCreateButtonSelector).click();
      cy.getEntityCreateUpdateHeading('MembershipProgramme');
    });

    it('should create an instance of MembershipProgramme', () => {
      cy.get(`[data-cy="name"]`).type('emphasize boohoo marvelous');
      cy.get(`[data-cy="name"]`).should('have.value', 'emphasize boohoo marvelous');

      cy.get(`[data-cy="price"]`).type('17609.85');
      cy.get(`[data-cy="price"]`).should('have.value', '17609.85');

      cy.get(`[data-cy="renewalPeriod"]`).type('blah foolishly mockingly');
      cy.get(`[data-cy="renewalPeriod"]`).should('have.value', 'blah foolishly mockingly');

      cy.get(`[data-cy="affiliateUrl"]`).type('gosh');
      cy.get(`[data-cy="affiliateUrl"]`).should('have.value', 'gosh');

      cy.get(entityCreateSaveButtonSelector).click();

      cy.wait('@postEntityRequest').then(({ response }) => {
        expect(response?.statusCode).to.equal(201);
        membershipProgramme = response.body;
      });
      cy.wait('@entitiesRequest').then(({ response }) => {
        expect(response?.statusCode).to.equal(200);
      });
      cy.location('pathname').should('eq', membershipProgrammePageUrl);
    });
  });
});
