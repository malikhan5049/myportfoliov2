import React from 'react';

import { ReducersMapObject, combineReducers } from '@reduxjs/toolkit';
import { useStore } from 'react-redux';

import type { InjectableStore } from 'app/config/store';
import entitiesReducers from 'app/entities/reducers';
import { PostLoginRedirect } from 'app/shared/auth/post-login-redirect';

import { Landing } from './landing';

export const LandingRoute = () => {
  // Use the store provided by the host application, microfrontends must not rely on module singletons.
  // The landing feed reads the entities reducers under the `gateway` namespace, the same one
  // `app/entities/routes.tsx` injects, so that slice must exist before the first render — a cold load
  // straight onto `/` never passes through the entities router. Injecting during render (not in an
  // effect) keeps the very first selector call from reading an undefined slice.
  const store = useStore() as InjectableStore;
  store.injectReducer('gateway', combineReducers(entitiesReducers as ReducersMapObject));
  return (
    <>
      <PostLoginRedirect />
      <Landing />
    </>
  );
};

export default LandingRoute;
