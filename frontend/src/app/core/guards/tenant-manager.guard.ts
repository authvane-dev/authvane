import { CanActivateFn, Router } from '@angular/router';
import { inject } from '@angular/core';
import { of } from 'rxjs';
import { map, catchError } from 'rxjs/operators';
import { SessionStore } from '../auth/session-store';
import { MeService } from '../api/api/me.service';

export const tenantManagerGuard: CanActivateFn = (route, state) => {
  const sessionStore = inject(SessionStore);
  const meService = inject(MeService);
  const router = inject(Router);

  let currentRoute = route;
  let appSlug = currentRoute.paramMap.get('appSlug');
  while (!appSlug && currentRoute.parent) {
    currentRoute = currentRoute.parent;
    appSlug = currentRoute.paramMap.get('appSlug');
  }

  if (!appSlug) {
    return router.createUrlTree(['/admin/apps']);
  }

  if (!sessionStore.hasAppSession(appSlug)) {
    return router.createUrlTree([`/${appSlug}/login`], {
      queryParams: { returnUrl: state.url },
    });
  }

  sessionStore.setActiveScope({ kind: 'app', appSlug });

  return meService.me().pipe(
    map((me) => {
      if (me.principalType === 'USER' && me.isTenantManager && me.appSlug === appSlug) {
        return true;
      }
      sessionStore.setActiveScope(null);
      return router.createUrlTree([`/${appSlug}/login`], {
        queryParams: { error: 'forbidden' },
      });
    }),
    catchError(() => {
      sessionStore.setActiveScope(null);
      return of(
        router.createUrlTree([`/${appSlug}/login`], {
          queryParams: { returnUrl: state.url },
        }),
      );
    }),
  );
};
