import { describe, expect, it } from 'vitest';

import { act, renderHook } from '@testing-library/react';

import { useEntitiesScope } from './entities-scope';

type HookProps = { path: string };

const renderScope = (pathname: string) => renderHook(({ path }: HookProps) => useEntitiesScope(path), { initialProps: { path: pathname } });
describe('useEntitiesScope', () => {
  it('scopes a gateway route to the gateway', () => {
    const { result } = renderScope('/');

    expect(result.current.scope).toBe('gateway');
  });

  it('scopes a directly loaded service route to that service', () => {
    const { result } = renderScope('/blog/post/5');

    expect(result.current.scope).toBe('blog');
  });

  it('keeps the gateway scope when navigation starts in the gateway entities menu', () => {
    const { result, rerender } = renderScope('/');

    act(() => result.current.onMenuNavigation());
    rerender({ path: '/blog/post/5' });

    expect(result.current.scope).toBe('gateway');
  });

  it('keeps the gateway scope while browsing from one service entity menu to another', () => {
    const { result, rerender } = renderScope('/');

    act(() => result.current.onMenuNavigation());
    rerender({ path: '/blog/post/5' });
    rerender({ path: '/store' });

    expect(result.current.scope).toBe('gateway');
  });

  it('releases the gateway scope once a gateway route is visited again', () => {
    const { result, rerender } = renderScope('/');

    act(() => result.current.onMenuNavigation());
    rerender({ path: '/blog/post/5' });
    rerender({ path: '/admin/metrics' });
    expect(result.current.scope).toBe('gateway');
    rerender({ path: '/store' });

    expect(result.current.scope).toBe('store');
  });

  it('never widens the scope from a service entities menu', () => {
    const { result, rerender } = renderScope('/blog');

    act(() => result.current.onMenuNavigation());
    rerender({ path: '/blog/post/5' });

    expect(result.current.scope).toBe('blog');
  });
});
