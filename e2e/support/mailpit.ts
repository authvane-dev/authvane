import { expect } from '@playwright/test';
import { MAILPIT_URL } from './env';

export const MAIL_SUBJECTS = {
  platformVerifyEmail: 'Verify your Authvane Platform account',
  platformAccountExists: 'Account Already Exists',
  platformResetPassword: 'Reset Your Authvane Platform Password',
  platformInvitation: "You're invited to manage",
  platformAddedToApp: 'You have been added to',
  platformOwnershipTransferred: 'Primary Ownership Transferred for',
  appVerifyEmail: 'Verify your email',
  appAccountExists: 'Account Already Exists',
  appResetPassword: 'Reset your password',
  appInvitation: "You're invited to",
  appTenantManagerGranted: 'Tenant Manager Access Granted',
} as const;

export interface MailSummary {
  ID: string;
  Subject: string;
  Created: string;
}

export interface MailMessage {
  ID: string;
  Subject: string;
  Text: string;
  HTML: string;
}

export async function searchMessages(to: string, subject?: string): Promise<MailSummary[]> {
  const query = encodeURIComponent(`to:"${to}"`);
  const response = await fetch(`${MAILPIT_URL}/api/v1/search?query=${query}&limit=100`);
  if (!response.ok) {
    throw new Error(`Mailpit search failed with status ${response.status}`);
  }
  const body = (await response.json()) as { messages: MailSummary[] };
  return body.messages
    .filter((message) => (subject ? message.Subject.includes(subject) : true))
    .sort((a, b) => new Date(a.Created).getTime() - new Date(b.Created).getTime());
}

export async function waitForMessages(
  to: string,
  subject?: string,
  count = 1,
): Promise<MailSummary[]> {
  let matches: MailSummary[] = [];
  await expect
    .poll(
      async () => {
        matches = await searchMessages(to, subject);
        return matches.length;
      },
      {
        timeout: 30_000,
        message: `Waiting for ${count} message(s) to ${to} (${subject ?? 'any'})`,
      },
    )
    .toBeGreaterThanOrEqual(count);
  return matches;
}

export async function getMessage(id: string): Promise<MailMessage> {
  const response = await fetch(`${MAILPIT_URL}/api/v1/message/${id}`);
  if (!response.ok) {
    throw new Error(`Mailpit message ${id} could not be read (status ${response.status})`);
  }
  return (await response.json()) as MailMessage;
}

export async function waitForLatestMessage(to: string, subject?: string): Promise<MailMessage> {
  const matches = await waitForMessages(to, subject);
  return getMessage(matches[matches.length - 1].ID);
}

export async function expectNoMessages(to: string, subject?: string): Promise<void> {
  expect(await searchMessages(to, subject)).toHaveLength(0);
}

export async function countMessages(to: string, subject?: string): Promise<number> {
  return (await searchMessages(to, subject)).length;
}

export function extractLinks(message: MailMessage): string[] {
  const links = [...message.HTML.matchAll(/href="([^"]+)"/g)].map((match) =>
    match[1].replace(/&amp;/g, '&'),
  );
  return links.filter((link) => link.startsWith('http'));
}

export function extractTokenLink(message: MailMessage): string {
  const link = extractLinks(message).find((candidate) => candidate.includes('#token='));
  if (!link) {
    throw new Error(`No token link found in message "${message.Subject}"`);
  }
  return link;
}

export function extractToken(link: string): string {
  return decodeURIComponent(new URL(link).hash.replace('#token=', ''));
}
