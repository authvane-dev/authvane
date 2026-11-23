import { Component, computed, input } from '@angular/core';

@Component({
  selector: 'app-loading-state',
  template: `
    <div role="status" class="grid gap-3 p-4" aria-live="polite">
      <span class="sr-only">{{ message() }}</span>
      @for (row of rowList(); track row) {
        <div class="flex items-center gap-4" aria-hidden="true">
          <div class="h-4 w-1/4 animate-pulse rounded bg-muted"></div>
          <div class="h-4 w-1/3 animate-pulse rounded bg-muted"></div>
          <div class="h-4 flex-1 animate-pulse rounded bg-muted"></div>
        </div>
      }
    </div>
  `,
})
export class LoadingStateComponent {
  readonly message = input<string>('Loading...');
  readonly rows = input<number>(5);
  protected readonly rowList = computed(() => Array.from({ length: this.rows() }, (_, i) => i));
}
