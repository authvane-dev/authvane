import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { of } from 'rxjs';
import { vi, describe, it, expect, beforeEach } from 'vitest';
import { TenantLayoutComponent } from './tenant-layout.component';
import { TenantSettingsService, TenantAuthService } from '../../../services/tenant';
import { BreadcrumbService } from '../../../shared/layout/breadcrumb.service';
import { MeResponse } from '../../../core/api/model/models';

describe('TenantLayoutComponent', () => {
  let component: TenantLayoutComponent;
  let fixture: ComponentFixture<TenantLayoutComponent>;
  let router: Router;
  let breadcrumbService: BreadcrumbService;

  let mockTenantSettingsService: {
    getMe: ReturnType<typeof vi.fn>;
  };

  let mockTenantAuthService: {
    logout: ReturnType<typeof vi.fn>;
  };

  const mockMe: MeResponse = {
    id: 'user-1',
    email: 'user@acme.com',
    appId: 'app-1',
    appSlug: 'acme-app',
    tenantId: 'tenant-1',
    tenantName: 'Acme Tenant',
    isTenantManager: true,
  };

  beforeEach(async () => {
    mockTenantSettingsService = {
      getMe: vi.fn().mockReturnValue(of(mockMe)),
    };
    mockTenantAuthService = {
      logout: vi.fn().mockReturnValue(of(void 0)),
    };

    await TestBed.configureTestingModule({
      imports: [TenantLayoutComponent],
      providers: [
        provideRouter([
          { path: ':appSlug/tenant/users', component: TenantLayoutComponent },
          { path: ':appSlug/tenant/overview', component: TenantLayoutComponent },
        ]),
        { provide: TenantSettingsService, useValue: mockTenantSettingsService },
        { provide: TenantAuthService, useValue: mockTenantAuthService },
      ],
    }).compileComponents();

    router = TestBed.inject(Router);
    breadcrumbService = TestBed.inject(BreadcrumbService);
    fixture = TestBed.createComponent(TenantLayoutComponent);
    component = fixture.componentInstance;
  });

  it('1. should update breadcrumb with tenantName and section label on route', async () => {
    fixture.detectChanges();
    await router.navigateByUrl('/acme-app/tenant/users');
    fixture.detectChanges();

    const crumbs = breadcrumbService.items();
    expect(crumbs.length).toBe(2);
    expect(crumbs[0].label).toBe('Acme Tenant');
    expect(crumbs[1].label).toBe('Users & members');
  });
});
