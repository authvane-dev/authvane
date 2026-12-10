import { ComponentFixture, TestBed } from '@angular/core/testing';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { TURNSTILE_LOAD_ERROR, TurnstileComponent } from './turnstile.component';
import {
  TurnstileApi,
  TurnstileLoaderService,
  TurnstileRenderOptions,
} from './turnstile-loader.service';

describe('TurnstileComponent', () => {
  let fixture: ComponentFixture<TurnstileComponent>;
  let mockLoader: { load: ReturnType<typeof vi.fn> };
  let mockApi: TurnstileApi;
  let capturedOptions: TurnstileRenderOptions | null;

  beforeEach(async () => {
    capturedOptions = null;
    mockApi = {
      render: vi.fn((_el: HTMLElement, options: TurnstileRenderOptions) => {
        capturedOptions = options;
        return 'widget-1';
      }),
      reset: vi.fn(),
      remove: vi.fn(),
    };
    mockLoader = {
      load: vi.fn().mockResolvedValue(mockApi),
    };

    await TestBed.configureTestingModule({
      imports: [TurnstileComponent],
      providers: [{ provide: TurnstileLoaderService, useValue: mockLoader }],
    }).compileComponents();
  });

  it('does not load script or render when siteKey is empty', () => {
    fixture = TestBed.createComponent(TurnstileComponent);
    fixture.componentRef.setInput('action', 'login');
    fixture.componentRef.setInput('siteKey', '');
    fixture.detectChanges();

    expect(mockLoader.load).not.toHaveBeenCalled();
    expect(fixture.nativeElement.querySelector('div')).toBeNull();
  });

  it('renders widget, emits token, resets on expiry, and emits error message on failure', async () => {
    fixture = TestBed.createComponent(TurnstileComponent);
    fixture.componentRef.setInput('action', 'login');
    fixture.componentRef.setInput('siteKey', '1x00000000000000000000AA');

    const tokens: (string | null)[] = [];
    const errors: (string | null)[] = [];
    fixture.componentInstance.tokenChange.subscribe((t) => tokens.push(t));
    fixture.componentInstance.widgetError.subscribe((e) => errors.push(e));

    fixture.detectChanges();
    await fixture.whenStable();

    expect(mockLoader.load).toHaveBeenCalledTimes(1);
    expect(mockApi.render).toHaveBeenCalledTimes(1);
    expect(capturedOptions?.sitekey).toBe('1x00000000000000000000AA');
    expect(capturedOptions?.action).toBe('login');

    capturedOptions?.callback?.('tok-123');
    expect(tokens).toEqual(['tok-123']);

    capturedOptions?.['expired-callback']?.();
    expect(mockApi.reset).toHaveBeenCalledWith('widget-1');
    expect(tokens[tokens.length - 1]).toBeNull();

    capturedOptions?.['error-callback']?.();
    expect(errors[errors.length - 1]).toBe(TURNSTILE_LOAD_ERROR);

    fixture.destroy();
    expect(mockApi.remove).toHaveBeenCalledWith('widget-1');
  });
});
