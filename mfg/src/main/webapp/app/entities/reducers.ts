import branch from 'app/entities/mfg/branch/branch.reducer';
import budgetEnvelope from 'app/entities/mfg/budget-envelope/budget-envelope.reducer';
import cardProduct from 'app/entities/mfg/card-product/card-product.reducer';
import commitment from 'app/entities/mfg/commitment/commitment.reducer';
import commitmentItem from 'app/entities/mfg/commitment-item/commitment-item.reducer';
import eligibilityRule from 'app/entities/mfg/eligibility-rule/eligibility-rule.reducer';
import membershipProgramme from 'app/entities/mfg/membership-programme/membership-programme.reducer';
import merchant from 'app/entities/mfg/merchant/merchant.reducer';
import offer from 'app/entities/mfg/offer/offer.reducer';
import offerWindow from 'app/entities/mfg/offer-window/offer-window.reducer';
import preferenceSignal from 'app/entities/mfg/preference-signal/preference-signal.reducer';
import saleSeason from 'app/entities/mfg/sale-season/sale-season.reducer';
import savingsEvent from 'app/entities/mfg/savings-event/savings-event.reducer';
import usageEvent from 'app/entities/mfg/usage-event/usage-event.reducer';
import userCard from 'app/entities/mfg/user-card/user-card.reducer';
/* jhipster-needle-add-reducer-import - JHipster will add reducer here */

const entitiesReducers = {
  cardProduct,
  userCard,
  merchant,
  branch,
  offer,
  offerWindow,
  eligibilityRule,
  membershipProgramme,
  commitment,
  commitmentItem,
  savingsEvent,
  budgetEnvelope,
  saleSeason,
  preferenceSignal,
  usageEvent,
  // jhipster-needle-add-reducer-combine - JHipster will add reducer here
};

export default entitiesReducers;
