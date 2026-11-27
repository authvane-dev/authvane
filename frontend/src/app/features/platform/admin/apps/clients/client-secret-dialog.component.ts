import { Component, input, model, signal } from '@angular/core';
import { LucideCheck as Check, LucideCopy as Copy, LucideDynamicIcon } from '@lucide/angular';
import {
  AlertComponent,
  ButtonDirective,
  DialogComponent,
  InputDirective,
} from '../../../../../shared/ui';

@Component({
  selector: 'app-client-secret-dialog',
  standalone: true,
  imports: [DialogComponent, ButtonDirective, InputDirective, AlertComponent, LucideDynamicIcon],
  templateUrl: './client-secret-dialog.component.html',
})
export class ClientSecretDialogComponent {
  readonly open = model<boolean>(false);
  readonly clientName = input<string>('');
  readonly clientId = input<string>('');
  readonly secret = input<string>('');

  copied = signal<boolean>(false);
  protected readonly Copy = Copy;
  protected readonly Check = Check;

  async copySecret(): Promise<void> {
    const val = this.secret();
    if (val && navigator.clipboard) {
      await navigator.clipboard.writeText(val);
      this.copied.set(true);
      setTimeout(() => this.copied.set(false), 2000);
    }
  }

  onClose(): void {
    this.open.set(false);
  }
}
