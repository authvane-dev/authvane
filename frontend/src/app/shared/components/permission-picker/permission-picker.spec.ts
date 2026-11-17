import { ComponentFixture, TestBed } from '@angular/core/testing';
import { PermissionPickerComponent } from './permission-picker.component';
import {
  PermissionResponse,
  PermissionResponseSourceEnum,
  PermissionResponseStatusEnum,
} from '../../../core/api/model/permission-response';
import { describe, it, expect, beforeEach } from 'vitest';

describe('PermissionPickerComponent', () => {
  let fixture: ComponentFixture<PermissionPickerComponent>;
  let component: PermissionPickerComponent;

  const mockPermissions: PermissionResponse[] = [
    {
      id: 'p1',
      name: 'order:create',
      groupName: 'orders',
      status: PermissionResponseStatusEnum.Active,
      source: PermissionResponseSourceEnum.Code,
    },
    {
      id: 'p2',
      name: 'order:read',
      groupName: 'orders',
      status: PermissionResponseStatusEnum.Active,
      source: PermissionResponseSourceEnum.Code,
    },
    {
      id: 'p3',
      name: 'order:legacy',
      groupName: 'orders',
      status: PermissionResponseStatusEnum.Deprecated,
      source: PermissionResponseSourceEnum.Code,
    },
    {
      id: 'p4',
      name: 'user:read',
      groupName: 'users',
      status: PermissionResponseStatusEnum.Active,
      source: PermissionResponseSourceEnum.Manual,
    },
  ];

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [PermissionPickerComponent],
    }).compileComponents();

    fixture = TestBed.createComponent(PermissionPickerComponent);
    component = fixture.componentInstance;
    fixture.componentRef.setInput('permissions', mockPermissions);
    fixture.detectChanges();
  });

  it('should group permissions correctly', () => {
    const groups = component.groupedPermissions();
    expect(groups.length).toBe(2);
    expect(groups[0].name).toBe('orders');
    expect(groups[0].permissions.length).toBe(3);
    expect(groups[1].name).toBe('users');
    expect(groups[1].permissions.length).toBe(1);
  });

  it('should select all active permissions in group when group is toggled, excluding deprecated', () => {
    const ordersGroup = component.groupedPermissions().find((g) => g.name === 'orders')!;

    // Initial: none selected
    expect(component.isGroupFullySelected(ordersGroup)).toBe(false);

    // Toggle group ON
    component.toggleGroup(ordersGroup);

    // Active permissions p1 and p2 must be selected; deprecated p3 must NOT be selected
    expect(component.selectedPermissionIds()).toContain('p1');
    expect(component.selectedPermissionIds()).toContain('p2');
    expect(component.selectedPermissionIds()).not.toContain('p3');
    expect(component.isGroupFullySelected(ordersGroup)).toBe(true);

    // Toggle group OFF
    component.toggleGroup(ordersGroup);
    expect(component.selectedPermissionIds()).not.toContain('p1');
    expect(component.selectedPermissionIds()).not.toContain('p2');
    expect(component.isGroupFullySelected(ordersGroup)).toBe(false);
  });

  it('should not allow toggling a deprecated permission individually', () => {
    const deprecatedCheckbox = fixture.nativeElement.querySelector('#perm-p3') as HTMLInputElement;
    expect(deprecatedCheckbox.disabled).toBe(true);
  });

  it('should toggle individual active permission', () => {
    expect(component.isPermissionSelected('p4')).toBe(false);

    component.togglePermission('p4');
    expect(component.isPermissionSelected('p4')).toBe(true);

    component.togglePermission('p4');
    expect(component.isPermissionSelected('p4')).toBe(false);
  });
});
