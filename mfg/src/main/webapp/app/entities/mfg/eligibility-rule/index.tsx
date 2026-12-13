import React from 'react';
import { Route } from 'react-router';

import ErrorBoundaryRoutes from 'app/shared/error/error-boundary-routes';

import EligibilityRule from './eligibility-rule';
import EligibilityRuleDeleteDialog from './eligibility-rule-delete-dialog';
import EligibilityRuleDetail from './eligibility-rule-detail';
import EligibilityRuleUpdate from './eligibility-rule-update';

const EligibilityRuleRoutes = () => (
  <ErrorBoundaryRoutes>
    <Route index element={<EligibilityRule />} />
    <Route path="new" element={<EligibilityRuleUpdate />} />
    <Route path=":id">
      <Route index element={<EligibilityRuleDetail />} />
      <Route path="edit" element={<EligibilityRuleUpdate />} />
      <Route path="delete" element={<EligibilityRuleDeleteDialog />} />
    </Route>
  </ErrorBoundaryRoutes>
);

export default EligibilityRuleRoutes;
