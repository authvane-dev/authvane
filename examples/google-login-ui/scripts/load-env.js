const fs = require('fs');
const path = require('path');

const envPath = path.resolve(__dirname, '../.env');
const targetDevEnvPath = path.resolve(__dirname, '../src/environments/environment.development.ts');
const targetProdEnvPath = path.resolve(__dirname, '../src/environments/environment.ts');

const config = {
  AUTHVANE_BASE_URL: 'http://localhost:8080',
  APP_SLUG: 'acme',
  TENANT_SLUG: 'acme-tenant',
  CLIENT_ID: 'your-public-client-id',
};

if (fs.existsSync(envPath)) {
  const content = fs.readFileSync(envPath, 'utf-8');
  content.split('\n').forEach((line) => {
    const trimmed = line.trim();
    if (!trimmed || trimmed.startsWith('#')) return;
    const idx = trimmed.indexOf('=');
    if (idx !== -1) {
      const key = trimmed.substring(0, idx).trim();
      const val = trimmed.substring(idx + 1).trim();
      if (key && key in config) {
        config[key] = val;
      }
    }
  });
}

const generateEnvFile = (isProduction) => `// Auto-generated from .env
export const environment = {
  production: ${isProduction},
  authvaneBaseUrl: '${config.AUTHVANE_BASE_URL}',
  appSlug: '${config.APP_SLUG}',
  tenantSlug: '${config.TENANT_SLUG}',
  clientId: '${config.CLIENT_ID}',
};
`;

fs.writeFileSync(targetDevEnvPath, generateEnvFile(false));
fs.writeFileSync(targetProdEnvPath, generateEnvFile(true));
console.log('Environment files synchronized from .env:', config);
