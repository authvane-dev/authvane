import {
  HttpInterceptorFn,
  HttpRequest,
  HttpHandlerFn,
  HttpEvent,
  HttpErrorResponse,
} from '@angular/common/http';
import { Observable, throwError } from 'rxjs';
import { catchError } from 'rxjs/operators';

export const PROBLEM_MESSAGES: Record<string, string> = {
  INVALID_CREDENTIALS: 'The email or password provided is incorrect.',
  INVALID_TOKEN: 'The provided token is invalid, expired, or has already been used.',
  INVALID_GRANT: 'The session has expired or is invalid. Please log in again.',
  EMAIL_ALREADY_EXISTS: 'An account with this email address already exists.',
  SLUG_TAKEN: 'The requested slug is already taken. Please choose another one.',
  RATE_LIMIT_EXCEEDED: 'Too many requests. Please try again later.',
  UNAUTHORIZED: 'You are not authorized to perform this action.',
  FORBIDDEN: 'Access to this resource is forbidden.',
  NOT_FOUND: 'The requested resource was not found.',
  ACCOUNT_DISABLED: 'Your account has been disabled. Please contact support.',
  INTERNAL_SERVER_ERROR: 'An unexpected server error occurred. Please try again later.',
};

export const problemInterceptor: HttpInterceptorFn = (
  req: HttpRequest<unknown>,
  next: HttpHandlerFn,
): Observable<HttpEvent<unknown>> => {
  return next(req).pipe(
    catchError((error: unknown) => {
      if (error instanceof HttpErrorResponse && error.error) {
        const errorBody = error.error;
        const code = errorBody.code ?? errorBody['code'];
        if (typeof code === 'string') {
          const userMessage = PROBLEM_MESSAGES[code] || errorBody.detail || error.message;
          // Augment error object with human-readable userMessage
          (error as unknown as { userMessage?: string }).userMessage = userMessage;
        }
      }
      return throwError(() => error);
    }),
  );
};
