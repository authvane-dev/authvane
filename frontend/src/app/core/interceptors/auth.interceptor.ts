import {
  HttpInterceptorFn,
  HttpRequest,
  HttpHandlerFn,
  HttpEvent,
  HttpErrorResponse,
  HttpContextToken,
} from '@angular/common/http';
import { inject } from '@angular/core';
import { Observable, throwError } from 'rxjs';
import { catchError, switchMap } from 'rxjs/operators';
import { SessionStore } from '../auth/session-store';
import { AuthService } from '../auth/auth.service';

export const IS_RETRY = new HttpContextToken<boolean>(() => false);

export const authInterceptor: HttpInterceptorFn = (
  req: HttpRequest<unknown>,
  next: HttpHandlerFn,
): Observable<HttpEvent<unknown>> => {
  const sessionStore = inject(SessionStore);
  const authService = inject(AuthService);

  // Skip auth header and refresh handling for authentication endpoints and public JWKS
  if (isPublicAuthEndpoint(req.url)) {
    return next(req);
  }

  const appSlug = extractAppSlug(req.url) || sessionStore.getCurrentAppSlug();
  const token =
    sessionStore.getPlatformAccessToken() ||
    (appSlug ? sessionStore.getAppAccessToken(appSlug) : null);

  let authReq = req;
  if (token && !req.headers.has('Authorization')) {
    authReq = req.clone({
      setHeaders: {
        Authorization: `Bearer ${token}`,
      },
    });
  }

  return next(authReq).pipe(
    catchError((error: unknown) => {
      if (
        error instanceof HttpErrorResponse &&
        error.status === 401 &&
        !req.context.get(IS_RETRY)
      ) {
        // Trigger single-flight refresh based on scope
        const refresh$ =
          sessionStore.getPlatformAccessToken() || !appSlug
            ? authService.refreshPlatform()
            : authService.refreshApp(appSlug);

        return refresh$.pipe(
          switchMap((newToken) => {
            const retryReq = req.clone({
              context: req.context.set(IS_RETRY, true),
              setHeaders: {
                Authorization: `Bearer ${newToken}`,
              },
            });
            return next(retryReq);
          }),
          catchError((refreshErr) => throwError(() => refreshErr)),
        );
      }

      return throwError(() => error);
    }),
  );
};

function isPublicAuthEndpoint(url: string): boolean {
  return (
    url.includes('/auth/login') ||
    url.includes('/auth/signup') ||
    url.includes('/auth/refresh') ||
    url.includes('/auth/password/') ||
    url.includes('/.well-known/')
  );
}

function extractAppSlug(url: string): string | null {
  const pathname = url.replace(/^https?:\/\/[^/]+/, '');
  const match = pathname.match(/^\/(?:api\/v1\/)?apps\/([^/]+)/);
  if (match) {
    return match[1];
  }
  const appAuthMatch = pathname.match(/^\/([^/]+)\/(?:auth|service)\//);
  if (appAuthMatch && appAuthMatch[1] !== 'platform') {
    return appAuthMatch[1];
  }
  return null;
}
