import { Component, input, output } from '@angular/core';
import { ButtonDirective } from '../../ui/button/button.directive';

@Component({
  selector: 'app-error-state',
  imports: [ButtonDirective],
  template: `
    <div class="py-8 flex flex-col items-center gap-3 text-sm text-destructive">
      <span>{{ message() }}</span>
      <button hlmBtn variant="outline" size="sm" (click)="retry.emit()">Try again</button>
    </div>
  `,
})
export class ErrorStateComponent {
  readonly message = input.required<string>();
  readonly retry = output<void>();
}
