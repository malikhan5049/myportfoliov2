package com.okta.developer.mfg.service.ledger;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Request payload for creating or updating a planned occasion. */
public record OccasionRequest(String title, LocalDate date, String city, BigDecimal budgetAmount) {}
