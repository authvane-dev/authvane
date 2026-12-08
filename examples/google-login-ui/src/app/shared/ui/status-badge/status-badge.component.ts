import { Component, computed, input } from '@angular/core';
import { BadgeDirective } from '../badge/badge.directive';
import { StatusKind, statusPresentation } from './status-presentation';

@Component({
  selector: 'app-status-badge',
  standalone: true,
  imports: [BadgeDirective],
  template: `
    <span hlmBadge [variant]="presentation().tone">
      <span class="size-1.5 rounded-full bg-current" aria-hidden="true"></span>
      {{ presentation().label }}
    </span>
  `,
})
export class StatusBadgeComponent {
  readonly kind = input.required<StatusKind>();
  readonly status = input<string | null | undefined>(null);

  protected readonly presentation = computed(() => statusPresentation(this.kind(), this.status()));
}
