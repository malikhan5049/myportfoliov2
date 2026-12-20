import './header.scss';

import React, { useEffect, useRef } from 'react';
import { Nav } from 'react-bootstrap';
import { Storage, Translate } from 'react-jhipster';

import LoadingBar, { LoadingBarRef } from 'react-top-loading-bar';

import { useAppDispatch, useAppSelector } from 'app/config/store';
import { setLocale } from 'app/shared/reducers/locale';
import { AccountMenu, AdminMenu, EntitiesMenu, LocaleMenu, SettingsMenu } from '../menus';

import { isMicroserviceName } from '../menus/active-service';
import { useServiceScope } from '../service-scope';

import { Brand, Home } from './header-components';

export interface IHeaderProps {
  isAuthenticated: boolean;
  isAdmin: boolean;
  ribbonEnv: string;
  isInProduction: boolean;
  isOpenAPIEnabled: boolean;
  currentLocale: string;
}

const Header = (props: IHeaderProps) => {
  const dispatch = useAppDispatch();

  const handleLocaleChange = langKey => {
    Storage.session.set('locale', langKey);
    dispatch(setLocale(langKey));
  };

  const loadingBarRef = useRef<LoadingBarRef>(null);
  const loadingCount = useAppSelector(state => state.loadingBar.count);

  // The entities and administration menus share the tab's scope, so browsing a remote's entities from
  // the gateway keeps gateway context even though the route is now a service route.
  const menuScope = useServiceScope();
  const isServiceScope = menuScope !== 'gateway';
  // Inside a microfrontend the Home rail link returns to that service's landing page; gateway context
  // (including remote entities browsed from the gateway menu) keeps the gateway landing page.
  const homeTo = isServiceScope ? `/${menuScope}` : '/';
  // A microfrontend only owns the OpenAPI admin item, so hide its empty administration menu otherwise.
  const showAdminMenu = props.isAdmin && (!isServiceScope || props.isOpenAPIEnabled);

  useEffect(() => {
    if (loadingCount > 0) {
      loadingBarRef.current?.continuousStart();
    } else {
      loadingBarRef.current?.complete();
    }
  }, [loadingCount]);

  const renderDevRibbon = () =>
    !props.isInProduction && (
      <div className="ribbon-container">
        <div className="ribbon dev">
          <a href="">
            <Translate contentKey={`global.ribbon.${props.ribbonEnv}`} />
          </a>
        </div>
      </div>
    );

  /* jhipster-needle-add-element-to-menu - JHipster will add new menu items here */

  return (
    <div id="app-header">
      {renderDevRibbon()}
      <LoadingBar ref={loadingBarRef} className="loading-bar" color="#a855f7" />
      <nav data-cy="navbar" className="jh-sidebar">
        <div className="jh-sidebar-inner">
          <Brand to={homeTo} titleKey={`global.service.${menuScope}`} />
          <Nav className="jh-sidebar-nav flex-column">
            <Home to={homeTo} end={!isServiceScope} />
            {props.isAuthenticated && props.isAdmin && <EntitiesMenu activeService={menuScope} />}
            {props.isAuthenticated && showAdminMenu && (
              <AdminMenu
                showOpenAPI={props.isOpenAPIEnabled}
                scope={isServiceScope ? 'service' : 'gateway'}
                service={isServiceScope && isMicroserviceName(menuScope) ? menuScope : undefined}
              />
            )}
            <LocaleMenu currentLocale={props.currentLocale} onClick={handleLocaleChange} />
            <SettingsMenu isAuthenticated={props.isAuthenticated} />
            {!props.isAuthenticated && <AccountMenu />}
          </Nav>
        </div>
      </nav>
    </div>
  );
};

export default Header;
