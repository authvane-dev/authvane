import { Component, computed, input, output } from '@angular/core';
import {
  LucideChevronLeft as ChevronLeft,
  LucideChevronRight as ChevronRight,
  LucideDynamicIcon,
} from '@lucide/angular';
import { ButtonDirective } from '../button/button.directive';

@Component({
  selector: 'app-pagination',
  imports: [ButtonDirective, LucideDynamicIcon],
  template: `
    <div
      class="flex items-center justify-between gap-3 border-t px-4 py-3 text-[13px] text-muted-foreground"
    >
      <span>{{ countLabel() }}</span>
      <div class="flex items-center gap-2">
        <span class="max-md:hidden">Page {{ page() + 1 }} of {{ totalPages() || 1 }}</span>
        <button
          hlmBtn
          variant="outline"
          size="sm"
          type="button"
          aria-label="Previous page"
          (click)="pageChange.emit(page() - 1)"
          [disabled]="page() === 0"
        >
          <svg [lucideIcon]="icons.ChevronLeft" [size]="16" aria-hidden="true"></svg>
          <span class="max-md:hidden">Previous</span>
        </button>
        <button
          hlmBtn
          variant="outline"
          size="sm"
          type="button"
          aria-label="Next page"
          (click)="pageChange.emit(page() + 1)"
          [disabled]="page() >= totalPages() - 1"
        >
          <span class="max-md:hidden">Next</span>
          <svg [lucideIcon]="icons.ChevronRight" [size]="16" aria-hidden="true"></svg>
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
  readonly itemLabelSingular = input<string>('');
  readonly pageChange = output<number>();

  protected readonly icons = { ChevronLeft, ChevronRight };
  protected readonly countLabel = computed(() => {
    const total = this.totalElements();
    const label =
      total === 1 && this.itemLabelSingular() ? this.itemLabelSingular() : this.itemLabel();
    return `${total} ${label}`;
  });
}
