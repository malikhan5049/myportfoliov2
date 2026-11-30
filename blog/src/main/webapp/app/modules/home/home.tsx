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
import { getEntities as getBlogs, reset as resetBlogs } from 'app/entities/blog/blog/blog.reducer';
import { getEntities as getPosts, reset as resetPosts } from 'app/entities/blog/post/post.reducer';
import { getEntities as getTags, reset as resetTags } from 'app/entities/blog/tag/tag.reducer';
import { REDIRECT_URL } from 'app/shared/util/url-utils';
import { ITEMS_PER_PAGE } from 'app/shared/util/pagination.constants';

import EntityCard from './entity-card';
import EntityFeed from './entity-feed';

type TabKey = 'blogs' | 'posts' | 'tags';

const TABS: TabKey[] = ['blogs', 'posts', 'tags'];

// Posts and tags default to newest first so the feeds match the hero copy; an explicit
// `?sort=`/`?order=` query param still wins because `getPaginationState` reads it first.
const DEFAULT_SORT_FIELD = 'id';
const DEFAULT_ORDER = 'desc';

const joinMeta = (...parts: (string | undefined)[]) => parts.filter(Boolean).join(' · ');

const Hero = ({ login }: { login?: string }) => (
  <header className="mb-4">
    <h1 className="display-5 fw-bold">
      <Translate contentKey="home.title">Reactive Blog</Translate>
    </h1>
    <p className="lead mb-2">
      <Translate contentKey="home.subtitle">Posts, tags and blogs from the blog service</Translate>
    </p>
    <p className="text-body-secondary mb-3">
      <Translate contentKey="home.intro">Browse the latest posts and tags.</Translate>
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

const EMPTY_ENTITIES: any[] = [];
const EMPTY_LINKS: Record<string, number> = {};

const BlogsPanel = () => {
  const dispatch = useAppDispatch();
  const blogs = useAppSelector(state => (state as any).blog?.blog?.entities ?? EMPTY_ENTITIES);
  const loading = useAppSelector(state => (state as any).blog?.blog?.loading ?? false);

  useEffect(() => {
    dispatch(getBlogs({ sort: 'id,desc' }));
    return () => {
      dispatch(resetBlogs());
    };
  }, [dispatch]);

  const items = blogs.map(blog => {
    const meta = joinMeta(blog.handle, blog.user?.login ? translate('home.card.by', { name: blog.user.login }) : undefined);
    return <EntityCard key={blog.id} title={blog.name ?? ''} href={`/blog/blog/${blog.id}`} meta={meta || undefined} />;
  });

  return (
    <EntityFeed
      items={items}
      hasMore={false}
      emptyMessageKey="home.feed.empty"
      endMessageKey="home.feed.end"
      loaderMessageKey="home.feed.loading"
      loading={loading}
    />
  );
};

const PostsPanel = () => {
  const dispatch = useAppDispatch();
  const pageLocation = useLocation();
  const [paginationState, setPaginationState] = useState(() =>
    getPaginationState(pageLocation, ITEMS_PER_PAGE, DEFAULT_SORT_FIELD, DEFAULT_ORDER),
  );
  const posts = useAppSelector(state => (state as any).blog?.post?.entities ?? EMPTY_ENTITIES);
  const links = useAppSelector(state => (state as any).blog?.post?.links ?? EMPTY_LINKS);
  const loading = useAppSelector(state => (state as any).blog?.post?.loading ?? false);
  const { activePage, itemsPerPage, sort, order } = paginationState;

  useEffect(() => {
    dispatch(getPosts({ page: activePage - 1, size: itemsPerPage, sort: `${sort},${order}` }));
  }, [dispatch, activePage, itemsPerPage, sort, order]);

  useEffect(
    () => () => {
      dispatch(resetPosts());
    },
    [dispatch],
  );

  const handleLoadMore = () => {
    if (globalThis.scrollY > 0) {
      setPaginationState(state => ({ ...state, activePage: state.activePage + 1 }));
    }
  };

  const items = posts.map(post => {
    const date = post.date ? dayjs(post.date).format('LL') : undefined;
    const pills = (post.tags ?? [])
      .slice(0, 3)
      .map(tag => tag.name)
      .filter((name): name is string => Boolean(name));
    return (
      <EntityCard
        key={post.id}
        title={post.title ?? ''}
        href={`/blog/post/${post.id}`}
        meta={joinMeta(date, post.blog?.name) || undefined}
        pills={pills}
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

const TagsPanel = () => {
  const dispatch = useAppDispatch();
  const pageLocation = useLocation();
  const [paginationState, setPaginationState] = useState(() =>
    getPaginationState(pageLocation, ITEMS_PER_PAGE, DEFAULT_SORT_FIELD, DEFAULT_ORDER),
  );
  const tags = useAppSelector(state => (state as any).blog?.tag?.entities ?? EMPTY_ENTITIES);
  const links = useAppSelector(state => (state as any).blog?.tag?.links ?? EMPTY_LINKS);
  const loading = useAppSelector(state => (state as any).blog?.tag?.loading ?? false);
  const { activePage, itemsPerPage, sort, order } = paginationState;

  useEffect(() => {
    dispatch(getTags({ page: activePage - 1, size: itemsPerPage, sort: `${sort},${order}` }));
  }, [dispatch, activePage, itemsPerPage, sort, order]);

  useEffect(
    () => () => {
      dispatch(resetTags());
    },
    [dispatch],
  );

  const handleLoadMore = () => {
    if (globalThis.scrollY > 0) {
      setPaginationState(state => ({ ...state, activePage: state.activePage + 1 }));
    }
  };

  const items = tags.map(tag => <EntityCard key={tag.id} title={tag.name ?? ''} href={`/blog/tag/${tag.id}`} />);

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
    store.injectReducer('blog', combineReducers(entitiesReducers as ReducersMapObject));
  }
  const account = useAppSelector(state => state.authentication.account);
  const isAuthenticated = useAppSelector(state => state.authentication.isAuthenticated);
  const [activeTab, setActiveTab] = useState<TabKey>('posts');

  useEffect(() => {
    const redirectURL = localStorage.getItem(REDIRECT_URL);
    if (redirectURL) {
      localStorage.removeItem(REDIRECT_URL);
      location.href = `${location.origin}${redirectURL}`;
    }
  });

  return (
    <div className="blog-home">
      <Hero login={isAuthenticated ? account?.login : undefined} />
      {!isAuthenticated ? (
        <p className="text-body-secondary">
          <Translate contentKey="home.login.prompt" />
        </p>
      ) : (
        <>
          <div role="tablist" className="nav nav-tabs mb-4">
            {TABS.map(tab => (
              <button
                key={tab}
                type="button"
                role="tab"
                id={`home-tab-${tab}`}
                aria-selected={activeTab === tab}
                aria-controls="home-panel"
                className={`nav-link ${activeTab === tab ? 'active' : ''}`}
                onClick={() => setActiveTab(tab)}
              >
                <Translate contentKey={`home.sections.${tab}`} />
              </button>
            ))}
          </div>
          <div role="tabpanel" id="home-panel" aria-labelledby={`home-tab-${activeTab}`}>
            <h2 className="visually-hidden">
              <Translate contentKey={`home.sections.${activeTab}`} />
            </h2>
            {activeTab === 'blogs' ? <BlogsPanel /> : null}
            {activeTab === 'posts' ? <PostsPanel /> : null}
            {activeTab === 'tags' ? <TagsPanel /> : null}
          </div>
        </>
      )}
    </div>
  );
};

export default Home;
