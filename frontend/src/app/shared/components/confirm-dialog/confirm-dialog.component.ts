import { Component, computed, input, model, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import {
  ButtonDirective,
  DialogComponent,
  InputDirective,
  LabelDirective,
  SpinnerComponent,
} from '../../ui';

@Component({
  selector: 'app-confirm-dialog',
  standalone: true,
  imports: [
    FormsModule,
    DialogComponent,
    ButtonDirective,
    InputDirective,
    LabelDirective,
    SpinnerComponent,
  ],
  templateUrl: './confirm-dialog.component.html',
})
export class ConfirmDialogComponent {
  readonly open = model<boolean>(false);
  readonly title = input.required<string>();
  readonly description = input<string>('');
  readonly confirmLabel = input<string>('Confirm');
  readonly cancelLabel = input<string>('Cancel');
  readonly variant = input<'default' | 'destructive'>('default');
  readonly confirmationText = input<string | null>(null);
  readonly busy = input<boolean>(false);
  readonly busyLabel = input<string>('Working…');
  readonly errorMessage = input<string | null>(null);

  readonly confirmed = output<void>();

  protected readonly typedText = signal('');

  protected readonly canConfirm = computed(() => {
    const expected = this.confirmationText();
    return !this.busy() && (expected === null || this.typedText().trim() === expected);
  });

  protected onOpenChange(value: boolean): void {
    this.open.set(value);
    if (!value) {
      this.typedText.set('');
    }
  }

  protected onConfirm(): void {
    if (this.canConfirm()) {
      this.confirmed.emit();
    }
  }

  protected onCancel(): void {
    this.onOpenChange(false);
  }
}
