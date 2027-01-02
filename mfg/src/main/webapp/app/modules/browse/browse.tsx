import React from 'react';
import { useStore } from 'react-redux';
import { Route, Routes, useParams } from 'react-router';

import type { InjectableStore } from 'app/config/store';
import { registerTranslations } from 'app/shared/reducers/locale';

import BrowseResults from './components/BrowseResults';
import OfferDetail from './components/OfferDetail';
import browseReducer from './store/browse-slice';
import WeekendPage from './weekend/components/WeekendPage';

import './browse.scss';

// Register the microfrontend translations before the browse screens are rendered by the host application.
await registerTranslations();

export { BrowseResults, OfferDetail, WeekendPage };

export const OfferDetailPage = () => {
  const { id } = useParams();
  return (
    <div className="browse-offer-detail-page" data-testid="browse-offer-detail">
      <OfferDetail offerId={Number(id)} />
    </div>
  );
};

const BrowsePage = () => {
  // Use the store provided by the host application, microfrontends must not rely on module singletons.
  const store = useStore() as InjectableStore;
  store.injectReducer('browse', browseReducer);
  return (
    <div className="browse-page" data-testid="browse-page">
      <Routes>
        <Route index element={<BrowseResults />} />
        <Route path="offers/:id" element={<OfferDetailPage />} />
        <Route path="weekend" element={<WeekendPage />} />
      </Routes>
    </div>
  );
};

export default BrowsePage;
