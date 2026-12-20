import { loadIcons } from './config/icon-loader';

loadIcons();

Object.assign(globalThis as any, {
  IS_REACT_ACT_ENVIRONMENT: true,
  SERVER_API_URL: '',
  VERSION: '0.0.1-test',
  DEVELOPMENT: false,
  MAPTILER_KEY: '',
});

if (!(globalThis as any)._virtualConsole) {
  (globalThis as any)._virtualConsole = { emit: () => false };
}
