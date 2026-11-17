import { Component, computed, inject } from '@angular/core';
import { ButtonDirective } from '../../ui';
import { ThemeService } from '../../../core/theme/theme.service';

@Component({
  selector: 'app-theme-toggle',
  standalone: true,
  imports: [ButtonDirective],
  template: `
    <button
      hlmBtn
      variant="ghost"
      size="sm"
      type="button"
      (click)="themeService.cycle()"
      [attr.aria-label]="'Theme: ' + label()"
    >
      Theme: {{ label() }}
    </button>
  `,
})
export class ThemeToggleComponent {
  protected readonly themeService = inject(ThemeService);
  protected readonly label = computed(() => {
    const mode = this.themeService.mode();
    return mode === 'system' ? 'System' : mode === 'light' ? 'Light' : 'Dark';
  });
}
