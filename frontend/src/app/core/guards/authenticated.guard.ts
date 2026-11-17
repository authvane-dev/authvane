import { CanActivateFn, Router } from '@angular/router';
import { inject } from '@angular/core';
import { SessionStore } from '../auth/session-store';

export const authenticatedGuard: CanActivateFn = (_route, state) => {
  const sessionStore = inject(SessionStore);
  const router = inject(Router);

  if (sessionStore.hasPlatformSession()) {
    sessionStore.setActiveScope({ kind: 'platform' });
    return true;
  }

  return router.createUrlTree(['/platform/login'], {
    queryParams: { returnUrl: state.url },
  });
};
