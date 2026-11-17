import { CanActivateFn, Router } from '@angular/router';
import { inject } from '@angular/core';
import { SessionStore } from '../auth/session-store';

export const authenticatedGuard: CanActivateFn = (route, state) => {
  const sessionStore = inject(SessionStore);
  const router = inject(Router);

  // Check if route is scoped to an app
  const appSlug = route.paramMap.get('appSlug');

  if (appSlug) {
    if (sessionStore.hasAppSession(appSlug)) {
      return true;
    }
    return router.createUrlTree([`/${appSlug}/login`], {
      queryParams: { returnUrl: state.url },
    });
  }

  // Otherwise, platform session is required
  if (sessionStore.hasPlatformSession()) {
    return true;
  }

  return router.createUrlTree(['/platform/login'], {
    queryParams: { returnUrl: state.url },
  });
};
