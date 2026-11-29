const externalTitle = 'Portfolio Playground';
const externalDescription = 'External playground app created by the service catalog e2e test.';
const externalClassification = 'External';
const externalUrl = 'https://github.com/jhipster/generator-jhipster';

describe('service catalog', () => {
  let adminUsername: string;
  let adminPassword: string;
  let createdCardId: number | undefined;

  before(() => {
    cy.credentials().then(credentials => {
      ({ adminUsername, adminPassword } = credentials);
    });
  });

  afterEach(() => {
    // The catalog e2e run must not leave the external sample behind for the next run.
    if (createdCardId != null) {
      cy.authenticatedRequest({ method: 'DELETE', url: `/api/app-cards/${createdCardId}` });
      createdCardId = undefined;
    }
  });

  it('redirects a signed-out visitor to sign in instead of rendering the catalog', () => {
    cy.clearAllCookies();
    cy.clearAllLocalStorage();
    cy.clearAllSessionStorage();

    // The sign-in route bounces to the OIDC entry point; stub it so the assertion stays on the gateway origin.
    cy.intercept('GET', '/oauth2/authorization/oidc', {
      statusCode: 200,
      contentType: 'text/html',
      body: '<html><body><h1 data-cy="signInPage">Sign in</h1></body></html>',
    }).as('signInRedirect');

    cy.visit('/');

    cy.wait('@signInRedirect');
    cy.get('[data-cy="signInPage"]').should('exist');
    cy.get('.landing-root').should('not.exist');
    cy.get('[data-cy="appCard"]').should('not.exist');
  });

  it('lets an admin add an external app, filter to it and place a widget', () => {
    cy.intercept('GET', '/api/app-cards+(?*|)').as('catalogRequest');
    cy.intercept('POST', '/api/app-cards').as('createAppCard');

    cy.login(adminUsername, adminPassword);
    cy.visit('/');
    cy.wait('@catalogRequest');

    // Seeded internal cards (Task 1 seed: classification Platform/Data, targets /blog and /store).
    cy.get('[data-cy="appCard"]').should('have.length.at.least', 2);
    cy.contains('[data-cy="appCard"]', 'Blog').should('exist');
    cy.contains('[data-cy="appCard"]', 'Store').should('exist');

    // R33: the admin action opens the dialog in place; it must never navigate to /app-card/new.
    cy.get('[data-cy="landingAddService"]').click();
    cy.get('[data-cy="adminAppTitle"]').should('be.visible');
    cy.location('pathname').should('eq', '/');

    cy.get('[data-cy="adminAppTitle"]').clear();
    cy.get('[data-cy="adminAppTitle"]').type(externalTitle);
    cy.get('[data-cy="adminAppDescription"]').clear();
    cy.get('[data-cy="adminAppDescription"]').type(externalDescription);
    cy.get('[data-cy="adminAppClassification"]').clear();
    cy.get('[data-cy="adminAppClassification"]').type(externalClassification);
    cy.get('[data-cy="adminAppTargetUrl"]').clear();
    cy.get('[data-cy="adminAppTargetUrl"]').type(externalUrl);
    cy.get('[data-cy="adminAppSubmit"]').click();

    cy.wait('@createAppCard').then(({ response }) => {
      expect(response?.statusCode).to.equal(201);
      expect(response?.body.targetUrl).to.equal(externalUrl);
      createdCardId = response?.body.id;
    });
    // After create the feed rewinds to page 0 so the new card is visible immediately (R32).
    cy.wait('@catalogRequest');
    cy.get('[data-cy="adminAppTitle"]').should('not.exist');
    cy.contains('[data-cy="appCard"]', externalTitle).should('exist');

    cy.get(`[data-cy="landingClassification-${externalClassification}"]`).should('exist').click();
    cy.get(`[data-cy="landingClassification-${externalClassification}"]`).should('have.attr', 'aria-pressed', 'true');
    cy.contains('[data-cy="appCard"]', externalTitle).should('exist');
    cy.contains('[data-cy="appCard"]', 'Blog').should('not.exist');
    cy.contains('[data-cy="appCard"]', 'Store').should('not.exist');
    cy.get(`[data-cy="appCard"] [data-cy="appCard-sourceBadge"]`).should('contain', 'External');

    // Place a widget in the first card slot, then leave customize mode with the toolbar's Done action.
    cy.get('[data-cy="landingCustomizeWidgets"]').click();
    cy.get('[data-cy="widgetToolbar"]').should('be.visible');
    cy.get('[data-cy="landingCardSlot"]').first().click();
    cy.get('[data-cy="widgetTile-recentlyAdded"]').should('be.visible');
    cy.get('[data-cy="widgetGalleryAdd"]').click();
    cy.get('[data-cy="landingWidget"]').should('have.attr', 'data-widget-kind', 'recentlyAdded');
    cy.get('[data-cy="landingWidget"]').should('have.attr', 'data-slot', '0');

    cy.get('[data-cy="landingCustomizeWidgets"]').click();
    cy.get('[data-cy="widgetToolbar"]').should('be.visible');
    cy.get('[data-cy="widgetDone"]').click();
    cy.get('[data-cy="widgetToolbar"]').should('not.exist');
    cy.get('[data-cy="landingWidget"]').should('have.attr', 'data-widget-kind', 'recentlyAdded');
  });
});
