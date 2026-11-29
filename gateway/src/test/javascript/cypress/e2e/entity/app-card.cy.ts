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

describe('AppCard e2e test', () => {
  const appCardPageUrl = '/app-card';
  let username: string;
  let password: string;
  const appCardSample = {
    title: 'airport',
    description: 'stormy',
    classification: 'sushi pish',
    internal: true,
    targetUrl: 'like gosh',
    addedDate: '2026-11-28T15:54:21.107Z',
    upvotes: 7647,
    downvotes: 28777,
    commentCount: 31780,
    impressions: 19286,
  };

  let appCard;

  before(() => {
    cy.credentials().then(credentials => {
      ({ username, password } = credentials);
    });
  });

  beforeEach(() => {
    cy.login(username, password);
  });

  beforeEach(() => {
    cy.intercept('GET', '/api/app-cards+(?*|)').as('entitiesRequest');
    cy.intercept('POST', '/api/app-cards').as('postEntityRequest');
    cy.intercept('DELETE', '/api/app-cards/*').as('deleteEntityRequest');
  });

  afterEach(() => {
    if (appCard) {
      cy.authenticatedRequest({
        method: 'DELETE',
        url: `/api/app-cards/${appCard.id}`,
      }).then(() => {
        appCard = undefined;
      });
    }
  });

  it('AppCards menu should load AppCards page', () => {
    cy.visit('/');
    cy.clickOnEntityMenuItem('app-card');
    cy.wait('@entitiesRequest').then(({ response }) => {
      if (response?.body.length === 0) {
        cy.get(entityTableSelector).should('not.exist');
      } else {
        cy.get(entityTableSelector).should('exist');
      }
    });
    cy.getEntityHeading('AppCard').should('exist');
    cy.location('pathname').should('eq', appCardPageUrl);
  });

  describe('AppCard page', () => {
    it('should have translated page title', () => {
      cy.visit(appCardPageUrl);
      cy.getEntityHeading('AppCard').should('not.contain', 'gatewayApp.appCard.home.title');
    });

    describe('create button click', () => {
      beforeEach(() => {
        cy.visit(appCardPageUrl);
        cy.wait('@entitiesRequest');
      });

      it('should load create AppCard page', () => {
        cy.get(entityCreateButtonSelector).click();
        cy.location('pathname').should('eq', `${appCardPageUrl}/new`);
        cy.getEntityCreateUpdateHeading('AppCard');
        cy.get(entityCreateSaveButtonSelector).should('exist');
        cy.get(entityCreateCancelButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', appCardPageUrl);
      });
    });

    describe('with existing value', () => {
      beforeEach(() => {
        cy.authenticatedRequest({
          method: 'POST',
          url: '/api/app-cards',
          body: appCardSample,
        }).then(({ body }) => {
          appCard = body;

          cy.intercept(
            {
              method: 'GET',
              url: '/api/app-cards+(?*|)',
              times: 1,
            },
            {
              statusCode: 200,
              headers: {
                link: '<http://localhost/api/app-cards?page=0&size=20>; rel="last",<http://localhost/api/app-cards?page=0&size=20>; rel="first"',
              },
              body: [appCard],
            },
          ).as('entitiesRequestInternal');
        });

        cy.visit(appCardPageUrl);

        cy.wait('@entitiesRequestInternal');
      });

      it('detail button click should load details AppCard page', () => {
        cy.get(entityDetailsButtonSelector).first().click();
        cy.getEntityDetailsHeading('appCard');
        cy.get(entityDetailsBackButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', appCardPageUrl);
      });

      it('edit button click should load edit AppCard page and go back', () => {
        cy.get(entityEditButtonSelector).first().click();
        cy.getEntityCreateUpdateHeading('AppCard');
        cy.get(entityCreateSaveButtonSelector).should('exist');
        cy.get(entityCreateCancelButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', appCardPageUrl);
      });

      it('edit button click should load edit AppCard page and save', () => {
        cy.get(entityEditButtonSelector).first().click();
        cy.getEntityCreateUpdateHeading('AppCard');
        cy.get(entityCreateSaveButtonSelector).click();
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', appCardPageUrl);
      });

      it('last delete button click should delete instance of AppCard', () => {
        cy.intercept('GET', '/api/app-cards/*').as('dialogDeleteRequest');
        cy.get(entityDeleteButtonSelector).last().click();
        cy.wait('@dialogDeleteRequest');
        cy.getEntityDeleteDialogHeading('appCard').should('exist');
        cy.get(entityConfirmDeleteButtonSelector).click();
        cy.wait('@deleteEntityRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(204);
        });
        cy.wait('@entitiesRequest').then(({ response }) => {
          expect(response?.statusCode).to.equal(200);
        });
        cy.location('pathname').should('eq', appCardPageUrl);

        appCard = undefined;
      });
    });
  });

  describe('new AppCard page', () => {
    beforeEach(() => {
      cy.visit(appCardPageUrl);
      cy.get(entityCreateButtonSelector).click();
      cy.getEntityCreateUpdateHeading('AppCard');
    });

    it('should create an instance of AppCard', () => {
      cy.get(`[data-cy="title"]`).type('er');
      cy.get(`[data-cy="title"]`).should('have.value', 'er');

      cy.get(`[data-cy="description"]`).type('save by than');
      cy.get(`[data-cy="description"]`).should('have.value', 'save by than');

      cy.get(`[data-cy="classification"]`).type('chubby deeply gah');
      cy.get(`[data-cy="classification"]`).should('have.value', 'chubby deeply gah');

      cy.get(`[data-cy="tags"]`).type('beyond unfortunately pfft');
      cy.get(`[data-cy="tags"]`).should('have.value', 'beyond unfortunately pfft');

      cy.get(`[data-cy="internal"]`).should('not.be.checked');
      cy.get(`[data-cy="internal"]`).click();
      cy.get(`[data-cy="internal"]`).should('be.checked');

      cy.get(`[data-cy="serviceKey"]`).type('monasticism fork deeply');
      cy.get(`[data-cy="serviceKey"]`).should('have.value', 'monasticism fork deeply');

      cy.get(`[data-cy="developerName"]`).type('gosh');
      cy.get(`[data-cy="developerName"]`).should('have.value', 'gosh');

      cy.get(`[data-cy="developerAvatarUrl"]`).type('suddenly why curse');
      cy.get(`[data-cy="developerAvatarUrl"]`).should('have.value', 'suddenly why curse');

      cy.get(`[data-cy="coverImageUrl"]`).type('adult incidentally');
      cy.get(`[data-cy="coverImageUrl"]`).should('have.value', 'adult incidentally');

      cy.get(`[data-cy="targetUrl"]`).type('in');
      cy.get(`[data-cy="targetUrl"]`).should('have.value', 'in');

      cy.get(`[data-cy="repoUrl"]`).type('against highly bog');
      cy.get(`[data-cy="repoUrl"]`).should('have.value', 'against highly bog');

      cy.get(`[data-cy="appStoreUrl"]`).type('menacing airline');
      cy.get(`[data-cy="appStoreUrl"]`).should('have.value', 'menacing airline');

      cy.get(`[data-cy="menuLinks"]`).type('../fake-data/blob/hipster.txt');
      cy.get(`[data-cy="menuLinks"]`).invoke('val').should('match', new RegExp('../fake-data/blob/hipster.txt'));

      cy.get(`[data-cy="addedDate"]`).type('2026-11-28T19:15');
      cy.get(`[data-cy="addedDate"]`).blur();
      cy.get(`[data-cy="addedDate"]`).should('have.value', '2026-11-28T19:15');

      cy.get(`[data-cy="setupMinutes"]`).type('4251');
      cy.get(`[data-cy="setupMinutes"]`).should('have.value', '4251');

      cy.get(`[data-cy="upvotes"]`).type('1761');
      cy.get(`[data-cy="upvotes"]`).should('have.value', '1761');

      cy.get(`[data-cy="downvotes"]`).type('21652');
      cy.get(`[data-cy="downvotes"]`).should('have.value', '21652');

      cy.get(`[data-cy="commentCount"]`).type('28925');
      cy.get(`[data-cy="commentCount"]`).should('have.value', '28925');

      cy.get(`[data-cy="impressions"]`).type('31546');
      cy.get(`[data-cy="impressions"]`).should('have.value', '31546');

      cy.get(entityCreateSaveButtonSelector).click();

      cy.wait('@postEntityRequest').then(({ response }) => {
        expect(response?.statusCode).to.equal(201);
        appCard = response.body;
      });
      cy.wait('@entitiesRequest').then(({ response }) => {
        expect(response?.statusCode).to.equal(200);
      });
      cy.location('pathname').should('eq', appCardPageUrl);
    });
  });
});
