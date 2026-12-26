package com.okta.developer.mfg.service.calendar;

import com.okta.developer.mfg.service.browse.SaleSeasonView;
import com.okta.developer.mfg.service.ledger.OccasionView;
import java.util.List;

/** The calendar month response: month key, overlapping seasons, offers with occurrences and the caller's occasions. */
public record CalendarMonthView(String month, List<SaleSeasonView> seasons, List<CalendarOfferView> offers, List<OccasionView> occasions) {}
