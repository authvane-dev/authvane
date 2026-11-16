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
  template: `
    <div class="space-y-4">
      <div *ngIf="groupedPermissions().length === 0" class="text-xs text-muted-foreground p-4 text-center border rounded-lg">
        No permissions available.
      </div>

      <div *ngFor="let group of groupedPermissions()" class="border rounded-lg bg-card overflow-hidden">
        <!-- Group Header with Group Checkbox -->
        <div class="px-4 py-3 bg-muted/40 border-b flex items-center justify-between">
          <label class="flex items-center space-x-2.5 cursor-pointer">
            <input
              type="checkbox"
              [checked]="isGroupFullySelected(group)"
              [indeterminate]="isGroupPartiallySelected(group)"
              (change)="toggleGroup(group)"
              class="h-4 w-4 rounded border-gray-300 text-primary focus:ring-primary"
            />
            <span class="text-xs font-semibold uppercase tracking-wider text-foreground">{{ group.name }}</span>
          </label>
          <span class="text-[11px] text-muted-foreground">
            {{ getSelectedCountInGroup(group) }} / {{ getSelectableCountInGroup(group) }} selected
          </span>
        </div>

        <!-- Group Permissions List -->
        <div class="p-3 grid grid-cols-1 md:grid-cols-2 gap-2">
          <div
            *ngFor="let p of group.permissions"
            class="flex items-start space-x-2.5 p-2 rounded-md hover:bg-muted/30 transition-colors"
            [ngClass]="{ 'opacity-50': p.status === 'DEPRECATED' }"
          >
            <input
              type="checkbox"
              [id]="'perm-' + p.id"
              [checked]="isPermissionSelected(p.id!)"
              [disabled]="p.status === 'DEPRECATED'"
              (change)="togglePermission(p.id!)"
              class="h-4 w-4 mt-0.5 rounded border-gray-300 text-primary focus:ring-primary disabled:cursor-not-allowed"
            />
            <label [for]="'perm-' + p.id" class="text-xs select-none" [ngClass]="p.status === 'DEPRECATED' ? 'cursor-not-allowed' : 'cursor-pointer'">
              <div class="flex items-center space-x-2">
                <span class="font-mono font-medium text-foreground">{{ p.name }}</span>
                <span
                  *ngIf="p.status === 'DEPRECATED'"
                  class="inline-flex items-center px-1.5 py-0.2 rounded text-[10px] bg-destructive/10 text-destructive font-medium"
                >
                  Deprecated
                </span>
                <span
                  class="inline-flex items-center px-1.5 py-0.2 rounded text-[10px] bg-muted text-muted-foreground font-medium"
                >
                  {{ p.source }}
                </span>
              </div>
              <p *ngIf="p.description" class="text-[11px] text-muted-foreground mt-0.5">{{ p.description }}</p>
            </label>
          </div>
        </div>
      </div>
    </div>
  `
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
      this.selectedPermissionIds.set(current.filter(item => item !== id));
    } else {
      this.selectedPermissionIds.set([...current, id]);
    }
  }

  private getSelectablePermissionsInGroup(group: PermissionGroup): PermissionResponse[] {
    return group.permissions.filter(p => p.status === 'ACTIVE' && p.id);
  }

  getSelectableCountInGroup(group: PermissionGroup): number {
    return this.getSelectablePermissionsInGroup(group).length;
  }

  getSelectedCountInGroup(group: PermissionGroup): number {
    const selectableIds = new Set(this.getSelectablePermissionsInGroup(group).map(p => p.id!));
    return this.selectedPermissionIds().filter(id => selectableIds.has(id)).length;
  }

  isGroupFullySelected(group: PermissionGroup): boolean {
    const selectable = this.getSelectablePermissionsInGroup(group);
    if (selectable.length === 0) return false;
    const selected = this.selectedPermissionIds();
    return selectable.every(p => selected.includes(p.id!));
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

    const selectableIds = selectable.map(p => p.id!);
    const current = this.selectedPermissionIds();
    const allSelected = selectable.every(p => current.includes(p.id!));

    if (allSelected) {
      // Deselect all selectable in this group
      this.selectedPermissionIds.set(current.filter(id => !selectableIds.includes(id)));
    } else {
      // Select all selectable in this group
      const next = new Set([...current, ...selectableIds]);
      this.selectedPermissionIds.set(Array.from(next));
    }
  }
}
