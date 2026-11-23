import { describe, it, expect } from 'vitest';
import { statusPresentation } from './status-presentation';

describe('statusPresentation', () => {
  it('should map client ACTIVE to Enabled and success, and INACTIVE to Disabled and neutral', () => {
    expect(statusPresentation('client', 'ACTIVE')).toEqual({
      label: 'Enabled',
      tone: 'success',
    });
    expect(statusPresentation('client', 'INACTIVE')).toEqual({
      label: 'Disabled',
      tone: 'neutral',
    });
  });

  it('should map tenant INACTIVE to Disabled', () => {
    expect(statusPresentation('tenant', 'INACTIVE')).toEqual({
      label: 'Disabled',
      tone: 'neutral',
    });
  });

  it('should map user PENDING_VERIFICATION to Pending verification and warning', () => {
    expect(statusPresentation('user', 'PENDING_VERIFICATION')).toEqual({
      label: 'Pending verification',
      tone: 'warning',
    });
  });

  it('should format an unknown status value in sentence case with neutral tone', () => {
    expect(statusPresentation('app', 'SOME_NEW_VALUE')).toEqual({
      label: 'Some new value',
      tone: 'neutral',
    });
  });

  it('should return Unknown with neutral tone for null', () => {
    expect(statusPresentation('app', null)).toEqual({
      label: 'Unknown',
      tone: 'neutral',
    });
  });
});
