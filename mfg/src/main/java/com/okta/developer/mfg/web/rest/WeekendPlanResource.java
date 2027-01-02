package com.okta.developer.mfg.web.rest;

import com.okta.developer.mfg.service.weekend.WeekendPlanResponse;
import com.okta.developer.mfg.service.weekend.WeekendPlanService;
import com.okta.developer.mfg.service.weekend.WeekendRequest;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

/**
 * Public Weekend Family Mode endpoint: {@code GET /api/offers/weekend-plans}. Anonymous GET is permitted by
 * {@code SecurityConfiguration.PUBLIC_GET_PATTERNS}; non-GET verbs stay behind the admin {@code /api/offers/**} pin,
 * so no authentication is configured here.
 *
 * <p>Thin controller: every query parameter is forwarded to {@link WeekendPlanService}, which validates ranges,
 * parses windows/categories/age bands, applies defaults and clamps (radius 10 km default / 1..50 clamp, planCount 3
 * default / 2..3 clamp, stopsPerPlan 3 default / 2..4 clamp), and returns the plans. Invalid lat/lon, invalid window,
 * unknown/unsupported categories (car wash and groceries are excluded in v1), negative budget or invalid family
 * inputs produce 400.
 */
@RestController
@RequestMapping("/api/offers")
public class WeekendPlanResource {

    private final WeekendPlanService weekendPlanService;

    public WeekendPlanResource(WeekendPlanService weekendPlanService) {
        this.weekendPlanService = weekendPlanService;
    }

    @GetMapping("/weekend-plans")
    public Mono<WeekendPlanResponse> weekendPlans(
        @RequestParam(name = "lat", required = false) Double lat,
        @RequestParam(name = "lon", required = false) Double lon,
        @RequestParam(name = "radiusKm", required = false) Integer radiusKm,
        @RequestParam(name = "windowStart", required = false) String windowStart,
        @RequestParam(name = "windowEnd", required = false) String windowEnd,
        @RequestParam(name = "categories", required = false) List<String> categories,
        @RequestParam(name = "planCount", required = false) Integer planCount,
        @RequestParam(name = "stopsPerPlan", required = false) Integer stopsPerPlan,
        @RequestParam(name = "budget", required = false) BigDecimal budget,
        @RequestParam(name = "familySize", required = false) Integer familySize,
        @RequestParam(name = "kidsAgeBands", required = false) List<String> kidsAgeBands
    ) {
        return weekendPlanService.plans(
            new WeekendRequest(
                lat,
                lon,
                radiusKm,
                windowStart,
                windowEnd,
                categories,
                planCount,
                stopsPerPlan,
                budget,
                familySize,
                kidsAgeBands
            )
        );
    }
}
