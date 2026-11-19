import { Component, input, output } from '@angular/core';
import { ButtonDirective } from '../button/button.directive';

@Component({
  selector: 'app-pagination',
  imports: [ButtonDirective],
  template: `
    <div
      class="px-4 py-3 border-t bg-muted/20 flex items-center justify-between text-xs text-muted-foreground"
    >
      <span>
        Total {{ totalElements() }} {{ itemLabel() }} (Page {{ page() + 1 }} of
        {{ totalPages() || 1 }})
      </span>
      <div class="flex space-x-2">
        <button
          hlmBtn
          variant="outline"
          size="sm"
          (click)="pageChange.emit(page() - 1)"
          [disabled]="page() === 0"
        >
          Previous
        </button>
        <button
          hlmBtn
          variant="outline"
          size="sm"
          (click)="pageChange.emit(page() + 1)"
          [disabled]="page() >= totalPages() - 1"
        >
          Next
        </button>
      </div>
    </div>
  `,
})
export class PaginationComponent {
  readonly page = input.required<number>();
  readonly totalPages = input.required<number>();
  readonly totalElements = input.required<number>();
  readonly itemLabel = input<string>('items');
  readonly pageChange = output<number>();
}
