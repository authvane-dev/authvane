import { TestBed } from '@angular/core/testing';
import { ThemeService } from './theme.service';
import { vi } from 'vitest';

describe('ThemeService', () => {
  let service: ThemeService;

  beforeEach(() => {
    localStorage.clear();
    document.documentElement.classList.remove('dark');
    TestBed.configureTestingModule({
      providers: [ThemeService],
    });
    service = TestBed.inject(ThemeService);
  });

  afterEach(() => {
    localStorage.clear();
    document.documentElement.classList.remove('dark');
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it('should initialize with system mode when localStorage is empty', () => {
    service.init();
    expect(service.mode()).toBe('system');
  });

  it('should add dark class and store dark mode in localStorage on setMode("dark")', () => {
    service.init();
    service.setMode('dark');

    expect(document.documentElement.classList.contains('dark')).toBe(true);
    expect(localStorage.getItem('authvane_theme_mode')).toBe('dark');
    expect(service.mode()).toBe('dark');
  });

  it('should remove dark class on setMode("light")', () => {
    service.init();
    service.setMode('dark');
    expect(document.documentElement.classList.contains('dark')).toBe(true);

    service.setMode('light');
    expect(document.documentElement.classList.contains('dark')).toBe(false);
    expect(localStorage.getItem('authvane_theme_mode')).toBe('light');
    expect(service.mode()).toBe('light');
  });

  it('should cycle through system -> light -> dark -> system', () => {
    service.init();
    expect(service.mode()).toBe('system');

    service.cycle();
    expect(service.mode()).toBe('light');

    service.cycle();
    expect(service.mode()).toBe('dark');

    service.cycle();
    expect(service.mode()).toBe('system');
  });

  it('should return true for isDark() when mode is system and window.matchMedia matches dark', () => {
    const matchMediaMock = vi.fn().mockImplementation((query: string) => ({
      matches: true,
      media: query,
      onchange: null,
      addListener: vi.fn(),
      removeListener: vi.fn(),
      addEventListener: vi.fn(),
      removeEventListener: vi.fn(),
      dispatchEvent: vi.fn(),
    }));
    vi.stubGlobal('matchMedia', matchMediaMock);

    service.init();
    service.setMode('system');

    expect(service.isDark()).toBe(true);
  });
});
