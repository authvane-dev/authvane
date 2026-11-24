export type StatusKind =
  'app' | 'tenant' | 'client' | 'user' | 'appManager' | 'membership' | 'signingKey' | 'permission';

export type StatusTone = 'success' | 'info' | 'warning' | 'neutral' | 'danger';

export interface StatusPresentation {
  label: string;
  tone: StatusTone;
}

const ACTIVE: StatusPresentation = { label: 'Active', tone: 'success' };
const DISABLED: StatusPresentation = { label: 'Disabled', tone: 'neutral' };
const INVITED: StatusPresentation = { label: 'Invited', tone: 'info' };
const PENDING_VERIFICATION: StatusPresentation = {
  label: 'Pending verification',
  tone: 'warning',
};

const PRESENTATIONS: Record<StatusKind, Record<string, StatusPresentation>> = {
  app: { ACTIVE, DISABLED },
  tenant: { ACTIVE, INACTIVE: DISABLED },
  client: { ACTIVE: { label: 'Enabled', tone: 'success' }, INACTIVE: DISABLED },
  user: { ACTIVE, INVITED, PENDING_VERIFICATION, DISABLED },
  appManager: { ACTIVE, INVITED, PENDING_VERIFICATION, DISABLED },
  membership: { ACTIVE, INVITED },
  signingKey: {
    ACTIVE,
    RETIRING: { label: 'Retiring', tone: 'warning' },
    RETIRED: { label: 'Retired', tone: 'neutral' },
  },
  permission: { ACTIVE, DEPRECATED: { label: 'Deprecated', tone: 'warning' } },
};

export function statusPresentation(
  kind: StatusKind,
  status: string | null | undefined,
): StatusPresentation {
  if (!status) return { label: 'Unknown', tone: 'neutral' };
  return PRESENTATIONS[kind][status] ?? { label: toSentenceCase(status), tone: 'neutral' };
}

export function toSentenceCase(value: string): string {
  const text = value.toLowerCase().split('_').filter(Boolean).join(' ');
  return text.charAt(0).toUpperCase() + text.slice(1);
}
