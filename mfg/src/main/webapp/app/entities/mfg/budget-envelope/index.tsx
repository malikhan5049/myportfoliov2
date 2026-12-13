import React from 'react';
import { Route } from 'react-router';

import ErrorBoundaryRoutes from 'app/shared/error/error-boundary-routes';

import BudgetEnvelope from './budget-envelope';
import BudgetEnvelopeDeleteDialog from './budget-envelope-delete-dialog';
import BudgetEnvelopeDetail from './budget-envelope-detail';
import BudgetEnvelopeUpdate from './budget-envelope-update';

const BudgetEnvelopeRoutes = () => (
  <ErrorBoundaryRoutes>
    <Route index element={<BudgetEnvelope />} />
    <Route path="new" element={<BudgetEnvelopeUpdate />} />
    <Route path=":id">
      <Route index element={<BudgetEnvelopeDetail />} />
      <Route path="edit" element={<BudgetEnvelopeUpdate />} />
      <Route path="delete" element={<BudgetEnvelopeDeleteDialog />} />
    </Route>
  </ErrorBoundaryRoutes>
);

export default BudgetEnvelopeRoutes;
