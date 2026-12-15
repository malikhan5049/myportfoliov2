package com.okta.developer.mfg.service.importer;

import com.okta.developer.mfg.domain.Branch;
import com.okta.developer.mfg.domain.CardProduct;
import com.okta.developer.mfg.domain.Merchant;
import com.okta.developer.mfg.domain.MembershipProgramme;
import com.okta.developer.mfg.repository.BranchRepository;
import com.okta.developer.mfg.repository.CardProductRepository;
import com.okta.developer.mfg.repository.MembershipProgrammeRepository;
import com.okta.developer.mfg.repository.MerchantRepository;
import com.okta.developer.mfg.repository.ReferenceDataRepository;
import java.math.BigDecimal;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

/**
 * Resolve-or-insert for the four reference entities an offer can point at. The identity rules are the same for
 * every file that feeds them, which is why the offer importer and the registry importer share this service:
 *
 * <ul>
 *   <li>merchant by {@code slug};</li>
 *   <li>branch by {@code place_id} when the row carries one, otherwise by coordinates within
 *       {@value #NEAR_METRES} m of one of the merchant's branches, otherwise by {@code address_en};</li>
 *   <li>card product by {@code (issuer, name)} - the table has no {@code card_key} column, so the CSV key is only
 *       the in-file identity;</li>
 *   <li>membership programme by {@code name} for the same reason.</li>
 * </ul>
 *
 * A row carrying a {@code place_id} is matched by that key alone: an OpenStreetMap node is its own branch even
 * when an outlet page placed the same shop a few metres away, and mismatch would otherwise collapse the 29 seed
 * branches into 27.
 */
@Service
public class BranchRegistryService {

    private static final int NEAR_METRES = 50;

    private final ReferenceDataRepository reference;
    private final MerchantRepository merchants;
    private final BranchRepository branches;
    private final CardProductRepository cardProducts;
    private final MembershipProgrammeRepository programmes;

    public BranchRegistryService(
        ReferenceDataRepository reference,
        MerchantRepository merchants,
        BranchRepository branches,
        CardProductRepository cardProducts,
        MembershipProgrammeRepository programmes
    ) {
        this.reference = reference;
        this.merchants = merchants;
        this.branches = branches;
        this.cardProducts = cardProducts;
        this.programmes = programmes;
    }

    public Mono<Long> upsertMerchant(MerchantFacts facts) {
        return reference
            .findMerchantIdBySlug(facts.slug())
            .flatMap(id -> updateMerchant(id, facts))
            .switchIfEmpty(Mono.defer(() -> insertMerchant(facts)));
    }

    public Mono<Long> upsertBranch(BranchFacts facts) {
        if (!isPlaceable(facts)) {
            return Mono.error(new IllegalArgumentException("branch has no coordinates"));
        }
        return findExistingBranch(facts).flatMap(id -> updateBranch(id, facts)).switchIfEmpty(Mono.defer(() -> insertBranch(facts)));
    }

    public Mono<Long> upsertCardProduct(String issuer, String name, String network, String type, String tier, String imageUrl) {
        return reference
            .findCardProductIdByIssuerAndName(issuer, name)
            .flatMap(id ->
                cardProducts
                    .findById(id)
                    .flatMap(product -> {
                        product.setNetwork(network);
                        product.setType(type);
                        product.setTier(tier);
                        product.setImageUrl(imageUrl);
                        return cardProducts.save(product);
                    })
                    .map(CardProduct::getId)
            )
            .switchIfEmpty(Mono.defer(() -> {
                CardProduct product = new CardProduct()
                    .issuer(issuer)
                    .name(name)
                    .network(network)
                    .type(type)
                    .tier(tier)
                    .imageUrl(imageUrl);
                return cardProducts.save(product).map(CardProduct::getId);
            }));
    }

    public Mono<Long> upsertProgramme(String name, BigDecimal price, String renewalPeriod, String affiliateUrl) {
        return reference
            .findProgrammeIdByName(name)
            .flatMap(id ->
                programmes
                    .findById(id)
                    .flatMap(programme -> {
                        programme.setPrice(price);
                        programme.setRenewalPeriod(renewalPeriod);
                        programme.setAffiliateUrl(affiliateUrl);
                        return programmes.save(programme);
                    })
                    .map(MembershipProgramme::getId)
            )
            .switchIfEmpty(Mono.defer(() -> {
                MembershipProgramme programme = new MembershipProgramme()
                    .name(name)
                    .price(price)
                    .renewalPeriod(renewalPeriod)
                    .affiliateUrl(affiliateUrl);
                return programmes.save(programme).map(MembershipProgramme::getId);
            }));
    }

    private Mono<Long> findExistingBranch(BranchFacts facts) {
        if (isNotBlank(facts.placeId())) {
            return reference.findBranchIdByMerchantAndPlaceId(facts.merchantId(), facts.placeId());
        }
        return reference
            .findBranchIdByMerchantNear(facts.merchantId(), facts.latitude(), facts.longitude(), NEAR_METRES)
            .switchIfEmpty(Mono.defer(() ->
                isNotBlank(facts.addressEn())
                    ? reference.findBranchIdByMerchantAndAddress(facts.merchantId(), facts.addressEn())
                    : Mono.empty()
            ));
    }

    private Mono<Long> updateMerchant(Long id, MerchantFacts facts) {
        return merchants
            .findById(id)
            .flatMap(merchant -> {
                merchant.setNameEn(facts.nameEn());
                if (facts.nameAr() != null) {
                    merchant.setNameAr(facts.nameAr());
                }
                merchant.setCategory(facts.category());
                return merchants.save(merchant);
            })
            .flatMap(saved -> reference.touchMerchantContact(saved.getId(), facts.phone(), facts.website(), facts.appUrl()))
            .thenReturn(id);
    }

    private Mono<Long> insertMerchant(MerchantFacts facts) {
        Merchant merchant = new Merchant()
            .nameEn(facts.nameEn())
            .nameAr(facts.nameAr())
            .slug(facts.slug())
            .category(facts.category())
            .phone(facts.phone())
            .website(facts.website())
            .appUrl(facts.appUrl());
        return merchants.save(merchant).map(Merchant::getId);
    }

    private Mono<Long> updateBranch(Long id, BranchFacts facts) {
        return branches
            .findById(id)
            .flatMap(branch -> {
                branch.setCity(facts.city());
                branch.setLatitude(facts.latitude());
                branch.setLongitude(facts.longitude());
                branch.setAddressEn(facts.addressEn());
                if (facts.addressAr() != null) {
                    branch.setAddressAr(facts.addressAr());
                }
                if (isNotBlank(facts.placeId())) {
                    branch.setPlaceId(facts.placeId());
                }
                branch.setHours(facts.hours());
                if (facts.verifiedAt() != null) {
                    branch.setVerifiedAt(facts.verifiedAt());
                }
                return branches.save(branch);
            })
            .map(Branch::getId);
    }

    private Mono<Long> insertBranch(BranchFacts facts) {
        Branch branch = new Branch()
            .city(facts.city())
            .addressEn(facts.addressEn())
            .addressAr(facts.addressAr())
            .latitude(facts.latitude())
            .longitude(facts.longitude())
            .placeId(facts.placeId())
            .hours(facts.hours())
            .verifiedAt(facts.verifiedAt());
        branch.setMerchantId(facts.merchantId());
        return branches.save(branch).map(Branch::getId);
    }

    private static boolean isPlaceable(BranchFacts facts) {
        return isNotBlank(facts.city()) && facts.latitude() != null && facts.longitude() != null;
    }

    private static boolean isNotBlank(String value) {
        return value != null && !value.isBlank();
    }
}
