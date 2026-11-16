import { Component, Input, computed, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { cn } from '../core/utils';

@Component({
  selector: 'app-form-field, [appFormField], [hlmFormField]',
  standalone: true,
  imports: [CommonModule],
  template: `<ng-content></ng-content>`,
  host: {
    '[class]': 'classes()'
  }
})
export class FormFieldComponent {
  private readonly _userClass = signal<string>('');

  @Input('class')
  set userClass(value: string) {
    this._userClass.set(value);
  }

  protected readonly classes = computed(() =>
    cn('space-y-2 block', this._userClass())
  );
}

@Component({
  selector: 'app-form-error, [appFormError], [hlmFormError]',
  standalone: true,
  imports: [CommonModule],
  template: `<ng-content></ng-content>`,
  host: {
    '[class]': 'classes()'
  }
})
export class FormErrorComponent {
  private readonly _userClass = signal<string>('');

  @Input('class')
  set userClass(value: string) {
    this._userClass.set(value);
  }

  protected readonly classes = computed(() =>
    cn('text-xs font-medium text-destructive block', this._userClass())
  );
}
