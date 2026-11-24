import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { environment } from '../../../environments/environment';

export interface AuthvanePrincipal {
  userId: string;
  tenantId: string;
  appSlug: string;
  email: string;
  roles: string[];
  permissions: string[];
}

export interface Invoice {
  id: string;
  tenantId: string;
  number: string;
  amount: number;
  approved: boolean;
  createdBy: string;
}

export interface CreateInvoiceRequest {
  number: string;
  amount: number;
}

export interface ReportSummary {
  count: number;
  totalAmount: number;
}

@Injectable({
  providedIn: 'root',
})
export class SampleServiceService {
  private http = inject(HttpClient);
  private readonly baseUrl = environment.sampleServiceBaseUrl;

  // GET /public/ping
  ping(): Observable<string> {
    return this.http.get(`${this.baseUrl}/public/ping`, { responseType: 'text' });
  }

  // GET /me
  getMe(): Observable<AuthvanePrincipal> {
    return this.http.get<AuthvanePrincipal>(`${this.baseUrl}/me`);
  }

  // GET /reports/summary
  getReportSummary(): Observable<ReportSummary> {
    return this.http.get<ReportSummary>(`${this.baseUrl}/reports/summary`);
  }

  // GET /invoices
  getInvoices(): Observable<Invoice[]> {
    return this.http.get<Invoice[]>(`${this.baseUrl}/invoices`);
  }

  // GET /invoices/:id
  getInvoice(id: string): Observable<Invoice> {
    return this.http.get<Invoice>(`${this.baseUrl}/invoices/${id}`);
  }

  // POST /invoices
  createInvoice(request: CreateInvoiceRequest): Observable<Invoice> {
    return this.http.post<Invoice>(`${this.baseUrl}/invoices`, request);
  }

  // POST /invoices/:id/approve
  approveInvoice(id: string): Observable<Invoice> {
    return this.http.post<Invoice>(`${this.baseUrl}/invoices/${id}/approve`, {});
  }

  // DELETE /invoices/:id
  deleteInvoice(id: string): Observable<void> {
    return this.http.delete<void>(`${this.baseUrl}/invoices/${id}`);
  }

  // GET /invoices/export
  exportInvoicesCsv(): Observable<string> {
    return this.http.get(`${this.baseUrl}/invoices/export`, { responseType: 'text' });
  }
}
