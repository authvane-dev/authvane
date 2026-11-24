import { Component, computed, input } from '@angular/core';

@Component({
  selector: 'app-avatar',
  standalone: true,
  template: `{{ initials() }}`,
  host: {
    class:
      'inline-flex size-8 shrink-0 items-center justify-center rounded-full bg-primary/12 text-xs font-semibold text-primary',
    'aria-hidden': 'true',
  },
})
export class AvatarComponent {
  readonly firstName = input<string | null | undefined>(null);
  readonly lastName = input<string | null | undefined>(null);
  readonly email = input<string | null | undefined>(null);

  protected readonly initials = computed(() => {
    const first = this.firstName()?.trim().charAt(0) ?? '';
    const last = this.lastName()?.trim().charAt(0) ?? '';
    const fromName = `${first}${last}`.toUpperCase();
    if (fromName) return fromName;
    return (this.email()?.trim().charAt(0) ?? '?').toUpperCase();
  });
}
