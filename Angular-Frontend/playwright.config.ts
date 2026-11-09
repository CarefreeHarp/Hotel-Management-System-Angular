// Ejecutar desde Angular-Frontend: npm run e2e. Ver el reporte: npm run e2e:report.
import { defineConfig, devices } from '@playwright/test';

// Cada ejecución inicia sus propios servidores y una base temporal con los datos del DataLoader.
// Se rechazan servidores existentes para evitar modificar reservas de la aplicación habitual.
export default defineConfig({
  testDir: './e2e',
  testMatch: '**/*.spec.ts',
  fullyParallel: false,
  workers: 1,
  retries: 0,
  timeout: 120_000,
  expect: { timeout: 15_000 },
  reporter: [['list'], ['html', { open: 'never' }]],
  outputDir: 'test-results',
  use: {
    baseURL: 'http://localhost:4200',
    locale: 'en-US',
    timezoneId: 'America/Bogota',
    // Las capturas y la traza permiten revisar visualmente cualquier fallo en el reporte.
    screenshot: 'only-on-failure',
    trace: 'retain-on-failure',
  },
  projects: [{
    name: 'chromium',
    use: { ...devices['Desktop Chrome'], viewport: { width: 1440, height: 1000 } },
  }],
  webServer: [
    {
      command: 'node e2e/start-backend.mjs',
      url: 'http://localhost:8080/time',
      timeout: 180_000,
      reuseExistingServer: false,
    },
    {
      command: 'npm run start -- --host localhost --port 4200',
      url: 'http://localhost:4200',
      timeout: 180_000,
      reuseExistingServer: false,
    },
  ],
});
