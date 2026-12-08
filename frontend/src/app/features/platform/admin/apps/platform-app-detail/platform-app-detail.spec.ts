import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { describe, it, expect, beforeEach, vi } from 'vitest';
import { PlatformAppDetailComponent } from './platform-app-detail.component';
import { AppDetailStore } from '../app-detail.store';
import { BreadcrumbService } from '../../../../../shared/layout';

describe('PlatformAppDetailComponent', () => {
  let component: PlatformAppDetailComponent;
  let fixture: ComponentFixture<PlatformAppDetailComponent>;
  let mockStore: {
    app: ReturnType<typeof vi.fn>;
    error: ReturnType<typeof vi.fn>;
    isPrimaryOwner: ReturnType<typeof vi.fn>;
    load: ReturnType<typeof vi.fn>;
  };
  let mockBreadcrumbs: {
    set: ReturnType<typeof vi.fn>;
  };

  beforeEach(async () => {
    mockStore = {
      app: vi.fn().mockReturnValue({
        id: 'app-1',
        name: 'My Application',
        slug: 'my-app',
        status: 'ACTIVE',
        primaryOwner: true,
      }),
      error: vi.fn().mockReturnValue(null),
      isPrimaryOwner: vi.fn().mockReturnValue(true),
      load: vi.fn(),
    };
    mockBreadcrumbs = {
      set: vi.fn(),
    };

    await TestBed.configureTestingModule({
      imports: [PlatformAppDetailComponent],
      providers: [
        provideRouter([]),
        { provide: AppDetailStore, useValue: mockStore },
        { provide: BreadcrumbService, useValue: mockBreadcrumbs },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(PlatformAppDetailComponent);
    component = fixture.componentInstance;
    fixture.componentRef.setInput('appId', 'app-1');
    fixture.detectChanges();
  });

  it('should call store.load with appId input', () => {
    expect(mockStore.load).toHaveBeenCalledWith('app-1');
  });

  it('should render 9 navigation items in order in nav[aria-label="Application sections"]', () => {
    const compiled = fixture.nativeElement as HTMLElement;
    const links = compiled.querySelectorAll('nav[aria-label="Application sections"] a');
    expect(links.length).toBe(9);

    const labels = Array.from(links).map((l) => l.textContent?.trim());
    expect(labels).toEqual([
      'Managers',
      'Clients',
      'Identity providers',
      'Permissions',
      'Role templates',
      'Tenants',
      'Signing keys',
      'Audit events',
      'Settings',
    ]);
  });
});
