import { TestBed } from '@angular/core/testing';
import {
  HttpClient,
  HttpContext,
  HttpErrorResponse,
  provideHttpClient,
  withInterceptors,
} from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { errorInterceptor, isHandledGlobally, SKIP_GLOBAL_ERROR } from './error.interceptor';
import { ToastService } from '../../shared/ui/toast/toast.service';

describe('errorInterceptor', () => {
  let http: HttpClient;
  let httpMock: HttpTestingController;
  let toastService: { show: ReturnType<typeof vi.fn> };

  beforeEach(() => {
    toastService = {
      show: vi.fn(),
    };

    TestBed.configureTestingModule({
      providers: [
        { provide: ToastService, useValue: toastService },
        provideHttpClient(withInterceptors([errorInterceptor])),
        provideHttpClientTesting(),
      ],
    });

    http = TestBed.inject(HttpClient);
    httpMock = TestBed.inject(HttpTestingController);
  });

  it('shows destructive toast for status 0 (network error)', () => {
    let capturedError: HttpErrorResponse | null = null;
    http.get('/test').subscribe({
      error: (err) => {
        capturedError = err;
      },
    });

    const req = httpMock.expectOne('/test');
    req.error(new ProgressEvent('error'), { status: 0 });

    expect(toastService.show).toHaveBeenCalledTimes(1);
    expect(toastService.show).toHaveBeenCalledWith(
      expect.objectContaining({ variant: 'destructive' }),
    );
    expect(capturedError).not.toBeNull();
  });

  it('shows destructive toast for status 500', () => {
    let capturedError: HttpErrorResponse | null = null;
    http.get('/test').subscribe({
      error: (err) => {
        capturedError = err;
      },
    });

    const req = httpMock.expectOne('/test');
    req.flush({ code: 'internal_error' }, { status: 500, statusText: 'Server Error' });

    expect(toastService.show).toHaveBeenCalledTimes(1);
    expect(toastService.show).toHaveBeenCalledWith(
      expect.objectContaining({ variant: 'destructive' }),
    );
    expect(capturedError).not.toBeNull();
  });

  it('shows destructive toast for 403 with code=forbidden', () => {
    let capturedError: HttpErrorResponse | null = null;
    http.get('/test').subscribe({
      error: (err) => {
        capturedError = err;
      },
    });

    const req = httpMock.expectOne('/test');
    req.flush({ code: 'forbidden' }, { status: 403, statusText: 'Forbidden' });

    expect(toastService.show).toHaveBeenCalledTimes(1);
    expect(toastService.show).toHaveBeenCalledWith(
      expect.objectContaining({ variant: 'destructive' }),
    );
    expect(capturedError).not.toBeNull();
  });

  it('does not show toast for 400, 401, 404, 409, and 403 with account_not_verified', () => {
    const cases = [
      { status: 400, body: { code: 'validation_error' } },
      { status: 401, body: { code: 'invalid_credentials' } },
      { status: 404, body: { code: 'not_found' } },
      { status: 409, body: { code: 'conflict' } },
      { status: 403, body: { code: 'account_not_verified' } },
    ];

    for (const c of cases) {
      toastService.show.mockClear();
      http.get('/test').subscribe({ error: () => {} });
      const req = httpMock.expectOne('/test');
      req.flush(c.body, { status: c.status, statusText: 'Error' });
      expect(toastService.show).not.toHaveBeenCalled();
    }
  });

  it('does not show toast for 500 when request has SKIP_GLOBAL_ERROR token', () => {
    let capturedError: HttpErrorResponse | null = null;
    const context = new HttpContext().set(SKIP_GLOBAL_ERROR, true);

    http.get('/test', { context }).subscribe({
      error: (err) => {
        capturedError = err;
      },
    });

    const req = httpMock.expectOne('/test');
    req.flush({ code: 'internal_error' }, { status: 500, statusText: 'Server Error' });

    expect(toastService.show).not.toHaveBeenCalled();
    expect(capturedError).not.toBeNull();
  });

  it('forwards the error to the caller unchanged', () => {
    let capturedError: any = null;
    http.get('/test').subscribe({
      error: (err) => {
        capturedError = err;
      },
    });

    const req = httpMock.expectOne('/test');
    req.flush({ code: 'some_error' }, { status: 500, statusText: 'Internal Error' });

    expect(capturedError).toBeInstanceOf(HttpErrorResponse);
    expect(capturedError.status).toBe(500);
  });
});
