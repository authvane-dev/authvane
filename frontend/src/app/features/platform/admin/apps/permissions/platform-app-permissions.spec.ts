import { ComponentFixture, TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { describe, it, expect, beforeEach, vi } from 'vitest';
import { PlatformAppPermissionsComponent } from './platform-app-permissions.component';
import { AppDetailStore } from '../app-detail.store';
import { PlatformAppService } from '../../../../../services/platform';
import { ToastService } from '../../../../../shared/ui';
import { PermissionResponse } from '../../../../../core/api/model/models';

describe('PlatformAppPermissionsComponent', () => {
  let component: PlatformAppPermissionsComponent;
  let fixture: ComponentFixture<PlatformAppPermissionsComponent>;
  let mockAppService: {
    listPermissions: ReturnType<typeof vi.fn>;
    createPermission: ReturnType<typeof vi.fn>;
    updatePermission: ReturnType<typeof vi.fn>;
    deletePermission: ReturnType<typeof vi.fn>;
  };
  let mockStore: { app: ReturnType<typeof vi.fn> };
  let mockToast: { show: ReturnType<typeof vi.fn> };

  const mockPermissions: PermissionResponse[] = [
    {
      id: 'p1',
      name: 'users:read',
      groupName: 'Users',
      description: 'Read users',
      source: 'CODE' as any,
      status: 'ACTIVE' as any,
    },
    {
      id: 'p2',
      name: 'users:write',
      groupName: 'Users',
      description: 'Write users',
      source: 'MANUAL' as any,
      status: 'DEPRECATED' as any,
    },
    {
      id: 'p3',
      name: 'reports:export',
      groupName: 'Reports',
      description: 'Export reports',
      source: 'MANUAL' as any,
      status: 'ACTIVE' as any,
    },
  ];

  beforeEach(async () => {
    mockAppService = {
      listPermissions: vi.fn().mockReturnValue(
        of({
          content: mockPermissions,
          page: 0,
          size: 20,
          totalElements: 3,
          totalPages: 1,
          first: true,
          last: true,
        }),
      ),
      createPermission: vi.fn(),
      updatePermission: vi.fn(),
      deletePermission: vi.fn(),
    };

    mockStore = {
      app: vi.fn().mockReturnValue({
        id: 'app-1',
        name: 'Test App',
        slug: 'test-app',
      }),
    };

    mockToast = { show: vi.fn() };

    await TestBed.configureTestingModule({
      imports: [PlatformAppPermissionsComponent],
      providers: [
        { provide: PlatformAppService, useValue: mockAppService },
        { provide: AppDetailStore, useValue: mockStore },
        { provide: ToastService, useValue: mockToast },
      ],
    }).compileComponents();

    fixture = TestBed.createComponent(PlatformAppPermissionsComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should load and display permissions grouped by groupName', () => {
    expect(component).toBeTruthy();
    expect(mockAppService.listPermissions).toHaveBeenCalledWith('app-1', { page: 0, size: 20 });
    expect(component.filteredGroups().length).toBe(2);
  });

  it('should not display Edit/Delete buttons on CODE source permissions and have [aria-label="Managed by code"]', () => {
    const compiled = fixture.nativeElement as HTMLElement;
    const codeManaged = compiled.querySelector('[aria-label="Managed by code"]');
    expect(codeManaged).not.toBeNull();

    // Check that CODE item row has no app-row-actions
    const p1Row = Array.from(compiled.querySelectorAll('tbody tr')).find((tr) =>
      tr.textContent?.includes('users:read'),
    );
    expect(p1Row?.querySelector('app-row-actions')).toBeNull();
  });

  it('should hide deprecated permissions when hideDeprecated filter is active', () => {
    component.hideDeprecated.set(true);
    fixture.detectChanges();

    const allItems = component.filteredGroups().flatMap((g) => g.items);
    expect(allItems.some((p) => p.status === 'DEPRECATED')).toBe(false);
    expect(allItems.length).toBe(2);
  });
});
