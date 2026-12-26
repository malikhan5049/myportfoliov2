import React from 'react';
import { useStore } from 'react-redux';
import { Route, Routes } from 'react-router';

import type { InjectableStore } from 'app/config/store';
import { registerTranslations } from 'app/shared/reducers/locale';

import { PlanPage } from './components/PlanPage';
import planReducer from './store/plan-slice';
import './plan.scss';

// Register the microfrontend translations before the plan screens are rendered by the host application.
await registerTranslations();

export { PlanPage };

const PlanModule = () => {
  // Use the store provided by the host application, microfrontends must not rely on module singletons.
  const store = useStore() as InjectableStore;
  store.injectReducer('plan', planReducer);
  return (
    <div className="plan-module" data-testid="plan-page">
      <Routes>
        <Route index element={<PlanPage />} />
        <Route path="*" element={<PlanPage />} />
      </Routes>
    </div>
  );
};

export default PlanModule;
