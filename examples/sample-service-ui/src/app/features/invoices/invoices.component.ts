import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import {
  SampleServiceService,
  Invoice,
} from '../../core/services/sample-service.service';
import {
  CardComponent,
  CardHeaderComponent,
  CardTitleComponent,
  CardDescriptionComponent,
  CardContentComponent,
  ButtonDirective,
  BadgeDirective,
  InputDirective,
  LabelDirective,
  FormFieldComponent,
  SpinnerComponent,
  AlertComponent,
  TableComponent,
  TableHeaderComponent,
  TableBodyComponent,
  TableRowComponent,
  TableCellComponent,
  TableHeadComponent,
} from '../../shared/ui';

@Component({
  selector: 'app-invoices',
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    CardComponent,
    CardHeaderComponent,
    CardTitleComponent,
    CardDescriptionComponent,
    CardContentComponent,
    ButtonDirective,
    BadgeDirective,
    InputDirective,
    LabelDirective,
    FormFieldComponent,
    SpinnerComponent,
    AlertComponent,
    TableComponent,
    TableHeaderComponent,
    TableBodyComponent,
    TableRowComponent,
    TableCellComponent,
    TableHeadComponent,
  ],
  template: `
    <div class="space-y-6">
      <div class="flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
        <div>
          <h1 class="text-2xl font-bold tracking-tight">Invoice Management</h1>
          <p class="text-sm text-muted-foreground">
            Tenant-scoped invoices backed by Authvane Spring Boot Sample Service.
          </p>
        </div>

        <div class="flex items-center gap-2">
          <button hlmBtn variant="outline" size="sm" (click)="exportCsv()" [disabled]="exporting()">
            @if (exporting()) {
              <app-spinner [size]="14" class="mr-2"></app-spinner>
            }
            Export CSV
          </button>
          <button hlmBtn variant="default" size="sm" (click)="showCreateModal.set(!showCreateModal())">
            {{ showCreateModal() ? 'Close Form' : '+ New Invoice' }}
          </button>
        </div>
      </div>

      <!-- Action Alerts -->
      @if (actionSuccess()) {
        <app-alert variant="default" [title]="'Success'">
          {{ actionSuccess() }}
        </app-alert>
      }

      @if (actionError()) {
        <app-alert variant="destructive" [title]="'Permission or Operation Error'">
          {{ actionError() }}
        </app-alert>
      }

      <!-- Create Invoice Form -->
      @if (showCreateModal()) {
        <app-card class="border-primary/50 shadow-sm">
          <app-card-header>
            <app-card-title>Create New Invoice</app-card-title>
            <app-card-description>
              Requires <code>invoice:create</code> permission. Invoices above 10,000 will additionally require <code>invoice:approve-large</code> to approve.
            </app-card-description>
          </app-card-header>

          <app-card-content>
            <form (ngSubmit)="onCreateInvoice()" class="space-y-4">
              <div class="grid grid-cols-1 sm:grid-cols-2 gap-4">
                <app-form-field>
                  <label hlmLabel for="invNumber">Invoice Number</label>
                  <input
                    hlmInput
                    id="invNumber"
                    name="invNumber"
                    type="text"
                    required
                    placeholder="INV-2026-001"
                    [(ngModel)]="newInvoiceNumber"
                    class="w-full"
                  />
                </app-form-field>

                <app-form-field>
                  <label hlmLabel for="invAmount">Amount (USD)</label>
                  <input
                    hlmInput
                    id="invAmount"
                    name="invAmount"
                    type="number"
                    step="0.01"
                    required
                    placeholder="1500.00"
                    [(ngModel)]="newInvoiceAmount"
                    class="w-full"
                  />
                </app-form-field>
              </div>

              <div class="flex justify-end gap-2">
                <button hlmBtn variant="outline" type="button" (click)="showCreateModal.set(false)">
                  Cancel
                </button>
                <button hlmBtn type="submit" [disabled]="creating() || !newInvoiceNumber || !newInvoiceAmount">
                  @if (creating()) {
                    <app-spinner [size]="14" class="mr-2"></app-spinner>
                    Saving...
                  } @else {
                    Submit Invoice
                  }
                </button>
              </div>
            </form>
          </app-card-content>
        </app-card>
      }

      <!-- Invoices List -->
      <app-card>
        <app-card-header class="flex flex-row items-center justify-between pb-2">
          <div>
            <app-card-title>Invoices ({{ invoices().length }})</app-card-title>
            <app-card-description>Scoped strictly to your current tenant.</app-card-description>
          </div>
          <button hlmBtn variant="ghost" size="sm" (click)="loadInvoices()" [disabled]="loading()">
            @if (loading()) {
              <app-spinner [size]="14"></app-spinner>
            } @else {
              Refresh
            }
          </button>
        </app-card-header>

        <app-card-content>
          @if (loading() && invoices().length === 0) {
            <div class="py-12 flex justify-center items-center">
              <app-spinner [size]="28"></app-spinner>
            </div>
          } @else if (invoices().length === 0) {
            <div class="text-center py-12 text-muted-foreground">
              <p class="text-sm">No invoices found for this tenant.</p>
              <button hlmBtn variant="outline" size="sm" class="mt-4" (click)="showCreateModal.set(true)">
                Create First Invoice
              </button>
            </div>
          } @else {
            <div class="overflow-x-auto border rounded">
              <table hlmTable class="w-full">
                <thead hlmTableHeader>
                  <tr hlmTableRow>
                    <th hlmTableHead>Number</th>
                    <th hlmTableHead>Amount</th>
                    <th hlmTableHead>Status</th>
                    <th hlmTableHead>Invoice ID</th>
                    <th hlmTableHead class="text-right">Actions</th>
                  </tr>
                </thead>
                <tbody hlmTableBody>
                  @for (inv of invoices(); track inv.id) {
                    <tr hlmTableRow>
                      <td hlmTableCell class="font-mono font-medium">{{ inv.number }}</td>
                      <td hlmTableCell class="font-mono">
                        {{ inv.amount | currency:'USD':'symbol':'1.2-2' }}
                        @if (inv.amount > 10000) {
                          <span hlmBadge variant="outline" class="ml-1 text-[10px] text-amber-500 border-amber-500">
                            >10k
                          </span>
                        }
                      </td>
                      <td hlmTableCell>
                        @if (inv.approved) {
                          <span hlmBadge variant="secondary" class="bg-emerald-500/10 text-emerald-600 dark:text-emerald-400 border-emerald-500/20 font-mono text-xs">
                            Approved
                          </span>
                        } @else {
                          <span hlmBadge variant="outline" class="text-muted-foreground font-mono text-xs">
                            Pending
                          </span>
                        }
                      </td>
                      <td hlmTableCell class="font-mono text-xs text-muted-foreground truncate max-w-[120px]" [title]="inv.id">
                        {{ inv.id }}
                      </td>
                      <td hlmTableCell class="text-right space-x-1">
                        @if (!inv.approved) {
                          <button
                            hlmBtn
                            variant="outline"
                            size="sm"
                            (click)="onApprove(inv.id)"
                            [disabled]="processingId() === inv.id"
                          >
                            Approve
                          </button>
                        }
                        <button
                          hlmBtn
                          variant="destructive"
                          size="sm"
                          (click)="onDelete(inv.id)"
                          [disabled]="processingId() === inv.id"
                        >
                          Delete
                        </button>
                      </td>
                    </tr>
                  }
                </tbody>
              </table>
            </div>
          }
        </app-card-content>
      </app-card>
    </div>
  `,
})
export class InvoicesComponent implements OnInit {
  private sampleService = inject(SampleServiceService);

  invoices = signal<Invoice[]>([]);
  loading = signal(false);
  exporting = signal(false);
  creating = signal(false);
  processingId = signal<string | null>(null);

  showCreateModal = signal(false);
  newInvoiceNumber = '';
  newInvoiceAmount: number | null = null;

  actionSuccess = signal<string | null>(null);
  actionError = signal<string | null>(null);

  ngOnInit(): void {
    this.loadInvoices();
  }

  loadInvoices(): void {
    this.loading.set(true);
    this.sampleService.getInvoices().subscribe({
      next: (list) => {
        this.invoices.set(list);
        this.loading.set(false);
      },
      error: (err) => {
        this.loading.set(false);
        this.showError(err, 'Failed to fetch invoices');
      },
    });
  }

  onCreateInvoice(): void {
    if (!this.newInvoiceNumber || !this.newInvoiceAmount) return;

    this.creating.set(true);
    this.clearAlerts();

    this.sampleService
      .createInvoice({
        number: this.newInvoiceNumber,
        amount: Number(this.newInvoiceAmount),
      })
      .subscribe({
        next: (created) => {
          this.creating.set(false);
          this.showCreateModal.set(false);
          this.newInvoiceNumber = '';
          this.newInvoiceAmount = null;
          this.actionSuccess.set(`Invoice ${created.number} created successfully.`);
          this.loadInvoices();
        },
        error: (err) => {
          this.creating.set(false);
          this.showError(err, 'Could not create invoice');
        },
      });
  }

  onApprove(id: string): void {
    this.processingId.set(id);
    this.clearAlerts();

    this.sampleService.approveInvoice(id).subscribe({
      next: (approved) => {
        this.processingId.set(null);
        this.actionSuccess.set(`Invoice ${approved.number} approved.`);
        this.loadInvoices();
      },
      error: (err) => {
        this.processingId.set(null);
        this.showError(err, 'Approval failed (Check if you have invoice:approve or invoice:approve-large permission)');
      },
    });
  }

  onDelete(id: string): void {
    if (!confirm('Are you sure you want to delete this invoice?')) return;

    this.processingId.set(id);
    this.clearAlerts();

    this.sampleService.deleteInvoice(id).subscribe({
      next: () => {
        this.processingId.set(null);
        this.actionSuccess.set('Invoice deleted successfully.');
        this.loadInvoices();
      },
      error: (err) => {
        this.processingId.set(null);
        this.showError(err, 'Delete failed (Requires invoice:delete permission)');
      },
    });
  }

  exportCsv(): void {
    this.exporting.set(true);
    this.clearAlerts();

    this.sampleService.exportInvoicesCsv().subscribe({
      next: (csvData) => {
        this.exporting.set(false);
        const blob = new Blob([csvData], { type: 'text/csv;charset=utf-8;' });
        const url = URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        a.download = `invoices-${new Date().toISOString().slice(0, 10)}.csv`;
        a.click();
        URL.revokeObjectURL(url);
      },
      error: (err) => {
        this.exporting.set(false);
        this.showError(err, 'Export CSV failed (Requires invoice:export permission)');
      },
    });
  }

  private clearAlerts(): void {
    this.actionSuccess.set(null);
    this.actionError.set(null);
  }

  private showError(err: any, fallback: string): void {
    const detail = err.error?.message || err.message || fallback;
    this.actionError.set(`${fallback}: ${detail}`);
  }
}
