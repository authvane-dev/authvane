import { Component, inject, input, signal } from '@angular/core';
import { Clipboard } from '@angular/cdk/clipboard';
import { LucideCheck as Check, LucideCopy as Copy, LucideDynamicIcon } from '@lucide/angular';
import { ButtonDirective } from '../button/button.directive';
import { ToastService } from '../toast/toast.service';

@Component({
  selector: 'app-copy-button',
  standalone: true,
  imports: [ButtonDirective, LucideDynamicIcon],
  template: `
    <button
      hlmBtn
      variant="ghost"
      size="icon-sm"
      type="button"
      [attr.aria-label]="label()"
      (click)="copy()"
    >
      <svg [lucideIcon]="copied() ? icons.Check : icons.Copy" [size]="16" aria-hidden="true"></svg>
    </button>
  `,
})
export class CopyButtonComponent {
  readonly value = input.required<string>();
  readonly label = input.required<string>();

  private readonly clipboard = inject(Clipboard);
  private readonly toast = inject(ToastService);
  protected readonly copied = signal(false);
  protected readonly icons = { Copy, Check };

  protected copy(): void {
    if (!this.clipboard.copy(this.value())) return;
    this.copied.set(true);
    this.toast.show({ description: 'Copied', variant: 'success' });
    setTimeout(() => this.copied.set(false), 2000);
  }
}
