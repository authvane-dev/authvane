import { Component, input } from '@angular/core';
import { LucideDynamicIcon, LucideLoaderCircle as LoaderCircle } from '@lucide/angular';

@Component({
  selector: 'app-spinner',
  standalone: true,
  imports: [LucideDynamicIcon],
  template: `<svg
    [lucideIcon]="icons.LoaderCircle"
    [size]="size()"
    class="animate-spin"
    aria-hidden="true"
  ></svg>`,
  host: { class: 'inline-flex' },
})
export class SpinnerComponent {
  readonly size = input<number>(16);
  protected readonly icons = { LoaderCircle };
}
