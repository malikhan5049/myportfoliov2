declare const VERSION: string;
declare const SERVER_API_URL: string;
declare const DEVELOPMENT: string;
declare module '*.json' {
  const value: any;
  export default value;
}

declare module '*.scss' {
  const content: { [className: string]: string };
  export default content;
}

declare module '*.css' {
  const content: { [className: string]: string };
  export default content;
}

declare module '@blog/entities-routes' {
  const _default: () => import('react').JSX.Element;
  export default _default;
}

declare module '@blog/entities-menu' {
  const _default: () => import('react').JSX.Element;
  export default _default;
}

declare module '@store/entities-routes' {
  const _default: () => import('react').JSX.Element;
  export default _default;
}

declare module '@store/entities-menu' {
  const _default: () => import('react').JSX.Element;
  export default _default;
}

declare module '@orders/entities-routes' {
  const _default: () => import('react').JSX.Element;
  export default _default;
}

declare module '@orders/entities-menu' {
  const _default: () => import('react').JSX.Element;
  export default _default;
}

declare module '@payments/entities-routes' {
  const _default: () => import('react').JSX.Element;
  export default _default;
}

declare module '@payments/entities-menu' {
  const _default: () => import('react').JSX.Element;
  export default _default;
}

declare module '@mfg/entities-routes' {
  const _default: () => import('react').JSX.Element;
  export default _default;
}

declare module '@mfg/entities-menu' {
  const _default: () => import('react').JSX.Element;
  export default _default;
}

declare module 'mfg/browse' {
  const _default: () => import('react').JSX.Element;
  export default _default;
}

declare module 'mfg/plan' {
  const _default: () => import('react').JSX.Element;
  export default _default;
}

declare module 'mfg/calendar' {
  const _default: () => import('react').JSX.Element;
  export default _default;
}

declare module 'mfg/favourites' {
  const _default: () => import('react').JSX.Element;
  export default _default;
}
