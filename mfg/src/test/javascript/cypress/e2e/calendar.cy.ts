type TimingAnswer = 'BUY_NOW' | 'WAIT_UNTIL' | 'UNKNOWN';
type TimingReasonCode = 'SALE_SEASON_ACTIVE' | 'SALE_SEASON_UPCOMING' | 'OFFER_WINDOW_CURRENT' | 'OFFER_WINDOW_NEXT' | 'NO_SIGNAL';
type OfferConfidence = 'HIGH' | 'MEDIUM' | 'LOW';

interface TimingAnswerView {
  offerId: number;
  answer: TimingAnswer;
  waitUntil?: string | null;
  reasonCode: TimingReasonCode;
  seasonKey?: string | null;
  seasonNameEn?: string | null;
  seasonNameAr?: string | null;
  confidence: OfferConfidence;
  evaluatedOn: string;
}

interface CalendarSeasonView {
  id: number;
  key: string;
  nameEn: string;
  nameAr: string;
  startDate: string;
  endDate: string;
  region: string;
  confidence?: OfferConfidence | null;
  sourceUrl?: string | null;
  lastVerifiedAt?: string | null;
}

interface CalendarOccurrenceView {
  date: string;
  startTime?: string | null;
  endTime?: string | null;
}

interface CalendarOfferView {
  id: number;
  offerKey: string;
  titleEn: string;
  titleAr?: string | null;
  summaryEn?: string | null;
  summaryAr?: string | null;
  category: string;
  channel: string;
  price?: number | null;
  originalPrice?: number | null;
  currency?: string | null;
  merchantNameEn?: string | null;
  merchantNameAr?: string | null;
  branchCity?: string | null;
  eligibilityTextEn?: string | null;
  eligibilityTextAr?: string | null;
  sourceUrl: string;
  lastVerifiedAt: string;
  confidence?: OfferConfidence | null;
  branchId?: number | null;
  distanceMetres?: number | null;
  occurrences: CalendarOccurrenceView[];
  timing: TimingAnswerView;
}

interface OccasionView {
  id: number;
  title: string;
  date: string;
  city?: string | null;
  budgetAmount?: number | null;
}

interface OccasionRequest {
  title: string;
  date: string;
  city?: string | null;
  budgetAmount?: number | null;
}

interface OfferSummary {
  id: number;
  titleEn: string;
  category: string;
  channel: string;
  sourceUrl: string;
  lastVerifiedAt: string;
  branchLatitude?: number | null;
  branchLongitude?: number | null;
  eligibilityKind?: string | null;
  eligibilityTextEn?: string | null;
}

interface OfferDetailView {
  id: number;
  offerKey: string;
  titleEn: string;
  summaryEn?: string | null;
  category: string;
  channel: string;
  condition?: string | null;
  price?: number | null;
  originalPrice?: number | null;
  currency?: string | null;
  sourceUrl: string;
  lastVerifiedAt: string;
  merchantNameEn?: string | null;
  branchCity?: string | null;
  branchAddressEn?: string | null;
  eligibility: { id: number; kind: string; textEn?: string | null; textAr?: string | null }[];
  windows: unknown[];
}

interface CalendarMockServer {
  occasions: OccasionView[] | null;
  nextOccasionId: number;
}

const baseUrl = (Cypress.config('baseUrl') as string) ?? 'http://localhost:8080/';
const parsedBaseUrl = new URL(baseUrl);
const isMfgStandalone = /:9005(?:\/|$)/.test(baseUrl);
const calendarPath = isMfgStandalone ? '/calendar' : '/mfg/calendar';
const browsePath = isMfgStandalone ? '/browse' : '/mfg/browse';
const mfgStandaloneOrigin = `${parsedBaseUrl.protocol}//${parsedBaseUrl.hostname}:9005`;
// The gateway has no ar-ly bundle, so the Arabic calendar assertions target the mfg standalone webapp where
// the existing ar-ly locale bundle and sessionStorage `locale` mechanism are wired up (same as browse-arabic.cy.ts).
const arabicCalendarUrl = isMfgStandalone ? '/calendar' : `${mfgStandaloneOrigin}/calendar`;

const ANON_KEY = 'calendar-e2e-anon';
const EXISTING_OCCASION_ID = 501;
const NEW_OCCASION_ID = 900;
const SEASON_KEY = 'ramadan';
const CALENDAR_OFFER_ID = 101;
const OCCURRENCE_DAY = '15';
const SEASON_START_DAY = '10';
const SEASON_END_DAY = '20';
const EXISTING_OCCASION_DAY = '22';
const TIMING_WAIT_UNTIL_DAY = '18';
const DETAIL_TIMING_WAIT_UNTIL = '2026-01-18';
const SEASON_NAME_AR = 'رمضان';
const OFFER_TITLE_AR = 'عرض بقالة رمضان';

const SEASON_DAY = '12';
const WEEKDAY_KEYS = ['sun', 'mon', 'tue', 'wed', 'thu', 'fri', 'sat'];

const createCalendarServer = (): CalendarMockServer => ({ occasions: null, nextOccasionId: NEW_OCCASION_ID });

const dayInMonth = (month: string, day: string): string => `${month}-${day}`;

const shiftMonth = (month: string, delta: number): string => {
  const [yearText, monthText] = month.split('-');
  const total = Number(yearText) * 12 + (Number(monthText) - 1) + delta;
  const year = Math.floor(total / 12);
  const monthIndex = ((total % 12) + 12) % 12;
  return `${String(year).padStart(4, '0')}-${String(monthIndex + 1).padStart(2, '0')}`;
};

const queryParams = (url: string): URLSearchParams => new URL(url).searchParams;

const waitUntilTiming = (month: string): TimingAnswerView => ({
  offerId: CALENDAR_OFFER_ID,
  answer: 'WAIT_UNTIL',
  waitUntil: dayInMonth(month, TIMING_WAIT_UNTIL_DAY),
  reasonCode: 'SALE_SEASON_UPCOMING',
  seasonKey: SEASON_KEY,
  seasonNameEn: 'Ramadan',
  seasonNameAr: SEASON_NAME_AR,
  confidence: 'MEDIUM',
  evaluatedOn: dayInMonth(month, '01'),
});

const seasonFixture = (month: string): CalendarSeasonView => ({
  id: 1,
  key: SEASON_KEY,
  nameEn: 'Ramadan',
  nameAr: SEASON_NAME_AR,
  startDate: dayInMonth(month, SEASON_START_DAY),
  endDate: dayInMonth(month, SEASON_END_DAY),
  region: 'SA',
  confidence: 'HIGH',
  sourceUrl: null,
  lastVerifiedAt: null,
});

const calendarOfferFixture = (month: string): CalendarOfferView => ({
  id: CALENDAR_OFFER_ID,
  offerKey: 'ramadan-groceries-deal',
  titleEn: 'Ramadan Groceries Deal',
  titleAr: OFFER_TITLE_AR,
  summaryEn: 'Weekly groceries at a discount',
  summaryAr: null,
  category: 'GROCERY',
  channel: 'IN_STORE',
  price: 50,
  originalPrice: 80,
  currency: 'SAR',
  merchantNameEn: 'Test Market',
  merchantNameAr: null,
  branchCity: 'Riyadh',
  eligibilityTextEn: 'All shoppers',
  eligibilityTextAr: null,
  sourceUrl: 'https://example.test/offers/ramadan-groceries',
  lastVerifiedAt: dayInMonth(month, '01'),
  confidence: 'HIGH',
  branchId: 7,
  distanceMetres: 1500,
  occurrences: [{ date: dayInMonth(month, OCCURRENCE_DAY), startTime: '10:00', endTime: '18:00' }],
  timing: waitUntilTiming(month),
});

const existingOccasionFixture = (month: string): OccasionView => ({
  id: EXISTING_OCCASION_ID,
  title: 'Existing family dinner',
  date: dayInMonth(month, EXISTING_OCCASION_DAY),
  city: 'Riyadh',
  budgetAmount: 300,
});

const occasionsForMonth = (server: CalendarMockServer, month: string): OccasionView[] => {
  if (server.occasions === null) {
    server.occasions = [existingOccasionFixture(month)];
  }
  return server.occasions;
};

const registerCalendarIntercepts = (server: CalendarMockServer) => {
  cy.intercept('POST', '**/services/mfg/api/identity/anonymous', {
    statusCode: 200,
    body: { userKey: ANON_KEY },
  }).as('anonymousIdentity');

  cy.intercept('GET', '**/services/mfg/api/me/calendar*', req => {
    const month = queryParams(req.url).get('month') ?? '';
    req.reply({
      statusCode: 200,
      body: {
        month,
        seasons: [seasonFixture(month)],
        offers: [calendarOfferFixture(month)],
        occasions: occasionsForMonth(server, month),
      },
    });
  }).as('calendar');

  cy.intercept('POST', '**/services/mfg/api/me/occasions', req => {
    const body = req.body as OccasionRequest;
    const created: OccasionView = {
      id: server.nextOccasionId,
      title: body.title,
      date: body.date,
      city: body.city ?? null,
      budgetAmount: body.budgetAmount ?? null,
    };
    server.nextOccasionId += 1;
    occasionsForMonth(server, body.date.slice(0, 7)).push(created);
    req.reply({ statusCode: 201, body: created });
  }).as('createOccasion');

  cy.intercept('PUT', '**/services/mfg/api/me/occasions/*', req => {
    const id = Number(req.url.split('/').pop());
    const body = req.body as OccasionRequest;
    const updated: OccasionView = {
      id,
      title: body.title,
      date: body.date,
      city: body.city ?? null,
      budgetAmount: body.budgetAmount ?? null,
    };
    const occasions = server.occasions ?? [];
    const index = occasions.findIndex(occasion => occasion.id === id);
    if (index >= 0) {
      occasions[index] = updated;
    } else {
      occasions.push(updated);
    }
    server.occasions = occasions;
    req.reply({ statusCode: 200, body: updated });
  }).as('updateOccasion');

  cy.intercept('DELETE', '**/services/mfg/api/me/occasions/*', req => {
    const id = Number(req.url.split('/').pop());
    server.occasions = (server.occasions ?? []).filter(occasion => occasion.id !== id);
    req.reply({ statusCode: 204 });
  }).as('deleteOccasion');
};

type CalendarGeoSuccess = (position: GeolocationPosition) => void;
type CalendarGeoError = (error: GeolocationPositionError) => void;
type CalendarGeoImpl = (success: CalendarGeoSuccess, error?: CalendarGeoError, options?: PositionOptions) => void;

const CALENDAR_GEO_LAT = 24.7136;
const CALENDAR_GEO_LON = 46.6753;

const makePosition = (latitude: number, longitude: number): GeolocationPosition =>
  ({
    coords: {
      latitude,
      longitude,
      accuracy: 10,
      altitude: null,
      altitudeAccuracy: null,
      heading: null,
      speed: null,
    },
    timestamp: Date.now(),
  }) as GeolocationPosition;

const defaultCalendarGeolocation: CalendarGeoImpl = success => success(makePosition(CALENDAR_GEO_LAT, CALENDAR_GEO_LON));

const visitCalendar = (
  server: CalendarMockServer,
  url: string = calendarPath,
  preset?: (win: Window) => void,
  geolocationImpl: CalendarGeoImpl = defaultCalendarGeolocation,
) => {
  registerCalendarIntercepts(server);
  cy.visit(url, {
    onBeforeLoad(win) {
      Object.defineProperty(win.navigator, 'geolocation', {
        configurable: true,
        value: { getCurrentPosition: geolocationImpl },
      });
      preset?.(win);
    },
  });
};

/** Sets a React-controlled input through the native value setter and dispatches the input/change events React listens to. */
const setInputValue = (selector: string, value: string) => {
  cy.get(selector).then($input => {
    const element = $input[0] as HTMLInputElement;
    const nativeSetter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value')?.set;
    nativeSetter?.call(element, value);
    element.dispatchEvent(new Event('input', { bubbles: true }));
    element.dispatchEvent(new Event('change', { bubbles: true }));
  });
};

describe('mfg calendar e2e', () => {
  let server: CalendarMockServer;

  beforeEach(() => {
    cy.clearAllCookies();
    cy.clearAllLocalStorage();
    cy.clearAllSessionStorage();
    server = createCalendarServer();
  });

  it('renders the month grid with a season pill, an offer occurrence timing badge and an occasion', () => {
    visitCalendar(server);

    cy.wait('@anonymousIdentity').then(({ request, response }) => {
      expect(request.method).to.equal('POST');
      expect(response?.statusCode).to.equal(200);
    });

    cy.wait('@calendar').then(({ request, response }) => {
      expect(response?.statusCode).to.equal(200);
      const month = queryParams(request.url).get('month') ?? '';
      expect(month).to.match(/^\d{4}-\d{2}$/);

      cy.window().then(win => {
        expect(win.localStorage.getItem('mfg.identity.anonId')).to.equal(ANON_KEY);
      });

      cy.get('[data-testid="calendar-page"]').should('be.visible');
      cy.get('[data-cy="calendar-loading"]').should('not.exist');
      cy.get('[data-cy="calendar-title"]')
        .invoke('text')
        .should('match', /Offer calendar/);
      cy.get('[data-cy="calendar-grid"]').should('be.visible');
      cy.get(`[data-cy="calendar-day-${month}-${OCCURRENCE_DAY}"]`).should('have.attr', 'data-in-month', 'true');

      cy.get(`[data-cy="season-name-${SEASON_KEY}"]`)
        .invoke('text')
        .then(text => {
          expect(text.trim()).to.equal('Ramadan');
        });
      cy.get(`[data-cy="calendar-day-${month}-${SEASON_DAY}"] [data-cy="day-season-${month}-${SEASON_DAY}-${SEASON_KEY}"]`)
        .should('be.visible')
        .and('contain.text', 'Ramadan');

      cy.get(`[data-cy="calendar-day-${month}-${OCCURRENCE_DAY}"] [data-cy="day-offer-${month}-${OCCURRENCE_DAY}-${CALENDAR_OFFER_ID}"]`)
        .should('be.visible')
        .within(() => {
          cy.get(`[data-cy="offer-title-${month}-${OCCURRENCE_DAY}-${CALENDAR_OFFER_ID}"]`)
            .invoke('text')
            .then(text => {
              expect(text.trim()).to.equal('Ramadan Groceries Deal');
            });
          cy.get('[data-cy="timing-badge"]')
            .should('have.attr', 'data-answer', 'WAIT_UNTIL')
            .and('have.attr', 'data-confidence', 'MEDIUM')
            .and('contain.text', `Wait until ${month}-${TIMING_WAIT_UNTIL_DAY}`)
            .and('contain.text', 'Ramadan sale season is coming up');
        });

      cy.get(`[data-cy="calendar-day-${month}-${EXISTING_OCCASION_DAY}"] [data-cy="day-occasion-${EXISTING_OCCASION_ID}"]`)
        .should('be.visible')
        .within(() => {
          cy.get(`[data-cy="occasion-title-${EXISTING_OCCASION_ID}"]`).should('contain.text', 'Existing family dinner');
          cy.get(`[data-cy="occasion-city-${EXISTING_OCCASION_ID}"]`).should('contain.text', 'Riyadh');
          cy.get(`[data-cy="occasion-budget-${EXISTING_OCCASION_ID}"]`).should('contain.text', '300');
        });
    });
  });

  it('navigates to the next and previous month and refetches with the new month', () => {
    visitCalendar(server);

    cy.wait('@calendar').then(({ request }) => {
      const initialMonth = queryParams(request.url).get('month') ?? '';
      const nextMonth = shiftMonth(initialMonth, 1);
      expect(initialMonth).to.match(/^\d{4}-\d{2}$/);

      cy.get('[data-cy="calendar-next"]').click();
      cy.wait('@calendar').then(({ request: nextRequest, response }) => {
        expect(response?.statusCode).to.equal(200);
        expect(queryParams(nextRequest.url).get('month')).to.equal(nextMonth);
        cy.get(`[data-cy="calendar-day-${nextMonth}-${OCCURRENCE_DAY}"]`).should('be.visible');
        cy.get(`[data-cy="day-offer-${nextMonth}-${OCCURRENCE_DAY}-${CALENDAR_OFFER_ID}"] [data-cy="timing-badge"]`).should(
          'contain.text',
          `Wait until ${nextMonth}-${TIMING_WAIT_UNTIL_DAY}`,
        );

        cy.get('[data-cy="calendar-prev"]').click();
        cy.wait('@calendar').then(({ request: prevRequest }) => {
          expect(queryParams(prevRequest.url).get('month')).to.equal(initialMonth);
          cy.get(`[data-cy="calendar-day-${initialMonth}-${OCCURRENCE_DAY}"]`).should('be.visible');
          cy.get(`[data-cy="day-offer-${initialMonth}-${OCCURRENCE_DAY}-${CALENDAR_OFFER_ID}"]`).should('be.visible');
        });
      });
    });
  });

  it('sends the 50 km default radius and the updated radius in metres', () => {
    visitCalendar(server);

    cy.wait('@calendar').then(({ request }) => {
      const params = queryParams(request.url);
      expect(params.get('month')).to.match(/^\d{4}-\d{2}$/);
      expect(params.get('radius')).to.equal('50000');
      expect(Number(params.get('lat'))).to.be.closeTo(24.7136, 0.0001);
      expect(Number(params.get('lon'))).to.be.closeTo(46.6753, 0.0001);
    });

    cy.get('[data-cy="calendar-radius"]').should('be.visible').and('have.value', '50');
    cy.get('[data-cy="calendar-radius-value"]').should('contain.text', '50 km');

    setInputValue('[data-cy="calendar-radius"]', '20');

    cy.wait('@calendar').then(({ request }) => {
      const params = queryParams(request.url);
      expect(params.get('radius')).to.equal('20000');
      expect(Number(params.get('lat'))).to.be.closeTo(24.7136, 0.0001);
      expect(Number(params.get('lon'))).to.be.closeTo(46.6753, 0.0001);
      cy.get('[data-cy="calendar-radius"]').should('have.value', '20');
      cy.get('[data-cy="calendar-radius-value"]').should('contain.text', '20 km');
    });
  });

  it('uses the geolocated coordinates and renders the radius slider without a city picker', () => {
    visitCalendar(server);

    cy.wait('@calendar').then(({ request }) => {
      const params = queryParams(request.url);
      expect(Number(params.get('lat'))).to.be.closeTo(CALENDAR_GEO_LAT, 0.0001);
      expect(Number(params.get('lon'))).to.be.closeTo(CALENDAR_GEO_LON, 0.0001);
      expect(params.get('radius')).to.equal('50000');
    });

    cy.get('[data-cy="calendar-location-loading"]').should('not.exist');
    cy.get('[data-cy="location-picker"]').should('not.exist');
    cy.get('[data-cy="city-option-mecca"]').should('not.exist');
    cy.get('[data-cy="calendar-filters"]').should('be.visible');
    cy.get('[data-cy="calendar-radius"]')
      .should('be.visible')
      .and('have.attr', 'min', '1')
      .and('have.attr', 'max', '50')
      .and('have.attr', 'step', '1')
      .and('have.value', '50')
      .and('have.attr', 'style')
      .and('contain', '--calendar-radius-progress');
    cy.get('[data-cy="calendar-filters"]').should('contain.text', '1 km').and('contain.text', '50 km');
  });

  it('shows the location-needed state when geolocation is denied and retries once granted', () => {
    let attempts = 0;
    visitCalendar(server, calendarPath, undefined, (success, error) => {
      attempts += 1;
      if (attempts === 1) {
        error?.({ code: 1, message: 'denied' } as GeolocationPositionError);
        return;
      }
      success(makePosition(CALENDAR_GEO_LAT, CALENDAR_GEO_LON));
    });

    cy.get('[data-cy="calendar-location-needed"]').should('be.visible');
    cy.get('[data-cy="calendar-grid"]').should('not.exist');
    cy.get('[data-cy="calendar-filters"]').should('not.exist');
    cy.get('[data-cy="calendar-location-retry"]').should('be.visible').click();

    cy.wait('@calendar').then(({ request }) => {
      const params = queryParams(request.url);
      expect(Number(params.get('lat'))).to.be.closeTo(CALENDAR_GEO_LAT, 0.0001);
      expect(Number(params.get('lon'))).to.be.closeTo(CALENDAR_GEO_LON, 0.0001);
      expect(params.get('radius')).to.equal('50000');
    });

    cy.get('[data-cy="calendar-grid"]').should('be.visible');
    cy.get('[data-cy="calendar-location-needed"]').should('not.exist');
  });

  it('creates, edits and deletes an occasion with matching payloads and refreshes the grid', () => {
    let month = '';
    let confirmMessage = '';
    let confirmCalls = 0;

    cy.on('window:confirm', (text: string) => {
      confirmMessage = text;
      confirmCalls += 1;
    });

    visitCalendar(server);

    cy.wait('@calendar').then(({ request }) => {
      month = queryParams(request.url).get('month') ?? '';
      expect(month).to.match(/^\d{4}-\d{2}$/);
    });

    // Create
    cy.get('[data-cy="occasion-add"]').click();
    cy.get('[data-cy="occasion-form"]').should('be.visible');
    cy.get('[data-cy="occasion-title-input"]').type('Family iftar');
    cy.then(() => {
      setInputValue('[data-cy="occasion-date-input"]', `${month}-25`);
    });
    cy.get('[data-cy="occasion-date-input"]').should('have.value', `${month}-25`);
    cy.get('[data-cy="occasion-city-select"]').select('Riyadh');
    cy.get('[data-cy="occasion-budget-input"]').clear();
    cy.get('[data-cy="occasion-budget-input"]').type('450.5');
    cy.get('[data-cy="occasion-save"]').click();

    cy.wait('@createOccasion').then(({ request, response }) => {
      expect(request.method).to.equal('POST');
      expect(response?.statusCode).to.equal(201);
      expect(request.body).to.deep.equal({
        title: 'Family iftar',
        date: `${month}-25`,
        city: 'Riyadh',
        budgetAmount: 450.5,
      });
    });

    cy.wait('@calendar').then(() => {
      cy.get('[data-cy="occasion-form"]').should('not.exist');
      cy.get(`[data-cy="day-occasion-${NEW_OCCASION_ID}"]`)
        .should('be.visible')
        .within(() => {
          cy.get(`[data-cy="occasion-title-${NEW_OCCASION_ID}"]`).should('contain.text', 'Family iftar');
          cy.get(`[data-cy="occasion-city-${NEW_OCCASION_ID}"]`).should('contain.text', 'Riyadh');
          cy.get(`[data-cy="occasion-budget-${NEW_OCCASION_ID}"]`).should('contain.text', '450.5');
        });
    });

    // Edit
    cy.get(`[data-cy="occasion-edit-${NEW_OCCASION_ID}"]`).click();
    cy.get('[data-cy="occasion-form"]').should('be.visible');
    cy.get('[data-cy="occasion-title-input"]').should('have.value', 'Family iftar');
    cy.get('[data-cy="occasion-title-input"]').clear();
    cy.get('[data-cy="occasion-title-input"]').type('Family iftar updated');
    cy.get('[data-cy="occasion-city-select"]').select('Jeddah');
    cy.get('[data-cy="occasion-budget-input"]').clear();
    cy.get('[data-cy="occasion-budget-input"]').type('600');
    cy.get('[data-cy="occasion-save"]').click();

    cy.wait('@updateOccasion').then(({ request, response }) => {
      expect(request.method).to.equal('PUT');
      expect(request.url).to.match(new RegExp(`/services/mfg/api/me/occasions/${NEW_OCCASION_ID}$`));
      expect(response?.statusCode).to.equal(200);
      expect(request.body).to.deep.equal({
        title: 'Family iftar updated',
        date: `${month}-25`,
        city: 'Jeddah',
        budgetAmount: 600,
      });
    });

    cy.wait('@calendar').then(() => {
      cy.get('[data-cy="occasion-form"]').should('not.exist');
      cy.get(`[data-cy="day-occasion-${NEW_OCCASION_ID}"]`).within(() => {
        cy.get(`[data-cy="occasion-title-${NEW_OCCASION_ID}"]`).should('contain.text', 'Family iftar updated');
        cy.get(`[data-cy="occasion-city-${NEW_OCCASION_ID}"]`).should('contain.text', 'Jeddah');
        cy.get(`[data-cy="occasion-budget-${NEW_OCCASION_ID}"]`).should('contain.text', '600');
      });
    });

    // Delete
    cy.get(`[data-cy="occasion-delete-${NEW_OCCASION_ID}"]`).click();

    cy.wait('@deleteOccasion').then(({ request, response }) => {
      expect(request.method).to.equal('DELETE');
      expect(request.url).to.match(new RegExp(`/services/mfg/api/me/occasions/${NEW_OCCASION_ID}$`));
      expect(response?.statusCode).to.equal(204);
    });

    cy.wait('@calendar').then(() => {
      cy.then(() => {
        expect(confirmCalls).to.equal(1);
        expect(confirmMessage).to.contain('Family iftar updated');
      });
      cy.get(`[data-cy="day-occasion-${NEW_OCCASION_ID}"]`).should('not.exist');
      cy.get(`[data-cy="day-occasion-${EXISTING_OCCASION_ID}"]`).should('be.visible');
    });
  });

  it('shows the wait-until timing badge on the offer detail screen', () => {
    const nearbyOffer: OfferSummary = {
      id: CALENDAR_OFFER_ID,
      titleEn: 'Ramadan Groceries Deal',
      category: 'GROCERY',
      channel: 'IN_STORE',
      sourceUrl: 'https://example.test/offers/ramadan-groceries',
      lastVerifiedAt: '2026-01-01T00:00:00Z',
      branchLatitude: 24.7136,
      branchLongitude: 46.6753,
      eligibilityKind: 'NONE',
      eligibilityTextEn: 'All shoppers',
    };

    const offerDetail: OfferDetailView = {
      id: CALENDAR_OFFER_ID,
      offerKey: 'ramadan-groceries-deal',
      titleEn: 'Ramadan Groceries Deal',
      summaryEn: 'Weekly groceries at a discount',
      category: 'GROCERY',
      channel: 'IN_STORE',
      condition: 'NEW',
      price: 50,
      originalPrice: 80,
      currency: 'SAR',
      sourceUrl: 'https://example.test/offers/ramadan-groceries',
      lastVerifiedAt: '2026-01-01T00:00:00Z',
      merchantNameEn: 'Test Market',
      branchCity: 'Riyadh',
      branchAddressEn: 'King Fahd Road, Riyadh',
      eligibility: [{ id: 1, kind: 'NONE', textEn: 'All shoppers', textAr: null }],
      windows: [],
    };

    const timing: TimingAnswerView = {
      offerId: CALENDAR_OFFER_ID,
      answer: 'WAIT_UNTIL',
      waitUntil: DETAIL_TIMING_WAIT_UNTIL,
      reasonCode: 'SALE_SEASON_UPCOMING',
      seasonKey: SEASON_KEY,
      seasonNameEn: 'Ramadan',
      seasonNameAr: SEASON_NAME_AR,
      confidence: 'MEDIUM',
      evaluatedOn: '2026-01-01',
    };

    cy.intercept('POST', '**/services/mfg/api/identity/anonymous', {
      statusCode: 200,
      body: { userKey: ANON_KEY },
    }).as('anonymousIdentity');
    cy.intercept('GET', '**/services/mfg/api/offers/nearby*', {
      statusCode: 200,
      body: { nearby: [nearbyOffer], online: [] },
    }).as('nearby');
    cy.intercept('GET', `**/services/mfg/api/public/offers/${CALENDAR_OFFER_ID}`, {
      statusCode: 200,
      body: offerDetail,
    }).as('offerDetail');
    cy.intercept('GET', `**/services/mfg/api/public/offers/${CALENDAR_OFFER_ID}/timing`, {
      statusCode: 200,
      body: timing,
    }).as('offerTiming');
    cy.intercept('GET', `**/services/mfg/api/public/offers/${CALENDAR_OFFER_ID}/social-proof`, {
      statusCode: 200,
      body: { offerId: CALENDAR_OFFER_ID, distinctSavers: null, threshold: 10, visible: false, demoData: false },
    }).as('socialProof');
    cy.intercept('GET', '**/services/mfg/api/public/card-products', { statusCode: 200, body: [] });

    cy.visit(browsePath);
    cy.wait('@nearby');

    cy.get('[data-cy="result-card"]').first().click();

    cy.wait('@offerDetail').then(({ request, response }) => {
      expect(request.url).to.contain(`/api/public/offers/${CALENDAR_OFFER_ID}`);
      expect(response?.statusCode).to.equal(200);
    });
    cy.wait('@offerTiming').then(({ request, response }) => {
      expect(request.url).to.contain(`/api/public/offers/${CALENDAR_OFFER_ID}/timing`);
      expect(response?.statusCode).to.equal(200);
    });

    cy.location('pathname').should('match', new RegExp(`/offers/${CALENDAR_OFFER_ID}$`));
    cy.get('[data-cy="offer-detail"]').should('be.visible');
    cy.get('[data-cy="offer-timing"]')
      .should('be.visible')
      .within(() => {
        cy.get('[data-cy="timing-badge"]')
          .should('have.attr', 'data-answer', 'WAIT_UNTIL')
          .and('have.attr', 'data-reason', 'SALE_SEASON_UPCOMING')
          .and('contain.text', `Wait until ${DETAIL_TIMING_WAIT_UNTIL}`)
          .and('contain.text', 'Ramadan sale season is coming up');
      });
  });

  it('renders Arabic calendar labels in RTL', () => {
    let month = '';

    visitCalendar(server, arabicCalendarUrl, win => {
      // Same storage mechanism as the mfg header locale switcher (react-jhipster Storage.session.set('locale', 'ar-ly')).
      win.sessionStorage.setItem('locale', JSON.stringify('ar-ly'));
    });

    cy.wait('@calendar').then(({ request }) => {
      month = queryParams(request.url).get('month') ?? '';
      expect(month).to.match(/^\d{4}-\d{2}$/);
    });

    cy.get('html').should('have.attr', 'dir', 'rtl');
    cy.get('[data-testid="calendar-page"]').should('be.visible');
    cy.get('[data-cy="calendar-loading"]').should('not.exist');

    cy.readFile('src/main/webapp/i18n/ar-ly/mfgCalendar.json').then(bundle => {
      const calendarKeys = bundle.mfgCalendar;

      cy.get('[data-cy="calendar-title"]')
        .invoke('text')
        .then(text => {
          expect(text.trim()).to.equal(calendarKeys.title);
        });

      cy.get('[data-cy="calendar-grid"] [role="columnheader"]').then($headers => {
        const rendered = [...$headers].map(header => (header.textContent ?? '').trim());
        const expected = WEEKDAY_KEYS.map(key => String(calendarKeys.weekdays[key]));
        expect(rendered).to.deep.equal(expected);
      });

      cy.get(`[data-cy="season-name-${SEASON_KEY}"]`)
        .invoke('text')
        .then(text => {
          expect(text.trim()).to.equal(SEASON_NAME_AR);
        });

      cy.get(`[data-cy="offer-title-${month}-${OCCURRENCE_DAY}-${CALENDAR_OFFER_ID}"]`)
        .invoke('text')
        .then(text => {
          expect(text.trim()).to.equal(OFFER_TITLE_AR);
        });

      cy.get(`[data-cy="day-offer-${month}-${OCCURRENCE_DAY}-${CALENDAR_OFFER_ID}"] [data-cy="timing-answer"]`)
        .invoke('text')
        .then(text => {
          const expected = String(calendarKeys.timing.answer.waitUntil).replace('{{date}}', `${month}-${TIMING_WAIT_UNTIL_DAY}`);
          expect(text.trim()).to.equal(expected);
        });
    });
  });
});
