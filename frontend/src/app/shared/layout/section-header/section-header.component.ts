import { Component, input } from '@angular/core';

@Component({
  selector: 'app-section-header',
  standalone: true,
  template: `
    <div class="flex flex-col gap-4 md:flex-row md:items-start md:justify-between">
      <div class="grid min-w-0 gap-1">
        <h2 class="text-lg leading-7 font-semibold">
          {{ title() }}
        </h2>
        @if (description()) {
          <p class="text-sm text-muted-foreground">{{ description() }}</p>
        }
      </div>
      <div class="flex shrink-0 gap-2 max-md:[&_button]:w-full">
        <ng-content select="[sectionActions]"></ng-content>
        <ng-content></ng-content>
      </div>
    </div>
  `,
  host: { class: 'block' },
})
export class SectionHeaderComponent {
  readonly title = input.required<string>();
  readonly description = input<string>('');
}
