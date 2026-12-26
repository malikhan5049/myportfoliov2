package com.okta.developer.mfg.service.ledger;

import java.math.BigDecimal;
import java.time.LocalDate;

/** API view of a planned occasion. */
public record OccasionView(Long id, String title, LocalDate date, String city, BigDecimal budgetAmount) {}
