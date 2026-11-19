import { Component, input } from '@angular/core';

@Component({
  selector: 'app-empty-state',
  template: `<div class="py-8 text-center text-sm text-muted-foreground">{{ message() }}</div>`,
})
export class EmptyStateComponent {
  readonly message = input.required<string>();
}
