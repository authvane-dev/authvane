import { Component, input } from '@angular/core';
import { LoaderCircle, LucideAngularModule } from 'lucide-angular';

@Component({
  selector: 'app-spinner',
  standalone: true,
  imports: [LucideAngularModule],
  template: `<lucide-icon
    [img]="icons.LoaderCircle"
    [size]="size()"
    class="animate-spin"
    aria-hidden="true"
  />`,
  host: { class: 'inline-flex' },
})
export class SpinnerComponent {
  readonly size = input<number>(16);
  protected readonly icons = { LoaderCircle };
}
