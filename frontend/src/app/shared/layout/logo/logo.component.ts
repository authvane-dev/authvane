import { Component, input } from '@angular/core';
import { LucideDynamicIcon, LucideShield as Shield } from '@lucide/angular';

@Component({
  selector: 'app-logo',
  standalone: true,
  imports: [LucideDynamicIcon],
  template: `
    <span
      class="flex size-7 shrink-0 items-center justify-center rounded-md bg-primary text-primary-foreground"
      aria-hidden="true"
    >
      <svg [lucideIcon]="icons.Shield" [size]="16"></svg>
    </span>
    @if (showName()) {
      <span class="text-[15px] font-semibold tracking-tight text-foreground">Authvane Console</span>
    }
  `,
  host: { class: 'flex items-center gap-2' },
})
export class LogoComponent {
  readonly showName = input<boolean>(true);
  protected readonly icons = { Shield };
}
