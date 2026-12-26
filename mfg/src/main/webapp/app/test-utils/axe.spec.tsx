import React from 'react';
import { cleanup, render } from '@testing-library/react';
import { afterEach, describe, expect, it } from 'vitest';

import { runAxe, summarizeAxeViolations } from './axe';

afterEach(() => {
  cleanup();
});

describe('runAxe', () => {
  it('reports no violations for a simple accessible button', async () => {
    const { container } = render(
      <main>
        <h1>Accessible heading</h1>
        <button type="button">Save</button>
      </main>,
    );

    const violations = await runAxe(container);

    expect(summarizeAxeViolations(violations)).toEqual([]);
  });

  it('reports real violations for an unlabelled icon-only button', async () => {
    const { container } = render(
      <main>
        <h1>Accessible heading</h1>
        <button type="button" />
      </main>,
    );

    const violations = await runAxe(container);
    const ids = summarizeAxeViolations(violations).map(violation => violation.id);

    expect(ids).toContain('button-name');
  });
});
