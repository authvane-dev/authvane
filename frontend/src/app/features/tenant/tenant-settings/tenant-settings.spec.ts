import { ComponentFixture, TestBed } from '@angular/core/testing';
import { HttpErrorResponse } from '@angular/common/http';
import { ActivatedRoute } from '@angular/router';
import { of, throwError } from 'rxjs';
import { describe, it, expect, beforeEach, vi } from 'vitest';
import { TenantSettingsComponent } from './tenant-settings.component';
import { TenantSettingsService } from '../../../services/tenant';
import { ToastService } from '../../../shared/ui';
import {
  RoleResponse,
  TenantResponse,
  TenantResponseStatusEnum,
} from '../../../core/api/model/models';

describe('TenantSettingsComponent', () => {
  let component: TenantSettingsComponent;
  let fixture: ComponentFixture<TenantSettingsComponent>;
  let toastService: ToastService;

  let mockTenantService: {
    getTenant: ReturnType<typeof vi.fn>;
    updateTenantSettings: ReturnType<typeof vi.fn>;
  };

  let mockRoleService: {
    listAllRoles: ReturnType<typeof vi.fn>;
  };

  let mockMeService: {
    me: ReturnType<typeof vi.fn>;
  };

  const mockTenant: TenantResponse = {
    id: 'tenant-123',
    appId: 'app-456',
    name: 'Acme Corp',
    slug: 'acme-corp',
    status: TenantResponseStatusEnum.Active,
    selfRegistrationEnabled: true,
    defaultRoleId: 'role-member',
    userCount: 5,
  };

  const mockRoles: RoleResponse[] = [
    {
      id: 'role-member',
      appId: 'app-456',
      tenantId: 'tenant-123',
      name: 'MEMBER',
      builtIn: false,
      description: 'Default member role',
    },
    {
      id: 'role-admin',
      appId: 'app-456',
      tenantId: 'tenant-123',
      name: 'ADMIN',
      builtIn: false,
      description: 'Administrator',
    },
    {
      id: 'role-tm',
      appId: 'app-456',
      tenantId: 'tenant-123',
      name: 'TENANT_MANAGER',
      builtIn: true,
      description: 'Tenant manager role',
    },
  ];

  beforeEach(async () => {
    mockTenantService = {
      getTenant: vi.fn().mockReturnValue(of(mockTenant)),
      updateTenantSettings: vi.fn().mockReturnValue(of(mockTenant)),
    };

    mockRoleService = {
      listAllRoles: vi.fn().mockReturnValue(of(mockRoles)),
    };

    mockMeService = {
      me: vi.fn().mockReturnValue(
        of({
          appId: 'app-456',
          tenantId: 'tenant-123',
          tenantName: 'Acme Corp',
          isTenantManager: true,
        }),
      ),
    };

    await TestBed.configureTestingModule({
      imports: [TenantSettingsComponent],
      providers: [
        {
          provide: ActivatedRoute,
          useValue: {
            snapshot: {
              paramMap: {
                get: (key: string) => (key === 'appSlug' ? 'acme-portal' : null),
              },
            },
          },
        },
        {
          provide: TenantSettingsService,
          useValue: {
            getTenant: mockTenantService.getTenant,
            updateSettings: mockTenantService.updateTenantSettings,
            listAllRoles: mockRoleService.listAllRoles,
            getMe: mockMeService.me,
          },
        },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(TenantSettingsComponent);
    component = fixture.componentInstance;
    toastService = TestBed.inject(ToastService);
    vi.spyOn(toastService, 'show');
    fixture.detectChanges();
  });

  it('should initialize and load tenant settings and selectable roles excluding TENANT_MANAGER', () => {
    expect(mockTenantService.getTenant).toHaveBeenCalledWith('app-456', 'tenant-123');
    expect(mockRoleService.listAllRoles).toHaveBeenCalledWith('app-456', 'tenant-123');

    expect(component.tenant()?.name).toBe('Acme Corp');
    expect(component.form.get('selfRegistrationEnabled')?.value).toBe(true);
    expect(component.form.get('defaultRoleId')?.value).toBe('role-member');

    // TENANT_MANAGER must be filtered out
    expect(component.assignableRoles().length).toBe(2);
    expect(component.assignableRoles().map((r) => r.name)).not.toContain('TENANT_MANAGER');
  });

  it('should display tenant slug for client integration', () => {
    const el: HTMLElement = fixture.nativeElement;
    const input: HTMLInputElement | null = el.querySelector('input[readonly]');
    expect(input?.value).toBe('acme-corp');
  });

  it('should submit updated settings with selfRegistrationEnabled and defaultRoleId', () => {
    component.form.patchValue({
      selfRegistrationEnabled: false,
      defaultRoleId: 'role-admin',
    });

    component.onSubmit();

    expect(mockTenantService.updateTenantSettings).toHaveBeenCalledWith('app-456', 'tenant-123', {
      selfRegistrationEnabled: false,
      defaultRoleId: 'role-admin',
    });
    expect(toastService.show).toHaveBeenCalledWith(
      expect.objectContaining({
        variant: 'success',
        description: expect.stringContaining('successfully'),
      }),
    );
  });

  it('should display error message on update failure', () => {
    mockTenantService.updateTenantSettings.mockReturnValue(
      throwError(
        () =>
          new HttpErrorResponse({
            status: 400,
            error: { code: 'invalid_default_role' },
          }),
      ),
    );

    component.onSubmit();

    expect(component.errorMessage()).toBe(
      'The selected default role is not valid for this tenant.',
    );
  });
});
