import { Component, input, model, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ButtonDirective, DialogComponent } from '../../../../../shared/ui';

@Component({
  selector: 'app-client-secret-dialog',
  standalone: true,
  imports: [CommonModule, DialogComponent, ButtonDirective],
  templateUrl: './client-secret-dialog.component.html',
})
export class ClientSecretDialogComponent {
  readonly open = model<boolean>(false);
  readonly clientName = input<string>('');
  readonly clientId = input<string>('');
  readonly secret = input<string>('');

  copied = signal<boolean>(false);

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
