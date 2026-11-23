import { Component } from '@angular/core';
import { ChevronDown, LucideAngularModule } from 'lucide-angular';

@Component({
  selector: 'app-select',
  standalone: true,
  imports: [LucideAngularModule],
  template: `
    <ng-content></ng-content>
    <lucide-icon
      [img]="icons.ChevronDown"
      [size]="16"
      class="pointer-events-none absolute right-3 top-1/2 -translate-y-1/2 text-muted-foreground"
      aria-hidden="true"
    />
  `,
  host: { class: 'relative block' },
})
export class SelectComponent {
  protected readonly icons = { ChevronDown };
}
