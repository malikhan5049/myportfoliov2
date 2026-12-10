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

describe('microfrontend wiring', () => {
  const remotes = registeredRemotes();
  const routesSource = readAppFile('routes.tsx');
  const entitiesMenuSource = readAppFile('shared/layout/menus/entities.tsx');

  it('registers the blog, store, orders and payments remotes', () => {
    expect(remotes).toEqual(expect.arrayContaining(['blog', 'store', 'orders', 'payments']));
  });

  remotes.forEach(remote => {
    it(`routes "${remote}" through a dedicated route`, () => {
      expect(routesSource).toContain(`path="${remote}/*"`);
      expect(routesSource).toContain(`loadRemote<any>('${remote}/entities-routes')`);
    });

    it(`exposes the "${remote}" landing page`, () => {
      expect(readRemoteFederationConfig(remote)).toContain(`'./landing': './app/modules/home/home'`);
      expect(routesSource).toContain(`loadRemote<any>('${remote}/landing')`);
    });

    it(`routes the "${remote}" landing before the splat route`, () => {
      const landingRoute = `path="${remote}"`;
      const splatRoute = `path="${remote}/*"`;
      expect(routesSource).toContain(landingRoute);
      expect(routesSource.indexOf(landingRoute)).toBeLessThan(routesSource.indexOf(splatRoute));
    });

    it(`lists "${remote}" in the entities menu`, () => {
      expect(entitiesMenuSource).toContain(`loadRemote<any>('${remote}/entities-menu')`);
    });
  });
});
