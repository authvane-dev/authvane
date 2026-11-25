import { Client } from 'pg';
import { DATABASE_URL } from './env';

export async function expirePlatformToken(
  email: string,
  tokenType: 'EMAIL_VERIFICATION' | 'PASSWORD_RESET' | 'INVITATION',
): Promise<void> {
  const client = new Client({ connectionString: DATABASE_URL });
  await client.connect();
  try {
    const result = await client.query(
      `UPDATE verification_tokens SET expires_at = NOW() - INTERVAL '1 minute'
       WHERE id = (
         SELECT vt.id FROM verification_tokens vt
         JOIN app_managers am ON am.id = vt.app_manager_id
         WHERE am.email = $1 AND vt.token_type = $2 AND vt.used_at IS NULL
         ORDER BY vt.created_at DESC
         LIMIT 1
       )`,
      [email, tokenType],
    );
    if (result.rowCount !== 1) {
      throw new Error(`No unused ${tokenType} token found for ${email}`);
    }
  } finally {
    await client.end();
  }
}

export async function waitForAuditEventInDb(
  eventType: string,
  targetId: string,
  timeoutMs = 10000,
): Promise<void> {
  const start = Date.now();
  const client = new Client({ connectionString: DATABASE_URL });
  await client.connect();
  try {
    while (Date.now() - start < timeoutMs) {
      const res = await client.query(
        `SELECT id FROM audit_events WHERE event_type = $1 AND target_id = $2 LIMIT 1`,
        [eventType, targetId],
      );
      if (res.rows.length > 0) {
        return;
      }
      await new Promise((r) => setTimeout(r, 200));
    }
    throw new Error(`Timed out waiting for DB audit event ${eventType} for target ${targetId}`);
  } finally {
    await client.end();
  }
}
