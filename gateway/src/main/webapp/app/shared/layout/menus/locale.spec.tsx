import React from 'react';
import { act, fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';

import { LocaleMenu } from './locale';

describe('LocaleMenu', () => {
  it('renders English and Arabic and reports the selected locale', async () => {
    const onClick = vi.fn();
    render(<LocaleMenu currentLocale="en" onClick={onClick} />);

    expect(screen.getAllByText('English').length).toBeGreaterThan(0);
    await act(async () => {
      fireEvent.click(screen.getByText('العربية'));
    });

    expect(onClick).toHaveBeenCalledWith('ar-ly');
  });
});
