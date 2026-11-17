import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { describe, it, expect, beforeEach, vi } from 'vitest';
import { TenantRoleDialogComponent } from './tenant-role-dialog.component';
import { RoleManagementService } from '../../../../core/api/api/role-management.service';

describe('TenantRoleDialogComponent', () => {
  let component: TenantRoleDialogComponent;
  let fixture: ComponentFixture<TenantRoleDialogComponent>;

  let mockRoleService: {
    createRole: ReturnType<typeof vi.fn>;
    updateRole: ReturnType<typeof vi.fn>;
  };

  beforeEach(async () => {
    mockRoleService = {
      createRole: vi.fn().mockReturnValue(of({})),
      updateRole: vi.fn().mockReturnValue(of({})),
    };

    await TestBed.configureTestingModule({
      imports: [TenantRoleDialogComponent],
      providers: [{ provide: RoleManagementService, useValue: mockRoleService }],
    }).compileComponents();

    fixture = TestBed.createComponent(TenantRoleDialogComponent);
    component = fixture.componentInstance;
    component.appId = 'app-1';
    component.tenantId = 't-1';
    fixture.detectChanges();
  });

  it('should initialize empty form for create mode', () => {
    expect(component.form.get('name')?.value).toBe('');
    expect(component.form.get('name')?.enabled).toBe(true);
  });

  it('should prevent creating TENANT_MANAGER role', () => {
    component.form.patchValue({ name: 'TENANT_MANAGER' });
    component.onSubmit();

    expect(component.errorMessage()).toContain('reserved role name');
    expect(mockRoleService.createRole).not.toHaveBeenCalled();
  });

  it('should submit valid new role', () => {
    component.form.patchValue({ name: 'DEVELOPER', description: 'Dev team' });
    const savedSpy = vi.spyOn(component.saved, 'emit');
    component.onSubmit();

    expect(mockRoleService.createRole).toHaveBeenCalledWith('app-1', 't-1', {
      name: 'DEVELOPER',
      description: 'Dev team',
    });
    expect(savedSpy).toHaveBeenCalled();
  });

  it('should disable name input when editing built-in role', () => {
    component.role = {
      id: 'role-tm',
      appId: 'app-1',
      tenantId: 't-1',
      name: 'TENANT_MANAGER',
      builtIn: true,
      description: 'Built-in manager',
    };
    component.ngOnInit();
    fixture.detectChanges();

    expect(component.form.get('name')?.disabled).toBe(true);
  });
});
