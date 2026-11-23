import { Component, input } from '@angular/core';

@Component({
  selector: 'app-danger-zone',
  standalone: true,
  template: `
    <section
      class="overflow-hidden rounded-xl border border-danger/40 bg-card"
      [attr.aria-labelledby]="headingId"
    >
      <div class="grid gap-1 border-b border-danger/20 px-6 py-4 max-md:px-4">
        <h2 [id]="headingId" class="text-lg leading-7 font-semibold text-danger">Danger zone</h2>
        @if (description()) {
          <p class="text-[13px] text-muted-foreground">{{ description() }}</p>
        }
      </div>
      <div class="divide-y divide-danger/20">
        <ng-content></ng-content>
      </div>
    </section>
  `,
  host: { class: 'block' },
})
export class DangerZoneComponent {
  readonly description = input<string>('');
  protected readonly headingId = `danger-zone-${Math.random().toString(36).slice(2, 9)}`;
}

@Component({
  selector: 'app-danger-zone-item',
  standalone: true,
  template: `
    <div
      class="flex flex-col gap-3 px-6 py-4 max-md:px-4 md:flex-row md:items-center md:justify-between"
    >
      <div class="grid gap-0.5">
        <p class="text-sm font-semibold text-foreground">{{ title() }}</p>
        <p class="text-[13px] text-muted-foreground">{{ description() }}</p>
      </div>
      <div class="shrink-0 max-md:[&_button]:w-full">
        <ng-content></ng-content>
      </div>
    </div>
  `,
  host: { class: 'block' },
})
export class DangerZoneItemComponent {
  readonly title = input.required<string>();
  readonly description = input.required<string>();
}
