import fs from 'node:fs';
import path from 'node:path';

import { describe, expect, it } from 'vitest';

import { MICROSERVICE_ROUTES } from '../../../main/webapp/app/shared/layout/menus/active-service';

const html = fs.readFileSync(path.resolve(process.cwd(), 'src/main/webapp/swagger-ui/index.html'), 'utf8');

const scopedServicesLiteral = () => {
  const match = html.match(/const SCOPED_SERVICES = (\[[^\]]*\]);/);
  if (!match) {
    throw new Error('Could not locate the SCOPED_SERVICES literal in src/main/webapp/swagger-ui/index.html');
  }
  return JSON.parse(match[1].replace(/'/g, '"')) as string[];
};

describe('gateway swagger-ui docs scoping', () => {
  it('reads the service scope from the query string', () => {
    expect(html).toContain(`new URLSearchParams(window.location.search).get('service')`);
  });

  it('only accepts the four remote names', () => {
    expect(html).toContain(`const SCOPED_SERVICES = ['blog', 'store', 'orders', 'payments', 'mfg'];`);
    expect(html).toContain('SCOPED_SERVICES.includes(value) ? value : null');
  });

  it('keeps the static SCOPED_SERVICES list in sync with MICROSERVICE_ROUTES', () => {
    expect(scopedServicesLiteral()).toEqual([...MICROSERVICE_ROUTES]);
  });

  it('builds scoped definition URLs under the service proxy', () => {
    expect(html).toContain('const servicePath = `/services/${service}`;');
    expect(html).toContain('`${servicePath}/management/jhiopenapigroups`');
    expect(html).toContain('`${servicePath}/${baseUrl}/${group}`');
    expect(html).toContain('`${servicePath}/${baseUrl}`');
  });

  it('keeps the platform-wide discovery path for unscoped visits', () => {
    expect(html).toContain(`axios.get('/management/health/discoveryComposite', axiosConfig)`);
    expect(html).toContain('fetchUrls(serverBaseUri, axiosConfig, baseUrl)');
  });
});
