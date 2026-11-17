import { Component, effect, input, model, output } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import {
  ButtonDirective,
  DialogComponent,
  InputDirective,
  LabelDirective,
} from '../../../../../shared/ui';
import { PermissionResponse } from '../../../../../core/api/model/models';

@Component({
  selector: 'app-permission-form-dialog',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    DialogComponent,
    ButtonDirective,
    InputDirective,
    LabelDirective,
  ],
  templateUrl: './permission-form-dialog.component.html',
})
export class PermissionFormDialogComponent {
  readonly open = model<boolean>(false);
  readonly mode = input<'create' | 'edit'>('create');
  readonly permission = input<PermissionResponse | null>(null);
  readonly busy = input<boolean>(false);
  readonly errorMessage = input<string | null>(null);

  readonly submitted = output<{
    name: string;
    groupName: string;
    description?: string;
  }>();

  private fb = new FormBuilder();

  form = this.fb.group({
    name: [
      '',
      [Validators.required, Validators.pattern(/^[a-z0-9:._-]+$/), Validators.maxLength(150)],
    ],
    groupName: ['', [Validators.required, Validators.maxLength(100)]],
    description: ['', [Validators.maxLength(255)]],
  });

  constructor() {
    effect(() => {
      const p = this.permission();
      const m = this.mode();
      const isOpen = this.open();

      if (isOpen) {
        if (m === 'edit' && p) {
          this.form.patchValue({
            name: p.name || '',
            groupName: p.groupName || '',
            description: p.description || '',
          });
          this.form.get('name')?.disable();
        } else {
          this.form.reset({
            name: '',
            groupName: '',
            description: '',
          });
          this.form.get('name')?.enable();
        }
      }
    });
  }

  onSubmit(): void {
    if (this.form.invalid) return;
    const raw = this.form.getRawValue();
    this.submitted.emit({
      name: raw.name || '',
      groupName: raw.groupName || '',
      description: raw.description || undefined,
    });
  }
}
