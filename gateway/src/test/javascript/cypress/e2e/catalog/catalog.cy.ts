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
      // Assert the cleanup: a silent 401/403/404 would leave the sample card behind without failing the run.
      cy.authenticatedRequest({ method: 'DELETE', url: `/api/app-cards/${createdCardId}` })
        .its('status')
        .should('be.oneOf', [200, 204]);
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
    // A rail persisted by an earlier run would make the single-widget slot assertions below see several
    // elements, so start from an empty rail. This runs before `cy.login`, whose `cy.session` restore replays
    // only the login-time snapshot (taken before any widget is placed).
    cy.clearAllLocalStorage();

    cy.login(adminUsername, adminPassword);

    // Register the catalog aliases AFTER login: `cy.login` ends with its own `cy.visit('/')`, and an alias
    // registered earlier would let that login-time request satisfy the post-create wait below.
    cy.intercept('GET', '/api/app-cards+(?*|)').as('catalogRequest');
    cy.intercept('POST', '/api/app-cards').as('createAppCard');

    cy.visit('/');
    cy.wait('@catalogRequest');

    // Seeded internal cards (Task 1 seed: classification Platform/Data, targets http://localhost:9001 and http://localhost:9002).
    cy.get('[data-cy="appCard"]').should('have.length.at.least', 2);
    cy.contains('[data-cy="appCard"]', 'Blog').should('exist');
    cy.contains('[data-cy="appCard"]', 'Store').should('exist');

    // R33: the admin action opens the dialog in place; it must never navigate to /app-card/new.
    cy.get('[data-cy="landingAddService"]').click();
    cy.get('[data-cy="adminAppTitle"]').should('be.visible');
    cy.location('pathname').should('eq', '/');

    // The form now offers data-backed selects and dimmed examples instead of free-text hints.
    cy.get('[data-cy="adminAppMenuLinks"]').should('have.attr', 'placeholder').and('contain', '[{').and('contain', 'example.com');
    cy.get('[data-cy="adminAppTags"]').should('have.attr', 'placeholder').and('contain', 'catalog');
    cy.get('[data-cy="adminAppDeveloperName"]').should('be.visible').find('option').should('have.length.greaterThan', 1);
    cy.get('[data-cy="adminAppClassification"] option').contains('Add new…').should('exist');

    cy.get('[data-cy="adminAppTitle"]').clear();
    cy.get('[data-cy="adminAppTitle"]').type(externalTitle);
    cy.get('[data-cy="adminAppDescription"]').clear();
    cy.get('[data-cy="adminAppDescription"]').type(externalDescription);
    cy.get('[data-cy="adminAppClassification"]').select('Add new…');
    cy.get('[data-cy="adminAppClassificationCustom"]').type(externalClassification);
    cy.get('[data-cy="adminAppTargetUrl"]').clear();
    cy.get('[data-cy="adminAppTargetUrl"]').type(externalUrl);
    cy.get('[data-cy="adminAppSubmit"]').click();

    cy.wait('@createAppCard').then(({ response }) => {
      // Capture the id before asserting: if an expectation throws, `afterEach` can still delete the card.
      createdCardId = response?.body.id;
      expect(response?.statusCode).to.equal(201);
      expect(response?.body.targetUrl).to.equal(externalUrl);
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

    // Place a widget in card slot 0, then re-enter customize mode and close it with the toolbar's Done action.
    cy.get('[data-cy="landingCustomizeWidgets"]').click();
    cy.get('[data-cy="widgetToolbar"]').should('be.visible');
    cy.get('[data-cy="landingCardSlot"][data-slot="0"]').click();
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

  it('clears a chosen classification when Add new is selected and requires the custom value', () => {
    cy.login(adminUsername, adminPassword);

    // Register after login so the login-time catalog request cannot satisfy this wait.
    cy.intercept('GET', '/api/app-cards+(?*|)').as('catalogRequest');
    cy.visit('/');
    cy.wait('@catalogRequest');
    // Platform is seeded (see the comment in the preceding test), so it is a valid existing option.
    cy.get('[data-cy="appCard"]').should('have.length.at.least', 2);

    cy.get('[data-cy="landingAddService"]').click();
    cy.get('[data-cy="adminAppTitle"]').should('be.visible');

    cy.get('[data-cy="adminAppClassification"]').select('Platform');
    cy.get('[data-cy="adminAppClassification"]').select('Add new…');
    cy.get('[data-cy="adminAppClassificationCustom"]').should('be.visible').and('have.value', '');

    cy.get('[data-cy="adminAppTitle"]').type('Validation probe');
    cy.get('[data-cy="adminAppDescription"]').type('Validation probe description');
    cy.get('[data-cy="adminAppTargetUrl"]').type(externalUrl);
    cy.get('[data-cy="adminAppSubmit"]').click();

    // The empty custom value must satisfy neither the sentinel nor required validation.
    cy.get('[data-cy="adminAppClassificationCustom"]').should('have.class', 'is-invalid');
    cy.contains('This field is required').should('be.visible');
    cy.get('[data-cy="adminAppForm"]').should('exist');
  });
});
