import React from 'react';
import { Translate, translate } from 'react-jhipster';

import MenuItem from 'app/shared/layout/menus/menu-item';

import { MicroserviceName } from './active-service';
import { NavDropdown } from './menu-components';

const adminMenuItems = () => (
  <>
    <MenuItem icon="user-shield" to="/authority">
      <Translate contentKey="global.menu.entities.adminAuthority">Authority</Translate>
    </MenuItem>
    <MenuItem icon="road" to="/admin/gateway">
      <Translate contentKey="global.menu.admin.gateway">Gateway</Translate>
    </MenuItem>
    <MenuItem icon="tachometer-alt" to="/admin/metrics">
      <Translate contentKey="global.menu.admin.metrics">Metrics</Translate>
    </MenuItem>
    <MenuItem icon="heart" to="/admin/health">
      <Translate contentKey="global.menu.admin.health">Health</Translate>
    </MenuItem>
    <MenuItem icon="cogs" to="/admin/configuration">
      <Translate contentKey="global.menu.admin.configuration">Configuration</Translate>
    </MenuItem>
    <MenuItem icon="tasks" to="/admin/logs">
      <Translate contentKey="global.menu.admin.logs">Logs</Translate>
    </MenuItem>
    {/* jhipster-needle-add-element-to-admin-menu - JHipster will add entities to the admin menu here */}
  </>
);

const openAPIItem = (service?: MicroserviceName) => (
  <MenuItem icon="book" to={service ? `/admin/docs?service=${service}` : '/admin/docs'}>
    <Translate contentKey="global.menu.admin.apidocs">API</Translate>
  </MenuItem>
);

export type AdminMenuScope = 'gateway' | 'service';

export interface IAdminMenuProps {
  showOpenAPI: boolean;
  /**
   * Gateway routes show the full gateway administration menu. Microfrontend routes only expose the
   * service's own admin submenu, which is the OpenAPI item shared by every remote.
   */
  scope?: AdminMenuScope;
  /** Remote microservice owning the current route, used to scope the OpenAPI docs link. */
  service?: MicroserviceName;
}

export const AdminMenu = ({ showOpenAPI, scope = 'gateway', service }: IAdminMenuProps) => (
  <NavDropdown icon="users-cog" name={translate('global.menu.admin.main')} id="admin-menu" data-cy="adminMenu">
    {scope === 'gateway' && adminMenuItems()}
    {showOpenAPI && openAPIItem(scope === 'service' ? service : undefined)}
  </NavDropdown>
);
