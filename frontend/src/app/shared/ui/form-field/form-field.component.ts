import { Component, Input, computed, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { CircleX, LucideAngularModule } from 'lucide-angular';
import { cn } from '../core/utils';

@Component({
  selector: 'app-form-field, [appFormField], [hlmFormField]',
  standalone: true,
  imports: [CommonModule],
  template: `<ng-content></ng-content>`,
  host: {
    '[class]': 'classes()',
  },
})
export class FormFieldComponent {
  private readonly _userClass = signal<string>('');

  @Input('class')
  set userClass(value: string) {
    this._userClass.set(value);
  }

  protected readonly classes = computed(() => cn('grid gap-1.5', this._userClass()));
}

@Component({
  selector: 'app-form-error, [appFormError], [hlmFormError]',
  standalone: true,
  imports: [LucideAngularModule],
  template: `<lucide-icon
      [img]="icons.CircleX"
      [size]="14"
      class="mt-0.5"
      aria-hidden="true"
    /><span><ng-content></ng-content></span>`,
  host: {
    '[class]': 'classes()',
  },
})
export class FormErrorComponent {
  private readonly _userClass = signal<string>('');
  protected readonly icons = { CircleX };

  @Input('class')
  set userClass(value: string) {
    this._userClass.set(value);
  }

  protected readonly classes = computed(() =>
    cn('flex items-start gap-1.5 text-[13px] leading-[18px] text-danger', this._userClass()),
  );
}

@Component({
  selector: 'app-form-hint, [appFormHint], [hlmFormHint]',
  standalone: true,
  template: `<ng-content></ng-content>`,
  host: {
    '[class]': 'classes()',
  },
})
export class FormHintComponent {
  private readonly _userClass = signal<string>('');

  @Input('class')
  set userClass(value: string) {
    this._userClass.set(value);
  }

  protected readonly classes = computed(() =>
    cn('block text-[13px] leading-[18px] text-muted-foreground', this._userClass()),
  );
}
