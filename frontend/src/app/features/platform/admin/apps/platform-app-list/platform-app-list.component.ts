import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { PlatformAppService } from '../../../../../services/platform';
import { AppSummaryResponse } from '../../../../../core/api/model/models';
import { problemMessage } from '../../../../../core/errors/problem-message';

@Component({
  selector: 'app-platform-app-list',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule],
  templateUrl: './platform-app-list.component.html',
  styleUrl: './platform-app-list.component.css',
})
export class PlatformAppListComponent implements OnInit {
  private platformAppService = inject(PlatformAppService);
  private router = inject(Router);
  private fb = inject(FormBuilder);

  apps = signal<AppSummaryResponse[]>([]);
  loading = signal(true);
  creating = signal(false);
  showModal = signal(false);
  modalError = signal<string | null>(null);
  isSlugManuallyEdited = false;

  createForm = this.fb.group({
    name: ['', [Validators.required, Validators.minLength(2), Validators.maxLength(100)]],
    slug: ['', [Validators.required, Validators.pattern(/^[a-z0-9][a-z0-9-]{1,61}[a-z0-9]$/)]],
  });

  ngOnInit(): void {
    this.loadApps();
  }

  loadApps(): void {
    this.loading.set(true);
    this.platformAppService.listApps().subscribe({
      next: (apps) => {
        this.apps.set(apps || []);
        this.loading.set(false);
      },
      error: () => {
        this.loading.set(false);
      },
    });
  }

  goToDetail(appId: string): void {
    this.router.navigate(['/admin/apps', appId]);
  }

  openCreateModal(): void {
    this.createForm.reset();
    this.isSlugManuallyEdited = false;
    this.modalError.set(null);
    this.showModal.set(true);
  }

  closeCreateModal(): void {
    this.showModal.set(false);
  }

  onNameChange(): void {
    if (!this.isSlugManuallyEdited) {
      const name = this.createForm.get('name')?.value || '';
      const slug = name
        .toLowerCase()
        .trim()
        .replace(/[^a-z0-9\s-]/g, '')
        .replace(/[\s_]+/g, '-')
        .replace(/^-+|-+$/g, '');
      this.createForm.get('slug')?.setValue(slug, { emitEvent: false });
    }
  }

  onCreateSubmit(): void {
    if (this.createForm.invalid) {
      return;
    }

    this.creating.set(true);
    this.modalError.set(null);

    const { name, slug } = this.createForm.value;

    this.platformAppService.createApp({ name: name!, slug: slug! }).subscribe({
      next: () => {
        this.creating.set(false);
        this.closeCreateModal();
        this.loadApps();
      },
      error: (err) => {
        this.creating.set(false);
        this.modalError.set(problemMessage(err, 'Failed to create application.'));
      },
    });
  }
}
