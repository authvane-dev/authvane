import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { signal } from '@angular/core';
import { vi, describe, it, expect, beforeEach } from 'vitest';
import { PlatformTenantDetailComponent } from './platform-tenant-detail.component';
import { TenantDetailStore } from '../tenant-detail.store';
import { AppResponse, TenantResponse } from '../../../../../../core/api/model/models';
import { BreadcrumbService } from '../../../../../../shared/layout';

describe('PlatformTenantDetailComponent', () => {
  let component: PlatformTenantDetailComponent;
  let fixture: ComponentFixture<PlatformTenantDetailComponent>;

  let mockApp: AppResponse = { id: 'app-1', name: 'App One', slug: 'app-one' };
  let mockTenant: TenantResponse = {
    id: 't-1',
    name: 'Tenant One',
    slug: 'tenant-one',
    status: 'ACTIVE' as any,
  };

  let mockStore: {
    app: ReturnType<typeof signal<AppResponse | null>>;
    tenant: ReturnType<typeof signal<TenantResponse | null>>;
    error: ReturnType<typeof signal<string | null>>;
    load: ReturnType<typeof vi.fn>;
  };

  let mockBreadcrumbs: {
    set: ReturnType<typeof vi.fn>;
  };

  beforeEach(async () => {
    mockStore = {
      app: signal(mockApp),
      tenant: signal(mockTenant),
      error: signal(null),
      load: vi.fn(),
    };
    mockBreadcrumbs = {
      set: vi.fn(),
    };

    await TestBed.configureTestingModule({
      imports: [PlatformTenantDetailComponent],
      providers: [
        provideRouter([]),
        { provide: TenantDetailStore, useValue: mockStore },
        { provide: BreadcrumbService, useValue: mockBreadcrumbs },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(PlatformTenantDetailComponent);
    component = fixture.componentInstance;
    fixture.componentRef.setInput('appId', 'app-1');
    fixture.componentRef.setInput('tenantId', 't-1');
    fixture.detectChanges();
  });

  it('1. should call store.load with appId and tenantId', () => {
    expect(mockStore.load).toHaveBeenCalledWith('app-1', 't-1');
  });

  it('2. should render 4 navigation items in order in nav[aria-label="Tenant sections"]', () => {
    const compiled = fixture.nativeElement as HTMLElement;
    const links = compiled.querySelectorAll('nav[aria-label="Tenant sections"] a');
    expect(links.length).toBe(4);

    const labels = Array.from(links).map((l) => l.textContent?.trim());
    expect(labels).toEqual(['Settings', 'Tenant managers', 'Users', 'Roles']);
  });
});
