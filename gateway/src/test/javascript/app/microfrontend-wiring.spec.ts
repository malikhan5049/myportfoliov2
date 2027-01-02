import fs from 'node:fs';
import path from 'node:path';

import { describe, expect, it } from 'vitest';

const appDir = path.resolve(process.cwd(), 'src/main/webapp/app');

if (!fs.existsSync(path.join(appDir, 'index.tsx'))) {
  throw new Error(`Could not find the webapp sources under ${appDir}. Run the tests from the gateway workspace root.`);
}

const readAppFile = (relativePath: string) => fs.readFileSync(path.join(appDir, relativePath), 'utf8');

const readRemoteFederationConfig = (remote: string) =>
  fs.readFileSync(path.resolve(process.cwd(), '..', remote, 'module-federation.config.ts'), 'utf8');

const registeredRemotes = () => {
  const indexSource = readAppFile('index.tsx');
  const start = indexSource.indexOf('registerRemotes([');
  const end = indexSource.indexOf(']);', start);
  if (start === -1 || end === -1) {
    throw new Error('Could not locate the registerRemotes([...]) block in app/index.tsx');
  }
  const registerRemotesCall = indexSource.slice(start, end);
  return Array.from(registerRemotesCall.matchAll(/name:\s*'([^']+)'/g), match => match[1]);
};

/**
 * The remotes the shell actually loads: every `<remote>/...` named in a `loadRemote(...)` call in the
 * routing or the entities menu. Derived from the sources rather than listed by hand, so registering a
 * remote without routing and loading it fails the test below.
 */
const loadedRemotes = () => {
  const sources = [readAppFile('routes.tsx'), readAppFile('shared/layout/menus/entities.tsx')];
  const names = sources.flatMap(source => Array.from(source.matchAll(/loadRemote<[^>]*>\('([^/']+)\/[^']*'\)/g), match => match[1]));
  return Array.from(new Set(names)).sort();
};

describe('microfrontend wiring', () => {
  const remotes = registeredRemotes();
  const routesSource = readAppFile('routes.tsx');
  const entitiesMenuSource = readAppFile('shared/layout/menus/entities.tsx');

  it('registers exactly the remotes it routes and loads', () => {
    const registered = Array.from(new Set(remotes)).sort();
    const loaded = loadedRemotes();

    // Both directions at once, so a failure names the offending remote and the side it is missing from.
    expect({
      'loaded but not registered': loaded.filter(name => !registered.includes(name)),
      'registered but not loaded': registered.filter(name => !loaded.includes(name)),
    }).toEqual({
      'loaded but not registered': [],
      'registered but not loaded': [],
    });
    expect(loaded).toEqual(registered);
  });

  it('exposes the mfg public browse remote', () => {
    expect(readRemoteFederationConfig('mfg')).toContain(`'./browse': './app/modules/browse/browse'`);
    expect(routesSource).toContain(`loadRemote<any>('mfg/browse')`);
  });

  it('mounts /mfg/browse/* unguarded and strictly before /mfg/*', () => {
    const browseRoute = 'path="mfg/browse/*"';
    const mfgSplatRoute = 'path="mfg/*"';
    expect(routesSource).toContain(browseRoute);
    expect(routesSource.indexOf(browseRoute)).toBeGreaterThan(-1);
    expect(routesSource.indexOf(browseRoute)).toBeLessThan(routesSource.indexOf(mfgSplatRoute));
    // The browse route renders MfgBrowse directly, not inside the PrivateRoute wrapper.
    expect(routesSource).toContain('<Route path="mfg/browse/*" element={<MfgBrowse />} />');
  });

  it('exposes the mfg public plan remote', () => {
    expect(readRemoteFederationConfig('mfg')).toContain(`'./plan': './app/modules/plan/plan'`);
    expect(routesSource).toContain(`loadRemote<any>('mfg/plan')`);
  });

  it('mounts /mfg/plan/* unguarded and strictly before /mfg/*', () => {
    const planRoute = 'path="mfg/plan/*"';
    const mfgSplatRoute = 'path="mfg/*"';
    expect(routesSource).toContain(planRoute);
    expect(routesSource.indexOf(planRoute)).toBeGreaterThan(-1);
    expect(routesSource.indexOf(planRoute)).toBeLessThan(routesSource.indexOf(mfgSplatRoute));
    expect(routesSource).toContain('<Route path="mfg/plan/*" element={<MfgPlan />} />');
  });

  it('exposes the mfg public calendar remote', () => {
    expect(readRemoteFederationConfig('mfg')).toContain(`'./calendar': './app/modules/calendar/calendar'`);
    expect(routesSource).toContain(`loadRemote<any>('mfg/calendar')`);
  });

  it('mounts /mfg/calendar/* unguarded and strictly before /mfg/*', () => {
    const calendarRoute = 'path="mfg/calendar/*"';
    const mfgSplatRoute = 'path="mfg/*"';
    expect(routesSource).toContain(calendarRoute);
    expect(routesSource.indexOf(calendarRoute)).toBeGreaterThan(-1);
    expect(routesSource.indexOf(calendarRoute)).toBeLessThan(routesSource.indexOf(mfgSplatRoute));
    expect(routesSource).toContain('<Route path="mfg/calendar/*" element={<MfgCalendar />} />');
  });

  it('exposes the mfg favourites remote', () => {
    expect(readRemoteFederationConfig('mfg')).toContain(`'./favourites': './app/modules/favourites/favourites'`);
    expect(routesSource).toContain(`loadRemote<any>('mfg/favourites')`);
  });

  it('mounts /mfg/favourites/* unguarded and strictly before /mfg/*', () => {
    const favouritesRoute = 'path="mfg/favourites/*"';
    const mfgSplatRoute = 'path="mfg/*"';
    expect(routesSource).toContain(favouritesRoute);
    expect(routesSource.indexOf(favouritesRoute)).toBeGreaterThan(-1);
    expect(routesSource.indexOf(favouritesRoute)).toBeLessThan(routesSource.indexOf(mfgSplatRoute));
    expect(routesSource).toContain('<Route path="mfg/favourites/*" element={<MfgFavourites />} />');
  });

  remotes.forEach(remote => {
    it(`routes "${remote}" through a dedicated route`, () => {
      expect(routesSource).toContain(`path="${remote}/*"`);
      expect(routesSource).toContain(`loadRemote<any>('${remote}/entities-routes')`);
    });

    it(`exposes the "${remote}" landing page`, () => {
      expect(readRemoteFederationConfig(remote)).toContain(`'./landing': './app/modules/home/home'`);
      expect(readRemoteFederationConfig(remote)).toContain(`'./landing-menu-links'`);
      expect(routesSource).toContain(`loadRemote<any>('${remote}/landing')`);
    });

    it(`routes the "${remote}" landing before the splat route`, () => {
      const landingRoute = `path="${remote}"`;
      const splatRoute = `path="${remote}/*"`;
      expect(routesSource).toContain(landingRoute);
      expect(routesSource.indexOf(landingRoute)).toBeLessThan(routesSource.indexOf(splatRoute));
    });

    it(`mounts the "${remote}" landing unguarded while "${remote}/*" stays guarded`, () => {
      const landingRoute = `<Route path="${remote}" element={<landingRemotes.${remote} />} />`;
      expect(routesSource).toContain(landingRoute);

      const landingIndex = routesSource.indexOf(landingRoute);
      const splatIndex = routesSource.indexOf(`path="${remote}/*"`);
      expect(landingIndex).toBeGreaterThan(-1);
      expect(landingIndex).toBeLessThan(splatIndex);

      // The splat route keeps its PrivateRoute wrapper; only the exact landing is public.
      const splatBlock = routesSource.slice(splatIndex, routesSource.indexOf('/>', splatIndex));
      expect(splatBlock).toContain('<PrivateRoute hasAnyAuthorities={[Authority.USER]}>');
    });

    it(`lists "${remote}" in the entities menu`, () => {
      expect(entitiesMenuSource).toContain(`loadRemote<any>('${remote}/entities-menu')`);
    });

    it(`resolves the "${remote}" shared mappings from the Vite root`, () => {
      const config = readRemoteFederationConfig(remote);
      expect(config).toContain('import: `./${map}`');
      expect(config).not.toContain('./src/main/webapp/');
    });
  });
});
