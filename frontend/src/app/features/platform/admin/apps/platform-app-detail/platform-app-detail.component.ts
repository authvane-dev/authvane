import { Component, effect, inject, input } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AppDetailStore } from '../app-detail.store';
import { BadgeDirective, statusBadgeVariant } from '../../../../../shared/ui';

@Component({
  selector: 'app-platform-app-detail',
  standalone: true,
  imports: [CommonModule, RouterOutlet, RouterLink, RouterLinkActive, BadgeDirective],
  templateUrl: './platform-app-detail.component.html',
})
export class PlatformAppDetailComponent {
  protected readonly store = inject(AppDetailStore);
  protected readonly statusBadgeVariant = statusBadgeVariant;

  readonly appId = input.required<string>();

  protected readonly sections = [
    { path: 'managers', label: 'Managers' },
    { path: 'clients', label: 'Clients' },
    { path: 'permissions', label: 'Permissions' },
    { path: 'role-templates', label: 'Role Templates' },
    { path: 'tenants', label: 'Tenants' },
    { path: 'signing-keys', label: 'Signing Keys' },
    { path: 'audit-events', label: 'Audit Events' },
    { path: 'settings', label: 'Settings' },
  ];

  constructor() {
    effect(() => this.store.load(this.appId()));
  }
}
