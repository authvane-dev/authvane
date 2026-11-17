import { Component, computed, input, model } from '@angular/core';
import { CommonModule } from '@angular/common';
import { PermissionResponse } from '../../../core/api/model/permission-response';

export interface PermissionGroup {
  name: string;
  permissions: PermissionResponse[];
}

@Component({
  selector: 'app-permission-picker',
  standalone: true,
  imports: [CommonModule],
  templateUrl: './permission-picker.component.html',
  styleUrl: './permission-picker.component.css',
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
    return group.permissions.filter((p) => p.status === 'ACTIVE' && p.id);
  }

  getSelectableCountInGroup(group: PermissionGroup): number {
    return this.getSelectablePermissionsInGroup(group).length;
  }

  getSelectedCountInGroup(group: PermissionGroup): number {
    const selectableIds = new Set(this.getSelectablePermissionsInGroup(group).map((p) => p.id!));
    return this.selectedPermissionIds().filter((id) => selectableIds.has(id)).length;
  }

  isGroupFullySelected(group: PermissionGroup): boolean {
    const selectable = this.getSelectablePermissionsInGroup(group);
    if (selectable.length === 0) return false;
    const selected = this.selectedPermissionIds();
    return selectable.every((p) => selected.includes(p.id!));
  }

  isGroupPartiallySelected(group: PermissionGroup): boolean {
    const selectable = this.getSelectablePermissionsInGroup(group);
    if (selectable.length === 0) return false;
    const count = this.getSelectedCountInGroup(group);
    return count > 0 && count < selectable.length;
  }

  toggleGroup(group: PermissionGroup): void {
    const selectable = this.getSelectablePermissionsInGroup(group);
    if (selectable.length === 0) return;

    const selectableIds = selectable.map((p) => p.id!);
    const current = this.selectedPermissionIds();
    const allSelected = selectable.every((p) => current.includes(p.id!));

    if (allSelected) {
      // Deselect all selectable in this group
      this.selectedPermissionIds.set(current.filter((id) => !selectableIds.includes(id)));
    } else {
      // Select all selectable in this group
      const next = new Set([...current, ...selectableIds]);
      this.selectedPermissionIds.set(Array.from(next));
    }
  }
}
