import {
  HttpErrorResponse,
  HttpEvent,
  HttpHandlerFn,
  HttpInterceptorFn,
  HttpRequest,
} from '@angular/common/http';
import { Observable, retry, throwError, timer } from 'rxjs';

export const MAX_GET_RETRIES = 2;
export const RETRY_BASE_DELAY_MS = 500;

const RETRYABLE_STATUSES = new Set([0, 502, 503, 504]);

export const retryInterceptor: HttpInterceptorFn = (
  req: HttpRequest<unknown>,
  next: HttpHandlerFn,
): Observable<HttpEvent<unknown>> => {
  if (req.method !== 'GET') {
    return next(req);
  }
  return next(req).pipe(
    retry({
      count: MAX_GET_RETRIES,
      delay: (error: unknown, retryCount: number) => {
        if (error instanceof HttpErrorResponse && RETRYABLE_STATUSES.has(error.status)) {
          return timer(RETRY_BASE_DELAY_MS * retryCount);
        }
        return throwError(() => error);
      },
    }),
  );
};
