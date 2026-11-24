import { Component, input, signal } from '@angular/core';
import { Eye, EyeOff, LucideAngularModule } from 'lucide-angular';
import { ButtonDirective } from '../button/button.directive';

@Component({
  selector: 'app-password-toggle',
  standalone: true,
  imports: [ButtonDirective, LucideAngularModule],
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
      <lucide-icon [img]="visible() ? icons.EyeOff : icons.Eye" [size]="16" aria-hidden="true" />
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
