import React from 'react';
import { Route, Routes, useParams } from 'react-router';

import { registerTranslations } from 'app/shared/reducers/locale';

import BrowseResults from './components/BrowseResults';
import OfferDetail from './components/OfferDetail';

import './browse.scss';

// Register the microfrontend translations before the browse screens are rendered by the host application.
await registerTranslations();

export { BrowseResults, OfferDetail };

export const OfferDetailPage = () => {
  const { id } = useParams();
  return (
    <div className="browse-offer-detail-page" data-testid="browse-offer-detail">
      <OfferDetail offerId={Number(id)} />
    </div>
  );
};

const BrowsePage = () => (
  <div className="browse-page" data-testid="browse-page">
    <Routes>
      <Route index element={<BrowseResults />} />
      <Route path="offers/:id" element={<OfferDetailPage />} />
    </Routes>
  </div>
);

export default BrowsePage;
