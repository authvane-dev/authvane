import {
  HttpContextToken,
  HttpErrorResponse,
  HttpEvent,
  HttpHandlerFn,
  HttpInterceptorFn,
  HttpRequest,
} from '@angular/common/http';
import { inject } from '@angular/core';
import { Observable, throwError } from 'rxjs';
import { catchError, switchMap } from 'rxjs/operators';
import { BASE_PATH } from '../api';
import { AuthService } from '../auth/auth.service';
import { SessionStore } from '../auth/session-store';

export const IS_RETRY = new HttpContextToken<boolean>(() => false);

export const authInterceptor: HttpInterceptorFn = (
  req: HttpRequest<unknown>,
  next: HttpHandlerFn,
): Observable<HttpEvent<unknown>> => {
  const sessionStore = inject(SessionStore);
  const authService = inject(AuthService);
  const basePath = inject(BASE_PATH, { optional: true }) ?? '';

  if (!basePath || !req.url.startsWith(basePath)) {
    return next(req);
  }

  // Only management API calls carry a bearer token. Authentication endpoints
  // (/v1/platform/auth/**, /v1/{appSlug}/auth/**) authenticate with the request body.
  const path = req.url.substring(basePath.length);
  const scope = path.startsWith('/api/v1/') ? sessionStore.getActiveScope() : null;
  if (!scope) {
    return next(req);
  }

  const token =
    scope.kind === 'platform'
      ? sessionStore.getPlatformAccessToken()
      : sessionStore.getAppAccessToken(scope.appSlug);

  const authReq = token ? req.clone({ setHeaders: { Authorization: `Bearer ${token}` } }) : req;

  return next(authReq).pipe(
    catchError((error: unknown) => {
      if (
        !(error instanceof HttpErrorResponse) ||
        error.status !== 401 ||
        req.context.get(IS_RETRY)
      ) {
        return throwError(() => error);
      }

      const refresh$ =
        scope.kind === 'platform'
          ? authService.refreshPlatform()
          : authService.refreshApp(scope.appSlug);

      return refresh$.pipe(
        switchMap((newToken) =>
          next(
            req.clone({
              context: req.context.set(IS_RETRY, true),
              setHeaders: { Authorization: `Bearer ${newToken}` },
            }),
          ),
        ),
        catchError(() => throwError(() => error)),
      );
    }),
  );
};
