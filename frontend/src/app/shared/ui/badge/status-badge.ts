export type BadgeVariant =
  'default' | 'secondary' | 'destructive' | 'outline' | 'success' | 'warning';

export function statusBadgeVariant(status: string | null | undefined): BadgeVariant {
  switch (status) {
    case 'ACTIVE':
      return 'success';
    case 'INVITED':
    case 'PENDING_VERIFICATION':
    case 'RETIRING':
      return 'warning';
    case 'DISABLED':
    case 'INACTIVE':
    case 'RETIRED':
    case 'DEPRECATED':
      return 'secondary';
    default:
      return 'outline';
  }
}
