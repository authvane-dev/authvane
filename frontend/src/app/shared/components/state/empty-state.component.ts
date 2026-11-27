import { Component, input } from '@angular/core';
import { LucideDynamicIcon, LucideInbox as Inbox } from '@lucide/angular';

@Component({
  selector: 'app-empty-state',
  standalone: true,
  imports: [LucideDynamicIcon],
  template: `
    <div class="flex flex-col items-center gap-3 px-4 py-10 text-center">
      <span
        class="flex size-10 items-center justify-center rounded-full bg-muted text-muted-foreground"
      >
        <svg [lucideIcon]="icons.Inbox" [size]="20" aria-hidden="true"></svg>
      </span>
      <div class="grid gap-1">
        <p class="text-sm font-semibold text-foreground">{{ message() }}</p>
        @if (hint()) {
          <p class="text-[13px] text-muted-foreground">{{ hint() }}</p>
        }
      </div>
      <ng-content></ng-content>
    </div>
  `,
})
export class EmptyStateComponent {
  readonly message = input.required<string>();
  readonly hint = input<string>('');
  protected readonly icons = { Inbox };
}
