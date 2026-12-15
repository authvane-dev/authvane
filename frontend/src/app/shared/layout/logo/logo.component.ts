import { Component, input } from '@angular/core';

@Component({
  selector: 'app-logo',
  standalone: true,
  template: `
    @if (showName()) {
      <img
        src="brand/authvane-lockup-on-light.svg"
        alt="Authvane"
        class="h-7 w-auto shrink-0 dark:hidden"
        width="101"
        height="28"
      />
      <img
        src="brand/authvane-lockup-on-dark.svg"
        alt="Authvane"
        class="hidden h-7 w-auto shrink-0 dark:block"
        width="101"
        height="28"
      />
      <span
        class="rounded border border-border/80 bg-muted/60 px-1.5 py-0.5 text-[11px] font-medium leading-none tracking-wide text-muted-foreground"
      >
        Console
      </span>
    } @else {
      <img
        src="brand/authvane-logo.svg"
        alt="Authvane"
        class="size-7 shrink-0"
        width="28"
        height="28"
      />
    }
  `,
  host: { class: 'flex items-center gap-2' },
})
export class LogoComponent {
  readonly showName = input<boolean>(true);
}
