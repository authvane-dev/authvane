import { Component, computed, inject } from '@angular/core';
import { CdkMenu, CdkMenuItemRadio, CdkMenuTrigger } from '@angular/cdk/menu';
import {
  LucideCheck as Check,
  LucideDynamicIcon,
  LucideMonitor as Monitor,
  LucideMoon as Moon,
  LucideSun as Sun,
  type LucideIcon,
} from '@lucide/angular';
import { ButtonDirective } from '../../ui';
import { ThemeMode, ThemeService } from '../../../core/theme/theme.service';

@Component({
  selector: 'app-theme-toggle',
  standalone: true,
  imports: [ButtonDirective, CdkMenu, CdkMenuItemRadio, CdkMenuTrigger, LucideDynamicIcon],
  template: `
    <button
      hlmBtn
      variant="ghost"
      size="icon"
      type="button"
      [attr.aria-label]="'Theme: ' + label()"
      [cdkMenuTriggerFor]="menu"
    >
      <svg [lucideIcon]="icon()" [size]="16" aria-hidden="true"></svg>
    </button>
    <ng-template #menu>
      <div
        cdkMenu
        class="min-w-36 rounded-lg border bg-popover p-1 text-popover-foreground shadow-raised"
      >
        @for (option of options; track option.mode) {
          <button
            cdkMenuItemRadio
            type="button"
            class="flex w-full items-center gap-2 rounded-sm px-2 py-1.5 text-left text-sm outline-none hover:bg-accent focus:bg-accent max-md:min-h-11"
            [cdkMenuItemChecked]="themeService.mode() === option.mode"
            (cdkMenuItemTriggered)="themeService.setMode(option.mode)"
          >
            <svg [lucideIcon]="option.icon" [size]="16" aria-hidden="true"></svg>
            <span class="flex-1">{{ option.label }}</span>
            @if (themeService.mode() === option.mode) {
              <svg [lucideIcon]="icons.Check" [size]="14" aria-hidden="true"></svg>
            }
          </button>
        }
      </div>
    </ng-template>
  `,
})
export class ThemeToggleComponent {
  protected readonly themeService = inject(ThemeService);
  protected readonly icons = { Check };
  protected readonly options: { mode: ThemeMode; label: string; icon: LucideIcon }[] = [
    { mode: 'light', label: 'Light', icon: Sun },
    { mode: 'dark', label: 'Dark', icon: Moon },
    { mode: 'system', label: 'System', icon: Monitor },
  ];
  protected readonly label = computed(() => {
    const mode = this.themeService.mode();
    return mode === 'system' ? 'System' : mode === 'light' ? 'Light' : 'Dark';
  });
  protected readonly icon = computed(() => {
    const mode = this.themeService.mode();
    return mode === 'system' ? Monitor : mode === 'light' ? Sun : Moon;
  });
}
