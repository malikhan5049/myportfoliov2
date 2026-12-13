import React, { Suspense } from 'react';
import { translate } from 'react-jhipster';

import { loadRemote } from '@module-federation/runtime';

import { ActiveService, MicroserviceName } from './active-service';
import { NavDropdown } from './menu-components';

const EntitiesMenuItems = React.lazy(() => import('app/entities/menu').catch(() => import('app/shared/error/error-loading')));

const BlogEntitiesMenuItems = React.lazy(async () =>
  loadRemote<any>('blog/entities-menu').catch(() => import('app/shared/error/error-loading')),
);

const StoreEntitiesMenuItems = React.lazy(async () =>
  loadRemote<any>('store/entities-menu').catch(() => import('app/shared/error/error-loading')),
);

const OrdersEntitiesMenuItems = React.lazy(async () =>
  loadRemote<any>('orders/entities-menu').catch(() => import('app/shared/error/error-loading')),
);

const PaymentsEntitiesMenuItems = React.lazy(async () =>
  loadRemote<any>('payments/entities-menu').catch(() => import('app/shared/error/error-loading')),
);

const MfgEntitiesMenuItems = React.lazy(async () =>
  loadRemote<any>('mfg/entities-menu').catch(() => import('app/shared/error/error-loading')),
);

const loading = <div>loading...</div>;

/**
 * One lazy menu per remote, keyed by the `MicroserviceName` union. Adding a fifth service to that
 * union fails compilation here until its menu is registered, instead of silently falling through to
 * the gateway aggregate. Each entry keeps its own Suspense boundary so one slow remote cannot gate
 * the other menu items.
 */
const serviceEntitiesMenus: Record<MicroserviceName, () => React.ReactNode> = {
  blog: () => (
    <Suspense fallback={loading}>
      <BlogEntitiesMenuItems />
    </Suspense>
  ),
  store: () => (
    <Suspense fallback={loading}>
      <StoreEntitiesMenuItems />
    </Suspense>
  ),
  orders: () => (
    <Suspense fallback={loading}>
      <OrdersEntitiesMenuItems />
    </Suspense>
  ),
  payments: () => (
    <Suspense fallback={loading}>
      <PaymentsEntitiesMenuItems />
    </Suspense>
  ),
  mfg: () => (
    <Suspense fallback={loading}>
      <MfgEntitiesMenuItems />
    </Suspense>
  ),
};

/**
 * A service route shows only that service's entities. The gateway route has no entities of its own to
 * scope to, so it aggregates the gateway's own entities plus every remote service's entities.
 * Keep this mapping in sync with the remotes registered in `app/routes.tsx`.
 */
export const selectEntitiesMenu = (activeService: ActiveService) => {
  if (activeService === 'gateway') {
    return (
      <>
        <Suspense fallback={loading}>
          <EntitiesMenuItems />
        </Suspense>
        {serviceEntitiesMenus.blog()}
        {serviceEntitiesMenus.store()}
        {serviceEntitiesMenus.orders()}
        {serviceEntitiesMenus.payments()}
        {serviceEntitiesMenus.mfg()}
      </>
    );
  }
  return serviceEntitiesMenus[activeService]();
};

export interface IEntitiesMenuProps {
  activeService: ActiveService;
}

export const EntitiesMenu = ({ activeService }: IEntitiesMenuProps) => (
  <NavDropdown
    icon="th-list"
    name={translate('global.menu.entities.main')}
    id="entity-menu"
    data-cy="entity"
    style={{ maxHeight: '80vh', overflow: 'auto' }}
  >
    {selectEntitiesMenu(activeService)}
  </NavDropdown>
);
