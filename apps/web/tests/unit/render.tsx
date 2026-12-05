import { ThemeProvider } from '@gravity-ui/uikit';
import { render, type RenderResult } from '@testing-library/react';
import type { ReactElement } from 'react';

export function renderWithTheme(ui: ReactElement): RenderResult {
  return render(<ThemeProvider theme="light">{ui}</ThemeProvider>);
}
