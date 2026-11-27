import { Component } from '@angular/core';
import { LucideChevronDown as ChevronDown, LucideDynamicIcon } from '@lucide/angular';

@Component({
  selector: 'app-select',
  standalone: true,
  imports: [LucideDynamicIcon],
  template: `
    <ng-content></ng-content>
    <svg
      [lucideIcon]="icons.ChevronDown"
      [size]="16"
      class="pointer-events-none absolute right-3 top-1/2 -translate-y-1/2 text-muted-foreground"
      aria-hidden="true"
    ></svg>
  `,
  host: { class: 'relative block' },
})
export class SelectComponent {
  protected readonly icons = { ChevronDown };
}
