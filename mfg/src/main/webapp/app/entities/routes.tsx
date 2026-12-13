import React from 'react';
import { Route } from 'react-router';

import { ReducersMapObject, combineReducers } from '@reduxjs/toolkit';
import { useStore } from 'react-redux';

import type { InjectableStore } from 'app/config/store';
import ErrorBoundaryRoutes from 'app/shared/error/error-boundary-routes';
import PageNotFound from 'app/shared/error/page-not-found';
import { registerTranslations } from 'app/shared/reducers/locale';

// Register the microfrontend translations before the routes are rendered by the host application.
await registerTranslations();

import Branch from './mfg/branch';
import BudgetEnvelope from './mfg/budget-envelope';
import CardProduct from './mfg/card-product';
import Commitment from './mfg/commitment';
import CommitmentItem from './mfg/commitment-item';
import EligibilityRule from './mfg/eligibility-rule';
import MembershipProgramme from './mfg/membership-programme';
import Merchant from './mfg/merchant';
import Offer from './mfg/offer';
import OfferWindow from './mfg/offer-window';
import PreferenceSignal from './mfg/preference-signal';
import SaleSeason from './mfg/sale-season';
import SavingsEvent from './mfg/savings-event';
import UsageEvent from './mfg/usage-event';
import UserCard from './mfg/user-card';
import entitiesReducers from './reducers';
/* jhipster-needle-add-route-import - JHipster will add routes here */

export default () => {
  // Use the store provided by the host application, microfrontends must not rely on module singletons.
  const store = useStore() as InjectableStore;
  store.injectReducer('mfg', combineReducers(entitiesReducers as ReducersMapObject));
  return (
    <div>
      <ErrorBoundaryRoutes>
        {/* prettier-ignore */}
        <Route path="/card-product/*" element={<CardProduct />} />
        <Route path="/user-card/*" element={<UserCard />} />
        <Route path="/merchant/*" element={<Merchant />} />
        <Route path="/branch/*" element={<Branch />} />
        <Route path="/offer/*" element={<Offer />} />
        <Route path="/offer-window/*" element={<OfferWindow />} />
        <Route path="/eligibility-rule/*" element={<EligibilityRule />} />
        <Route path="/membership-programme/*" element={<MembershipProgramme />} />
        <Route path="/commitment/*" element={<Commitment />} />
        <Route path="/commitment-item/*" element={<CommitmentItem />} />
        <Route path="/savings-event/*" element={<SavingsEvent />} />
        <Route path="/budget-envelope/*" element={<BudgetEnvelope />} />
        <Route path="/sale-season/*" element={<SaleSeason />} />
        <Route path="/preference-signal/*" element={<PreferenceSignal />} />
        <Route path="/usage-event/*" element={<UsageEvent />} />
        {/* jhipster-needle-add-route-path - JHipster will add routes here */}
        <Route path="*" element={<PageNotFound />} />
      </ErrorBoundaryRoutes>
    </div>
  );
};
