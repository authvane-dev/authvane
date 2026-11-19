import { Component, input } from '@angular/core';

@Component({
  selector: 'app-loading-state',
  template: `<div class="py-8 text-center text-sm text-muted-foreground">{{ message() }}</div>`,
})
export class LoadingStateComponent {
  readonly message = input<string>('Loading...');
}
