import { readFileSync } from 'node:fs';
import { join } from 'node:path';
import { Client } from 'pg';
import { DATABASE_URL, MAILPIT_URL } from './env';

export default async function globalSetup(): Promise<void> {
  await assertMailpitReachable();
  await cleanupPreviousRuns();
}

async function assertMailpitReachable(): Promise<void> {
  const response = await fetch(`${MAILPIT_URL}/api/v1/info`).catch(() => null);
  if (!response || !response.ok) {
    throw new Error(
      `Mailpit is not reachable at ${MAILPIT_URL}. Run "docker compose up -d" in the docker folder.`,
    );
  }
}

async function cleanupPreviousRuns(): Promise<void> {
  const sql = readFileSync(join(__dirname, 'cleanup.sql'), 'utf8');
  const client = new Client({ connectionString: DATABASE_URL });
  try {
    await client.connect();
  } catch (error) {
    throw new Error(
      `PostgreSQL is not reachable at ${DATABASE_URL}. Run "docker compose up -d" in the docker folder.`,
      { cause: error },
    );
  }
  try {
    await client.query(sql);
  } finally {
    await client.end();
  }
}
