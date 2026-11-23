import { Component, input, model } from '@angular/core';

let nextSwitchId = 0;

@Component({
  selector: 'app-switch',
  standalone: true,
  template: `
    <label [for]="inputId" class="flex cursor-pointer items-center justify-between gap-3">
      <span class="text-sm font-medium">{{ label() }}</span>
      <input
        type="checkbox"
        role="switch"
        class="peer sr-only"
        [id]="inputId"
        [checked]="checked()"
        [disabled]="disabled()"
        (change)="checked.set($any($event.target).checked)"
      />
      <span
        aria-hidden="true"
        class="relative inline-flex h-6 w-11 shrink-0 items-center rounded-full bg-input transition-colors after:absolute after:left-0.5 after:size-5 after:rounded-full after:bg-background after:transition-transform peer-checked:bg-primary peer-checked:after:translate-x-5 peer-focus-visible:ring-2 peer-focus-visible:ring-ring peer-focus-visible:ring-offset-2 peer-focus-visible:ring-offset-background peer-disabled:opacity-50"
      ></span>
    </label>
  `,
})
export class SwitchComponent {
  readonly label = input.required<string>();
  readonly checked = model<boolean>(false);
  readonly disabled = input<boolean>(false);
  protected readonly inputId = `app-switch-${nextSwitchId++}`;
}
