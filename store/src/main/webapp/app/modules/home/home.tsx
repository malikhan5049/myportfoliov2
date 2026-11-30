import './home.scss';

import React, { useEffect, useRef, useState } from 'react';
import { Badge } from 'react-bootstrap';
import { Translate, translate } from 'react-jhipster';
import { ReducersMapObject, combineReducers } from '@reduxjs/toolkit';
import { useStore } from 'react-redux';

import type { InjectableStore } from 'app/config/store';
import { useAppDispatch, useAppSelector } from 'app/config/store';
import entitiesReducers from 'app/entities/reducers';
import { getEntities, reset } from 'app/entities/store/product/product.reducer';
import { IProduct } from 'app/shared/model/store/product.model';
import { ITEMS_PER_PAGE } from 'app/shared/util/pagination.constants';
import { REDIRECT_URL } from 'app/shared/util/url-utils';

import EntityCard from './entity-card';
import EntityFeed from './entity-feed';

const SORT = 'id,asc';

const Hero = ({ login }: { login?: string }) => (
  <header className="mb-4">
    <h1 className="display-5 fw-bold">
      <Translate contentKey="home.title">Reactive Store</Translate>
    </h1>
    <p className="lead mb-2">
      <Translate contentKey="home.subtitle">Products from the store service</Translate>
    </p>
    <p className="text-body-secondary mb-3">
      <Translate contentKey="home.intro">Browse the product catalog.</Translate>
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

const toImageSrc = (product: IProduct) => (product.image ? `data:${product.imageContentType};base64,${product.image}` : undefined);

const EMPTY_PRODUCTS: IProduct[] = [];

const ProductsPanel = () => {
  const dispatch = useAppDispatch();
  const products = useAppSelector(state => (state as any).store?.product?.entities ?? EMPTY_PRODUCTS);
  const totalItems = useAppSelector(state => (state as any).store?.product?.totalItems ?? 0);
  const loading = useAppSelector(state => (state as any).store?.product?.loading ?? false);
  const [paginationState, setPaginationState] = useState({ activePage: 1, itemsPerPage: ITEMS_PER_PAGE });
  const [accumulated, setAccumulated] = useState<IProduct[]>([]);
  // 0-based page of the in-flight request, or null when no request is outstanding.
  const requestedPageRef = useRef<number | null>(null);

  // The product reducer replaces `entities` on every response, so pages are merged here.
  // Declared before the mount effect so the initial (empty) render is never consumed;
  // `loading` guards the render caused by the reset + first request dispatch.
  useEffect(() => {
    if (requestedPageRef.current === null || loading) {
      return;
    }
    setAccumulated(existing => {
      const merged = new Map(existing.map(product => [product.id, product]));
      products.forEach(product => merged.set(product.id, product));
      return Array.from(merged.values());
    });
    requestedPageRef.current = null;
  }, [products, loading]);

  useEffect(() => {
    dispatch(reset());
    setAccumulated([]);
    requestedPageRef.current = 0;
    dispatch(getEntities({ page: 0, size: ITEMS_PER_PAGE, sort: SORT }));
    return () => {
      dispatch(reset());
    };
  }, [dispatch]);

  const handleLoadMore = () => {
    if (globalThis.scrollY <= 0 || requestedPageRef.current !== null) {
      return;
    }
    const nextPage = paginationState.activePage;
    requestedPageRef.current = nextPage;
    setPaginationState(state => ({ ...state, activePage: state.activePage + 1 }));
    dispatch(getEntities({ page: nextPage, size: paginationState.itemsPerPage, sort: SORT }));
  };

  const hasMore = Number.isFinite(totalItems) && accumulated.length < totalItems;

  const items = accumulated.map(product => (
    <EntityCard
      key={product.id}
      title={product.title ?? ''}
      href={`/store/product/${product.id}`}
      meta={product.price != null ? translate('home.card.price', { price: product.price.toFixed(2) }) : undefined}
      imageSrc={toImageSrc(product)}
    />
  ));

  return (
    <section aria-labelledby="home-products-heading" className="mt-4">
      <h2 id="home-products-heading" className="h3 mb-3">
        <Translate contentKey="home.sections.products">Products</Translate>
      </h2>
      <EntityFeed
        items={items}
        hasMore={hasMore}
        onLoadMore={handleLoadMore}
        emptyMessageKey="home.feed.empty"
        endMessageKey="home.feed.end"
        loaderMessageKey="home.feed.loading"
        scrollable
        loading={loading}
      />
    </section>
  );
};

export const Home = () => {
  const store = useStore() as InjectableStore;
  if (typeof store.injectReducer === 'function') {
    store.injectReducer('store', combineReducers(entitiesReducers as ReducersMapObject));
  }
  const account = useAppSelector(state => state.authentication.account);
  const isAuthenticated = useAppSelector(state => state.authentication.isAuthenticated);

  useEffect(() => {
    const redirectURL = localStorage.getItem(REDIRECT_URL);
    if (redirectURL) {
      localStorage.removeItem(REDIRECT_URL);
      location.href = `${location.origin}${redirectURL}`;
    }
  });

  return (
    <div className="store-home">
      <Hero login={isAuthenticated ? account?.login : undefined} />
      {!isAuthenticated ? (
        <p className="text-body-secondary">
          <Translate contentKey="home.login.prompt" />
        </p>
      ) : (
        <ProductsPanel />
      )}
    </div>
  );
};

export default Home;
