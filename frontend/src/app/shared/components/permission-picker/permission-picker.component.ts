import { Component, computed, input, model } from '@angular/core';
import { PermissionResponse } from '../../../core/api/model/models';
import { BadgeDirective, CheckboxDirective, StatusBadgeComponent } from '../../ui';

export interface PermissionGroup {
  name: string;
  permissions: PermissionResponse[];
}

@Component({
  selector: 'app-permission-picker',
  standalone: true,
  imports: [BadgeDirective, CheckboxDirective, StatusBadgeComponent],
  templateUrl: './permission-picker.component.html',
})
export class PermissionPickerComponent {
  permissions = input<PermissionResponse[]>([]);
  selectedPermissionIds = model<string[]>([]);

  groupedPermissions = computed<PermissionGroup[]>(() => {
    const list = this.permissions();
    const map = new Map<string, PermissionResponse[]>();

    for (const p of list) {
      const g = p.groupName || 'Default';
      if (!map.has(g)) {
        map.set(g, []);
      }
      map.get(g)!.push(p);
    }

    return Array.from(map.entries())
      .map(([name, permissions]) => ({ name, permissions }))
      .sort((a, b) => a.name.localeCompare(b.name));
  });

  isPermissionSelected(id: string): boolean {
    return this.selectedPermissionIds().includes(id);
  }

  togglePermission(id: string): void {
    const current = this.selectedPermissionIds();
    if (current.includes(id)) {
      this.selectedPermissionIds.set(current.filter((item) => item !== id));
    } else {
      this.selectedPermissionIds.set([...current, id]);
    }
  }

  private getSelectablePermissionsInGroup(group: PermissionGroup): PermissionResponse[] {
    return group.permissions.filter((p) => p.status !== 'DEPRECATED');
  }

  isGroupFullySelected(group: PermissionGroup): boolean {
    const selectable = this.getSelectablePermissionsInGroup(group);
    if (selectable.length === 0) return false;
    return selectable.every((p) => this.isPermissionSelected(p.id!));
  }

  isGroupPartiallySelected(group: PermissionGroup): boolean {
    const selectable = this.getSelectablePermissionsInGroup(group);
    if (selectable.length === 0) return false;
    const count = selectable.filter((p) => this.isPermissionSelected(p.id!)).length;
    return count > 0 && count < selectable.length;
  }

  toggleGroup(group: PermissionGroup): void {
    const selectable = this.getSelectablePermissionsInGroup(group);
    const allSelected = this.isGroupFullySelected(group);
    const current = new Set(this.selectedPermissionIds());

    if (allSelected) {
      for (const p of selectable) {
        current.delete(p.id!);
      }
    } else {
      for (const p of selectable) {
        current.add(p.id!);
      }
    }
    this.selectedPermissionIds.set(Array.from(current));
  }

  getSelectedCountInGroup(group: PermissionGroup): number {
    return group.permissions.filter((p) => this.isPermissionSelected(p.id!)).length;
  }

  getSelectableCountInGroup(group: PermissionGroup): number {
    return this.getSelectablePermissionsInGroup(group).length;
  }
}
