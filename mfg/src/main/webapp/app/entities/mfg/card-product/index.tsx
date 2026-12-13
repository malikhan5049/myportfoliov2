import React from 'react';
import { Route } from 'react-router';

import ErrorBoundaryRoutes from 'app/shared/error/error-boundary-routes';

import CardProduct from './card-product';
import CardProductDeleteDialog from './card-product-delete-dialog';
import CardProductDetail from './card-product-detail';
import CardProductUpdate from './card-product-update';

const CardProductRoutes = () => (
  <ErrorBoundaryRoutes>
    <Route index element={<CardProduct />} />
    <Route path="new" element={<CardProductUpdate />} />
    <Route path=":id">
      <Route index element={<CardProductDetail />} />
      <Route path="edit" element={<CardProductUpdate />} />
      <Route path="delete" element={<CardProductDeleteDialog />} />
    </Route>
  </ErrorBoundaryRoutes>
);

export default CardProductRoutes;
