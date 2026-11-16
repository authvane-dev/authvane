import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { AppManagementService } from '../../../core/api/api/app-management.service';
import { AppSummaryResponse } from '../../../core/api/model/app-summary-response';

@Component({
  selector: 'app-admin-app-list',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule],
  template: `
    <div class="space-y-6">
      <div class="flex items-center justify-between">
        <div>
          <h1 class="text-2xl font-bold tracking-tight text-foreground">Applications</h1>
          <p class="text-sm text-muted-foreground mt-1">Manage your registered applications and their identity configurations.</p>
        </div>
        <button
          (click)="openCreateModal()"
          class="px-4 py-2 bg-primary text-primary-foreground text-sm font-medium rounded-md hover:bg-primary/90 transition-colors shadow-sm"
        >
          + New Application
        </button>
      </div>

      <!-- Apps Table -->
      <div class="border rounded-lg bg-card overflow-hidden">
        <div *ngIf="loading()" class="p-8 text-center text-sm text-muted-foreground">
          Loading applications...
        </div>

        <div *ngIf="!loading() && apps().length === 0" class="p-12 text-center">
          <p class="text-base font-medium text-foreground">No applications found</p>
          <p class="text-sm text-muted-foreground mt-1">Get started by creating your first application.</p>
          <button
            (click)="openCreateModal()"
            class="mt-4 px-4 py-2 bg-primary text-primary-foreground text-sm font-medium rounded-md hover:bg-primary/90 transition-colors"
          >
            Create Application
          </button>
        </div>

        <table *ngIf="!loading() && apps().length > 0" class="w-full text-left border-collapse text-sm">
          <thead>
            <tr class="border-b bg-muted/50 text-xs font-semibold text-muted-foreground uppercase tracking-wider">
              <th class="py-3 px-4">Name</th>
              <th class="py-3 px-4">Slug</th>
              <th class="py-3 px-4">Status</th>
              <th class="py-3 px-4">Role</th>
              <th class="py-3 px-4 text-right">Actions</th>
            </tr>
          </thead>
          <tbody class="divide-y divide-border">
            <tr
              *ngFor="let app of apps()"
              (click)="goToDetail(app.id!)"
              class="hover:bg-accent/40 cursor-pointer transition-colors"
            >
              <td class="py-3.5 px-4 font-medium text-foreground">{{ app.name }}</td>
              <td class="py-3.5 px-4 font-mono text-xs text-muted-foreground">{{ app.slug }}</td>
              <td class="py-3.5 px-4">
                <span
                  class="inline-flex items-center px-2 py-0.5 rounded-full text-xs font-medium"
                  [ngClass]="{
                    'bg-green-500/10 text-green-700 dark:text-green-300': app.status === 'ACTIVE',
                    'bg-zinc-500/10 text-zinc-700 dark:text-zinc-400': app.status === 'DISABLED'
                  }"
                >
                  {{ app.status }}
                </span>
              </td>
              <td class="py-3.5 px-4">
                <span
                  class="inline-flex items-center px-2 py-0.5 rounded text-xs font-medium"
                  [ngClass]="{
                    'bg-blue-500/10 text-blue-700 dark:text-blue-300': app.primaryOwner,
                    'bg-muted text-muted-foreground': !app.primaryOwner
                  }"
                >
                  {{ app.primaryOwner ? 'Primary Owner' : 'Member' }}
                </span>
              </td>
              <td class="py-3.5 px-4 text-right">
                <button
                  (click)="goToDetail(app.id!); $event.stopPropagation()"
                  class="text-xs font-medium text-primary hover:underline"
                >
                  Manage →
                </button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <!-- Create App Modal -->
      <div
        *ngIf="showModal()"
        class="fixed inset-0 z-50 flex items-center justify-center bg-background/80 backdrop-blur-sm p-4"
      >
        <div class="w-full max-w-md bg-card border rounded-lg shadow-lg p-6 space-y-4">
          <div class="flex items-center justify-between">
            <h2 class="text-lg font-bold text-foreground">Create Application</h2>
            <button
              (click)="closeCreateModal()"
              class="text-muted-foreground hover:text-foreground text-sm font-semibold"
            >
              ✕
            </button>
          </div>

          <div *ngIf="modalError()" class="p-3 rounded-md bg-destructive/10 border border-destructive/20 text-xs text-destructive">
            {{ modalError() }}
          </div>

          <form [formGroup]="createForm" (ngSubmit)="onCreateSubmit()" class="space-y-4">
            <div>
              <label class="block text-xs font-medium text-foreground mb-1" for="createName">Application Name</label>
              <input
                id="createName"
                type="text"
                formControlName="name"
                (input)="onNameChange()"
                placeholder="Enterprise Portal"
                class="w-full px-3 py-2 border rounded-md text-sm bg-background focus:outline-none focus:ring-2 focus:ring-primary"
              />
            </div>

            <div>
              <label class="block text-xs font-medium text-foreground mb-1" for="createSlug">Application Slug</label>
              <input
                id="createSlug"
                type="text"
                formControlName="slug"
                (input)="isSlugManuallyEdited = true"
                placeholder="enterprise-portal"
                class="w-full px-3 py-2 border rounded-md text-sm bg-background focus:outline-none focus:ring-2 focus:ring-primary"
              />
              <p class="text-[11px] text-muted-foreground mt-1">Lower-case alphanumeric with hyphens (e.g. enterprise-portal).</p>
            </div>

            <div class="flex justify-end space-x-2 pt-2">
              <button
                type="button"
                (click)="closeCreateModal()"
                class="px-4 py-2 border rounded-md text-sm font-medium hover:bg-muted transition-colors"
              >
                Cancel
              </button>
              <button
                type="submit"
                [disabled]="createForm.invalid || creating()"
                class="px-4 py-2 bg-primary text-primary-foreground text-sm font-medium rounded-md hover:bg-primary/90 disabled:opacity-50 transition-colors"
              >
                <span *ngIf="creating()">Creating...</span>
                <span *ngIf="!creating()">Create</span>
              </button>
            </div>
          </form>
        </div>
      </div>
    </div>
  `
})
export class AppListComponent implements OnInit {
  private appManagementService = inject(AppManagementService);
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
    slug: ['', [Validators.required, Validators.pattern(/^[a-z0-9][a-z0-9-]{1,61}[a-z0-9]$/)]]
  });

  ngOnInit(): void {
    this.loadApps();
  }

  loadApps(): void {
    this.loading.set(true);
    this.appManagementService.listApps().subscribe({
      next: (apps) => {
        this.apps.set(apps || []);
        this.loading.set(false);
      },
      error: () => {
        this.loading.set(false);
      }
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

    this.appManagementService.createApp({ name: name!, slug: slug! }).subscribe({
      next: () => {
        this.creating.set(false);
        this.closeCreateModal();
        this.loadApps();
      },
      error: (err) => {
        this.creating.set(false);
        this.modalError.set(err?.error?.detail || err?.message || 'Failed to create application.');
      }
    });
  }
}
