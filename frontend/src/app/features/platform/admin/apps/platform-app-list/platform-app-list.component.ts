import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import {
  LucideChevronRight as ChevronRight,
  LucideDynamicIcon,
  LucidePlus as Plus,
} from '@lucide/angular';
import { PlatformAppService } from '../../../../../services/platform';
import { AppSummaryResponse } from '../../../../../core/api/model/models';
import { problemMessage } from '../../../../../core/errors/problem-message';
import {
  LoadingStateComponent,
  EmptyStateComponent,
  ErrorStateComponent,
} from '../../../../../shared/components/state';
import {
  AlertComponent,
  ButtonDirective,
  InputDirective,
  LabelDirective,
  TableComponent,
  TableHeaderComponent,
  TableBodyComponent,
  TableRowComponent,
  TableHeadComponent,
  TableCellComponent,
  BadgeDirective,
  DialogComponent,
  FormFieldComponent,
  FormHintComponent,
  PaginationComponent,
  SpinnerComponent,
  StatusBadgeComponent,
} from '../../../../../shared/ui';
import { BreadcrumbService, PageHeaderComponent } from '../../../../../shared/layout';

@Component({
  selector: 'app-platform-app-list',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    RouterLink,
    LucideDynamicIcon,
    AlertComponent,
    ButtonDirective,
    InputDirective,
    LabelDirective,
    TableComponent,
    TableHeaderComponent,
    TableBodyComponent,
    TableRowComponent,
    TableHeadComponent,
    TableCellComponent,
    BadgeDirective,
    DialogComponent,
    FormFieldComponent,
    FormHintComponent,
    PaginationComponent,
    SpinnerComponent,
    StatusBadgeComponent,
    LoadingStateComponent,
    EmptyStateComponent,
    ErrorStateComponent,
    PageHeaderComponent,
  ],
  templateUrl: './platform-app-list.component.html',
})
export class PlatformAppListComponent implements OnInit {
  protected readonly icons = { Plus, ChevronRight };
  private platformAppService = inject(PlatformAppService);
  private router = inject(Router);
  private fb = inject(FormBuilder);

  apps = signal<AppSummaryResponse[]>([]);
  totalElements = signal<number>(0);
  totalPages = signal<number>(0);
  page = signal<number>(0);
  pageSize = 20;

  loading = signal(true);
  listError = signal<string | null>(null);
  creating = signal(false);
  showModal = signal(false);
  modalError = signal<string | null>(null);
  isSlugManuallyEdited = false;

  createForm = this.fb.group({
    name: ['', [Validators.required, Validators.minLength(2), Validators.maxLength(100)]],
    slug: ['', [Validators.required, Validators.pattern(/^[a-z0-9][a-z0-9-]{1,61}[a-z0-9]$/)]],
  });

  constructor() {
    inject(BreadcrumbService).set([{ label: 'Applications' }]);
  }

  ngOnInit(): void {
    this.loadApps();
  }

  loadApps(): void {
    this.loading.set(true);
    this.listError.set(null);
    this.platformAppService.listApps({ page: this.page(), size: this.pageSize }).subscribe({
      next: (res) => {
        this.apps.set(res.content || []);
        this.totalElements.set(res.totalElements || 0);
        this.totalPages.set(res.totalPages || 0);
        this.loading.set(false);
      },
      error: (err) => {
        this.listError.set(problemMessage(err));
        this.loading.set(false);
      },
    });
  }

  goToPage(page: number): void {
    this.page.set(page);
    this.loadApps();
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
    if (this.createForm.invalid || this.creating()) {
      return;
    }

    this.creating.set(true);
    this.modalError.set(null);

    const val = this.createForm.value;
    this.platformAppService.createApp({ name: val.name!, slug: val.slug! }).subscribe({
      next: (app) => {
        this.creating.set(false);
        this.closeCreateModal();
        this.goToDetail(app.id!);
      },
      error: (err) => {
        this.creating.set(false);
        this.modalError.set(problemMessage(err, 'Failed to create application.'));
      },
    });
  }

  goToDetail(appId: string): void {
    this.router.navigate(['/admin/apps', appId]);
  }
}
