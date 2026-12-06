import React, { Suspense } from 'react';
import { translate } from 'react-jhipster';

import { loadRemote } from '@module-federation/runtime';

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

export const EntitiesMenu = () => (
  <NavDropdown
    icon="th-list"
    name={translate('global.menu.entities.main')}
    id="entity-menu"
    data-cy="entity"
    style={{ maxHeight: '80vh', overflow: 'auto' }}
  >
    <Suspense fallback={<div>loading...</div>}>
      <EntitiesMenuItems />
    </Suspense>
    <Suspense fallback={<div>loading...</div>}>
      <BlogEntitiesMenuItems />
    </Suspense>
    <Suspense fallback={<div>loading...</div>}>
      <StoreEntitiesMenuItems />
    </Suspense>
    <Suspense fallback={<div>loading...</div>}>
      <OrdersEntitiesMenuItems />
    </Suspense>
    <Suspense fallback={<div>loading...</div>}>
      <PaymentsEntitiesMenuItems />
    </Suspense>
  </NavDropdown>
);
