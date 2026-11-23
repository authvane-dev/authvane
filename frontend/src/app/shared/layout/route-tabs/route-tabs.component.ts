import { Component, input } from '@angular/core';
import { RouterLink, RouterLinkActive } from '@angular/router';
import { LucideAngularModule, LucideIconData } from 'lucide-angular';

export interface RouteTab {
  label: string;
  icon: LucideIconData;
  link: string[];
}

@Component({
  selector: 'app-route-tabs',
  standalone: true,
  imports: [RouterLink, RouterLinkActive, LucideAngularModule],
  template: `
    <nav [attr.aria-label]="ariaLabel()" class="relative border-b min-w-0 max-w-full">
      <div class="flex gap-1 overflow-x-auto [scrollbar-width:none] max-md:pr-8">
        @for (tab of tabs(); track tab.label) {
          <a
            [routerLink]="tab.link"
            routerLinkActive="border-primary! text-foreground! font-medium"
            ariaCurrentWhenActive="page"
            class="-mb-px flex h-10 shrink-0 items-center gap-2 border-b-2 border-transparent px-3 text-sm text-muted-foreground transition-colors hover:text-foreground max-md:h-11"
          >
            <lucide-icon [img]="tab.icon" [size]="16" class="max-md:hidden" aria-hidden="true" />
            {{ tab.label }}
          </a>
        }
      </div>
      <div
        class="pointer-events-none absolute inset-y-0 right-0 w-8 bg-gradient-to-l from-background md:hidden"
        aria-hidden="true"
      ></div>
    </nav>
  `,
  host: { class: 'block min-w-0 max-w-full' },
})
export class RouteTabsComponent {
  readonly tabs = input.required<RouteTab[]>();
  readonly ariaLabel = input.required<string>();
}
