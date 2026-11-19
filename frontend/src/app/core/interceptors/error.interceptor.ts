import {
  HttpContextToken,
  HttpErrorResponse,
  HttpEvent,
  HttpHandlerFn,
  HttpInterceptorFn,
  HttpRequest,
} from '@angular/common/http';
import { inject } from '@angular/core';
import { Observable, catchError, throwError } from 'rxjs';
import { problemCode, problemMessage } from '../errors/problem-message';
import { ToastService } from '../../shared/ui/toast/toast.service';

export const SKIP_GLOBAL_ERROR = new HttpContextToken<boolean>(() => false);

export function isHandledGlobally(error: unknown): boolean {
  if (!(error instanceof HttpErrorResponse)) {
    return false;
  }
  if (error.status === 0 || error.status >= 500) {
    return true;
  }
  return error.status === 403 && problemCode(error) === 'forbidden';
}

export const errorInterceptor: HttpInterceptorFn = (
  req: HttpRequest<unknown>,
  next: HttpHandlerFn,
): Observable<HttpEvent<unknown>> => {
  const toastService = inject(ToastService);

  return next(req).pipe(
    catchError((error: unknown) => {
      if (!req.context.get(SKIP_GLOBAL_ERROR) && isHandledGlobally(error)) {
        toastService.show({ variant: 'destructive', description: problemMessage(error) });
      }
      return throwError(() => error);
    }),
  );
};
