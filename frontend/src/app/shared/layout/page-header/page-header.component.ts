import { Component, input } from '@angular/core';

@Component({
  selector: 'app-page-header',
  standalone: true,
  template: `
    <div class="flex flex-col gap-4 md:flex-row md:items-start md:justify-between">
      <div class="grid min-w-0 gap-1">
        <h1 class="text-[22px] leading-7 font-semibold tracking-tight md:text-2xl md:leading-8">
          {{ title() }}
        </h1>
        @if (description()) {
          <p class="text-sm text-muted-foreground">{{ description() }}</p>
        }
      </div>
      <div class="flex shrink-0 gap-2 max-md:[&_button]:w-full">
        <ng-content select="[pageActions]"></ng-content>
        <ng-content select="[headerActions]"></ng-content>
        <ng-content></ng-content>
      </div>
    </div>
  `,
  host: { class: 'block' },
})
export class PageHeaderComponent {
  readonly title = input.required<string>();
  readonly description = input<string>('');
}
