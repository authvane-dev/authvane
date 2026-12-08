import { Component, effect, input, model, output } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import {
  AlertComponent,
  ButtonDirective,
  DialogComponent,
  FormFieldComponent,
  FormErrorComponent,
  FormHintComponent,
  InputDirective,
  LabelDirective,
  SelectComponent,
} from '../../../../../shared/ui';
import { ClientResponse } from '../../../../../core/api/model/models';

const ORIGIN_REGEX = /^https?:\/\/[a-zA-Z0-9.-]+(:\d{1,5})?$/;

@Component({
  selector: 'app-client-form-dialog',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    DialogComponent,
    ButtonDirective,
    InputDirective,
    LabelDirective,
    FormFieldComponent,
    FormErrorComponent,
    FormHintComponent,
    SelectComponent,
    AlertComponent,
  ],
  templateUrl: './client-form-dialog.component.html',
})
export class ClientFormDialogComponent {
  readonly open = model<boolean>(false);
  readonly mode = input<'create' | 'edit'>('create');
  readonly client = input<ClientResponse | null>(null);
  readonly busy = input<boolean>(false);
  readonly errorMessage = input<string | null>(null);
  readonly fieldErrors = input<Record<string, string>>({});

  readonly submitted = output<{
    name: string;
    clientType: 'CONFIDENTIAL' | 'PUBLIC';
    allowedOrigins: string[];
    allowedRedirectUris: string[];
  }>();

  private fb = new FormBuilder();

  originError: string | null = null;

  form = this.fb.group({
    name: ['', [Validators.required, Validators.maxLength(150)]],
    clientType: ['CONFIDENTIAL' as 'CONFIDENTIAL' | 'PUBLIC', [Validators.required]],
    allowedOrigins: [''],
    allowedRedirectUris: [''],
  });

  constructor() {
    effect(() => {
      const c = this.client();
      const m = this.mode();
      const isOpen = this.open();

      if (isOpen) {
        this.originError = null;
        if (m === 'edit' && c) {
          this.form.patchValue({
            name: c.name || '',
            clientType: (c.clientType as 'CONFIDENTIAL' | 'PUBLIC') || 'CONFIDENTIAL',
            allowedOrigins: (c.allowedOrigins || []).join('\n'),
            allowedRedirectUris: (c.allowedRedirectUris || []).join('\n'),
          });
          this.form.get('clientType')?.disable();
        } else if (m === 'create') {
          this.form.get('clientType')?.enable();
          this.form.reset({
            name: '',
            clientType: 'CONFIDENTIAL',
            allowedOrigins: '',
            allowedRedirectUris: '',
          });
        }
      }
    });
  }

  onSubmit(): void {
    if (this.form.invalid) return;

    const val = this.form.getRawValue();
    const isPublic = val.clientType === 'PUBLIC';

    let origins: string[] = [];
    if (isPublic && val.allowedOrigins) {
      const rawLines = val.allowedOrigins
        .split('\n')
        .map((l) => l.trim())
        .filter((l) => !!l);
      for (const line of rawLines) {
        if (!ORIGIN_REGEX.test(line)) {
          this.originError =
            'Each origin must look like https://app.example.com with no path or trailing slash.';
          return;
        }
      }
      origins = rawLines;
    }

    const redirectUris = (val.allowedRedirectUris || '')
      .split('\n')
      .map((l) => l.trim())
      .filter((l) => !!l);

    this.originError = null;
    this.submitted.emit({
      name: val.name!,
      clientType: val.clientType as 'CONFIDENTIAL' | 'PUBLIC',
      allowedOrigins: origins,
      allowedRedirectUris: redirectUris,
    });
  }
}
