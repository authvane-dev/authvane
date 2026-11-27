import { Component, input, signal } from '@angular/core';
import { LucideDynamicIcon, LucideEye as Eye, LucideEyeOff as EyeOff } from '@lucide/angular';
import { ButtonDirective } from '../button/button.directive';

@Component({
  selector: 'app-password-toggle',
  standalone: true,
  imports: [ButtonDirective, LucideDynamicIcon],
  template: `
    <button
      hlmBtn
      variant="ghost"
      size="icon-sm"
      type="button"
      [attr.aria-label]="visible() ? 'Hide password' : 'Show password'"
      [attr.aria-pressed]="visible()"
      (click)="toggle()"
    >
      <svg [lucideIcon]="visible() ? icons.EyeOff : icons.Eye" [size]="16" aria-hidden="true"></svg>
    </button>
  `,
  host: { class: 'absolute right-1 top-1/2 -translate-y-1/2' },
})
export class PasswordToggleComponent {
  readonly target = input.required<HTMLInputElement>();
  protected readonly visible = signal(false);
  protected readonly icons = { Eye, EyeOff };

  protected toggle(): void {
    const next = !this.visible();
    this.visible.set(next);
    this.target().type = next ? 'text' : 'password';
  }
}
