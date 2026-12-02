import './home.scss';

import React, { useEffect, useState } from 'react';
import { Badge } from 'react-bootstrap';
import { Translate, getPaginationState, translate } from 'react-jhipster';
import dayjs from 'dayjs';
import { useLocation } from 'react-router';
import { ReducersMapObject, combineReducers } from '@reduxjs/toolkit';
import { useStore } from 'react-redux';

import type { InjectableStore } from 'app/config/store';
import { useAppDispatch, useAppSelector } from 'app/config/store';
import entitiesReducers from 'app/entities/reducers';
import { getEntities as getOrders, reset as resetOrders } from 'app/entities/orders/order/order.reducer';
import { IOrder } from 'app/shared/model/orders/order.model';
import { ITEMS_PER_PAGE } from 'app/shared/util/pagination.constants';
import { REDIRECT_URL } from 'app/shared/util/url-utils';

import EntityCard from './entity-card';
import EntityFeed from './entity-feed';

// Orders default to newest first so the feed matches the hero copy; an explicit
// `?sort=`/`?order=` query param still wins because `getPaginationState` reads it first.
const DEFAULT_SORT_FIELD = 'id';
const DEFAULT_ORDER = 'desc';

const joinMeta = (...parts: (string | undefined)[]) => parts.filter(Boolean).join(' · ');

const Hero = ({ login }: { login?: string }) => (
  <header className="mb-4">
    <h1 className="display-5 fw-bold">
      <Translate contentKey="home.landing.title">Reactive Orders</Translate>
    </h1>
    <p className="lead mb-2">
      <Translate contentKey="home.landing.subtitle">Orders from the orders service</Translate>
    </p>
    <p className="text-body-secondary mb-3">
      <Translate contentKey="home.landing.intro">Browse the latest orders.</Translate>
    </p>
    {login ? (
      <p className="mb-0">
        <Badge bg="success" className="fw-normal">
          <Translate contentKey="home.logged.message" interpolate={{ username: login }} />
        </Badge>
      </p>
    ) : null}
  </header>
);

const EMPTY_ORDERS: IOrder[] = [];
const EMPTY_LINKS: Record<string, number> = {};

const OrdersPanel = () => {
  const dispatch = useAppDispatch();
  const pageLocation = useLocation();
  const [paginationState, setPaginationState] = useState(() =>
    getPaginationState(pageLocation, ITEMS_PER_PAGE, DEFAULT_SORT_FIELD, DEFAULT_ORDER),
  );
  const orders = useAppSelector(state => (state as any).orders?.order?.entities ?? EMPTY_ORDERS);
  const links = useAppSelector(state => (state as any).orders?.order?.links ?? EMPTY_LINKS);
  const loading = useAppSelector(state => (state as any).orders?.order?.loading ?? false);
  const { activePage, itemsPerPage, sort, order } = paginationState;

  useEffect(() => {
    dispatch(getOrders({ page: activePage - 1, size: itemsPerPage, sort: `${sort},${order}` }));
  }, [dispatch, activePage, itemsPerPage, sort, order]);

  useEffect(
    () => () => {
      dispatch(resetOrders());
    },
    [dispatch],
  );

  const handleLoadMore = () => {
    if (globalThis.scrollY > 0) {
      setPaginationState(state => ({ ...state, activePage: state.activePage + 1 }));
    }
  };

  const items = orders.map(entity => {
    const date = entity.orderDate ? dayjs(entity.orderDate).format('LL') : undefined;
    const total = entity.totalAmount != null ? translate('home.card.total', { amount: entity.totalAmount.toFixed(2) }) : undefined;
    return (
      <EntityCard
        key={entity.id}
        title={entity.orderNumber ?? ''}
        href={`/orders/order/${entity.id}`}
        meta={joinMeta(date, total) || undefined}
      />
    );
  });

  return (
    <EntityFeed
      items={items}
      hasMore={activePage - 1 < links.next}
      onLoadMore={handleLoadMore}
      emptyMessageKey="home.feed.empty"
      endMessageKey="home.feed.end"
      loaderMessageKey="home.feed.loading"
      scrollable
      loading={loading}
    />
  );
};

export const Home = () => {
  const store = useStore() as InjectableStore;
  if (typeof store.injectReducer === 'function') {
    store.injectReducer('orders', combineReducers(entitiesReducers as ReducersMapObject));
  }
  const account = useAppSelector(state => state.authentication.account);
  const isAuthenticated = useAppSelector(state => state.authentication.isAuthenticated);
  const pageLocation = useLocation();

  useEffect(() => {
    const redirectURL = localStorage.getItem(REDIRECT_URL);
    if (redirectURL) {
      localStorage.removeItem(REDIRECT_URL);
      // Avoid a redundant full page reload when the stored target is the page we are
      // already on (e.g. login was initiated from the home page itself).
      if (redirectURL !== `${location.pathname}${location.search}`) {
        location.href = `${location.origin}${redirectURL}`;
      }
    }
  }, [pageLocation]);

  return (
    <div className="orders-home">
      <Hero login={isAuthenticated ? account?.login : undefined} />
      {!isAuthenticated ? (
        <p className="text-body-secondary">
          <Translate contentKey="home.login.prompt" />
        </p>
      ) : (
        <OrdersPanel />
      )}
    </div>
  );
};

export default Home;
