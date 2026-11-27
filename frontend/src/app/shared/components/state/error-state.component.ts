import { Component, input, output } from '@angular/core';
import { LucideCircleX as CircleX, LucideDynamicIcon } from '@lucide/angular';
import { ButtonDirective } from '../../ui/button/button.directive';

@Component({
  selector: 'app-error-state',
  standalone: true,
  imports: [ButtonDirective, LucideDynamicIcon],
  template: `
    <div role="alert" class="flex flex-col items-center gap-3 px-4 py-10 text-center">
      <span class="flex size-10 items-center justify-center rounded-full bg-danger/12 text-danger">
        <svg [lucideIcon]="icons.CircleX" [size]="20" aria-hidden="true"></svg>
      </span>
      <div class="grid gap-1">
        <p class="text-sm font-semibold text-foreground">{{ title() }}</p>
        <p class="text-[13px] text-muted-foreground">{{ message() }}</p>
      </div>
      <button hlmBtn variant="outline" size="sm" type="button" (click)="retry.emit()">
        Try again
      </button>
    </div>
  `,
})
export class ErrorStateComponent {
  readonly title = input<string>('Something went wrong');
  readonly message = input.required<string>();
  readonly retry = output<void>();
  protected readonly icons = { CircleX };
}
