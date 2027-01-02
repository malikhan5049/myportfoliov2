import React from 'react';
import { useStore } from 'react-redux';
import { Route, Routes } from 'react-router';

import type { InjectableStore } from 'app/config/store';
import { registerTranslations } from 'app/shared/reducers/locale';

import { FavouritesPage } from './components/FavouritesPage';
import favouritesReducer from './store/favourites-slice';

import './favourites.scss';

// Register the microfrontend translations before the favourites screens are rendered by the host application.
await registerTranslations();

export { FavouritesPage };

const FavouritesModule = () => {
  // Use the store provided by the host application, microfrontends must not rely on module singletons.
  const store = useStore() as InjectableStore;
  store.injectReducer('favourites', favouritesReducer);
  return (
    <div className="favourites-module" data-testid="favourites-page">
      <Routes>
        <Route index element={<FavouritesPage />} />
        <Route path="*" element={<FavouritesPage />} />
      </Routes>
    </div>
  );
};

export default FavouritesModule;
