export const MESSAGE_ALERT_HEADER_NAME = 'x-paymentsapp-alert';
export const MESSAGE_ERROR_HEADER_NAME = 'x-paymentsapp-error';
export const MESSAGE_PARAM_HEADER_NAME = 'x-paymentsapp-params';
export const CSRF_TOKEN_HEADER_NAME = 'X-XSRF-TOKEN';
export const CSRF_TOKEN_COOKIE_NAME = 'XSRF-TOKEN';

export enum Authority {
  ADMIN = 'ROLE_ADMIN',
  USER = 'ROLE_USER',
}
