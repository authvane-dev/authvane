import { TestBed } from '@angular/core/testing';
import {
  HttpClient,
  HttpErrorResponse,
  provideHttpClient,
  withInterceptors,
} from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { retryInterceptor } from './retry.interceptor';

describe('retryInterceptor', () => {
  let http: HttpClient;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    vi.useFakeTimers();

    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([retryInterceptor])),
        provideHttpClientTesting(),
      ],
    });

    http = TestBed.inject(HttpClient);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it('retries GET on 503 up to 2 times with 500ms and 1000ms delay, then forwards error', () => {
    let capturedError: HttpErrorResponse | null = null;
    http.get('/test').subscribe({
      error: (err) => {
        capturedError = err;
      },
    });

    // 1st attempt fails with 503
    const req1 = httpMock.expectOne('/test');
    req1.flush({ code: 'unavailable' }, { status: 503, statusText: 'Service Unavailable' });

    // Advance 499ms - 2nd attempt not yet made
    vi.advanceTimersByTime(499);
    httpMock.expectNone('/test');

    // Advance 1ms (total 500ms) - 2nd attempt occurs
    vi.advanceTimersByTime(1);
    const req2 = httpMock.expectOne('/test');
    req2.flush({ code: 'unavailable' }, { status: 503, statusText: 'Service Unavailable' });

    // Advance 999ms - 3rd attempt not yet made
    vi.advanceTimersByTime(999);
    httpMock.expectNone('/test');

    // Advance 1ms (total 1000ms) - 3rd attempt occurs
    vi.advanceTimersByTime(1);
    const req3 = httpMock.expectOne('/test');
    req3.flush({ code: 'unavailable' }, { status: 503, statusText: 'Service Unavailable' });

    // No 4th attempt
    vi.advanceTimersByTime(5000);
    httpMock.expectNone('/test');

    expect(capturedError).not.toBeNull();
    expect(capturedError!.status).toBe(503);
  });

  it('returns successful response if GET succeeds on 2nd attempt', () => {
    let capturedResponse: any = null;
    http.get('/test').subscribe({
      next: (res) => {
        capturedResponse = res;
      },
    });

    const req1 = httpMock.expectOne('/test');
    req1.flush({ code: 'unavailable' }, { status: 503, statusText: 'Service Unavailable' });

    vi.advanceTimersByTime(500);
    const req2 = httpMock.expectOne('/test');
    req2.flush({ data: 'ok' });

    expect(capturedResponse).toEqual({ data: 'ok' });
  });

  it('does not retry GET on 500, 400, or 404', () => {
    const nonRetryable = [500, 400, 404];

    for (const status of nonRetryable) {
      let capturedError: HttpErrorResponse | null = null;
      http.get('/test').subscribe({
        error: (err) => {
          capturedError = err;
        },
      });

      const req = httpMock.expectOne('/test');
      req.flush({ code: 'err' }, { status, statusText: 'Error' });

      vi.advanceTimersByTime(5000);
      httpMock.expectNone('/test');

      expect(capturedError).not.toBeNull();
      expect(capturedError!.status).toBe(status);
    }
  });

  it('does not retry POST on 503', () => {
    let capturedError: HttpErrorResponse | null = null;
    http.post('/test', {}).subscribe({
      error: (err) => {
        capturedError = err;
      },
    });

    const req = httpMock.expectOne('/test');
    req.flush({ code: 'unavailable' }, { status: 503, statusText: 'Service Unavailable' });

    vi.advanceTimersByTime(5000);
    httpMock.expectNone('/test');

    expect(capturedError).not.toBeNull();
    expect(capturedError!.status).toBe(503);
  });
});
