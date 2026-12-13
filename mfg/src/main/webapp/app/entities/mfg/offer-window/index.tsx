import React from 'react';
import { Route } from 'react-router';

import ErrorBoundaryRoutes from 'app/shared/error/error-boundary-routes';

import OfferWindow from './offer-window';
import OfferWindowDeleteDialog from './offer-window-delete-dialog';
import OfferWindowDetail from './offer-window-detail';
import OfferWindowUpdate from './offer-window-update';

const OfferWindowRoutes = () => (
  <ErrorBoundaryRoutes>
    <Route index element={<OfferWindow />} />
    <Route path="new" element={<OfferWindowUpdate />} />
    <Route path=":id">
      <Route index element={<OfferWindowDetail />} />
      <Route path="edit" element={<OfferWindowUpdate />} />
      <Route path="delete" element={<OfferWindowDeleteDialog />} />
    </Route>
  </ErrorBoundaryRoutes>
);

export default OfferWindowRoutes;
