import './docs.scss';

import React from 'react';
import { useSearchParams } from 'react-router';

import { isMicroserviceName } from 'app/shared/layout/menus/active-service';

const DocsPage = () => {
  const [searchParams] = useSearchParams();
  const service = searchParams.get('service');
  const src = isMicroserviceName(service) ? `../swagger-ui/index.html?service=${service}` : '../swagger-ui/index.html';

  return (
    <div>
      <iframe src={src} width="100%" height="800" title="Swagger UI" seamless style={{ border: 'none' }} data-cy="swagger-frame" />
    </div>
  );
};

export default DocsPage;
