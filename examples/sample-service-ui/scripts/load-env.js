const fs = require('fs');
const path = require('path');

const envPath = path.resolve(__dirname, '../.env');
const targetDevEnvPath = path.resolve(__dirname, '../src/environments/environment.development.ts');
const targetProdEnvPath = path.resolve(__dirname, '../src/environments/environment.ts');

const defaultEnv = {
  UAA_BASE_URL: 'http://localhost:8080',
  SAMPLE_SERVICE_BASE_URL: 'http://localhost:8081',
  APP_SLUG: 'app-1',
  TENANT_SLUG: 'tenant-1',
  CLIENT_ID: 'cl_tgoqglt9mu49xo9mjv8y',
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
      if (key) {
        defaultEnv[key] = val;
      }
    }
  });
}

const generateEnvFile = (isProduction) => `// Auto-generated from .env
export const environment = {
  production: ${isProduction},
  uaaBaseUrl: '${defaultEnv.UAA_BASE_URL || 'http://localhost:8080'}',
  sampleServiceBaseUrl: '${defaultEnv.SAMPLE_SERVICE_BASE_URL || 'http://localhost:8081'}',
  appSlug: '${defaultEnv.APP_SLUG || 'app-1'}',
  tenantSlug: '${defaultEnv.TENANT_SLUG || 'tenant-1'}',
  clientId: '${defaultEnv.CLIENT_ID || 'cl_tgoqglt9mu49xo9mjv8y'}',
};
`;

fs.writeFileSync(targetDevEnvPath, generateEnvFile(false));
fs.writeFileSync(targetProdEnvPath, generateEnvFile(false));
console.log('Environment files synchronized from .env:', defaultEnv);
