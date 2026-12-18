import React from 'react';
import { Translate } from 'react-jhipster';
import { Route, Routes } from 'react-router';

export const BrowseResults = () => (
  <div className="browse-results" data-testid="browse-results">
    <h1>
      <Translate contentKey="home.browse.title">Browse offers</Translate>
    </h1>
  </div>
);

export const OfferDetailPage = () => (
  <div className="browse-offer-detail" data-testid="browse-offer-detail">
    <h1>
      <Translate contentKey="home.browse.detail.title">Offer details</Translate>
    </h1>
  </div>
);

const BrowsePage = () => (
  <div className="browse-page" data-testid="browse-page">
    <Routes>
      <Route index element={<BrowseResults />} />
      <Route path="offers/:id" element={<OfferDetailPage />} />
    </Routes>
  </div>
);

export default BrowsePage;
