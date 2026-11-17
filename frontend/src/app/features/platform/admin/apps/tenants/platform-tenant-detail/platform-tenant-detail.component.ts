import { Component, effect, inject, input } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { TenantDetailStore } from '../tenant-detail.store';
import { BadgeDirective, statusBadgeVariant } from '../../../../../../shared/ui';

@Component({
  selector: 'app-platform-tenant-detail',
  standalone: true,
  imports: [CommonModule, RouterOutlet, RouterLink, RouterLinkActive, BadgeDirective],
  templateUrl: './platform-tenant-detail.component.html',
})
export class PlatformTenantDetailComponent {
  protected readonly store = inject(TenantDetailStore);
  protected readonly statusBadgeVariant = statusBadgeVariant;

  readonly appId = input.required<string>();
  readonly tenantId = input.required<string>();

  protected readonly sections = [
    { path: 'settings', label: 'Settings' },
    { path: 'tenant-managers', label: 'Tenant Managers' },
    { path: 'users', label: 'Users' },
    { path: 'roles', label: 'Roles' },
  ];

  constructor() {
    effect(() => {
      const aid = this.appId();
      const tid = this.tenantId();
      if (aid && tid) {
        this.store.load(aid, tid);
      }
    });
  }
}
