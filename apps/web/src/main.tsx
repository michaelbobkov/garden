import '@gravity-ui/uikit/styles/styles.css';
import { ThemeProvider } from '@gravity-ui/uikit';
import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { createApiClient } from './api/client';
import { App } from './app/App';
import { loadEnv } from './config/env';
import './styles.css';

const env = loadEnv();
const root = document.getElementById('root');
if (root === null) throw new Error('#root element missing');

createRoot(root).render(
  <StrictMode>
    <ThemeProvider theme="system">
      <App
        api={createApiClient(env.apiBasePath)}
        statusPollMs={env.statusPollMs}
        runPollMs={env.runPollMs}
      />
    </ThemeProvider>
  </StrictMode>,
);
