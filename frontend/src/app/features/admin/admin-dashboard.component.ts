import { Component, inject, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { Router } from '@angular/router';
import { HttpClient } from '@angular/common/http';

export interface AppDto {
  id: string;
  name: string;
  slug: string;
  status: string;
  description?: string;
}

@Component({
  selector: 'app-admin-dashboard',
  standalone: true,
  imports: [CommonModule],
  template: `
    <div class="min-h-screen bg-slate-100 dark:bg-slate-900 text-slate-900 dark:text-slate-100">
      <header class="bg-white dark:bg-slate-800 shadow-sm border-b border-slate-200 dark:border-slate-700 px-6 py-4 flex justify-between items-center">
        <div>
          <h1 class="text-xl font-bold">UAA Admin Console</h1>
          <p class="text-xs text-slate-500">App Manager & Tenant Manager Portal</p>
        </div>
        <button
          (click)="logout()"
          class="px-3 py-1.5 text-sm bg-red-600 hover:bg-red-700 text-white rounded-md transition"
        >
          Sign Out
        </button>
      </header>

      <main class="max-w-7xl mx-auto py-8 px-4 sm:px-6 lg:px-8">
        <div class="mb-6 flex justify-between items-center">
          <h2 class="text-lg font-semibold">Registered Applications</h2>
          <span class="text-sm text-slate-500">{{ apps().length }} Apps found</span>
        </div>

        @if (loading()) {
          <div class="text-center py-12">Loading applications...</div>
        } @else {
          <div class="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-6">
            @for (app of apps(); track app.id) {
              <div class="bg-white dark:bg-slate-800 p-6 rounded-lg shadow-sm border border-slate-200 dark:border-slate-700">
                <div class="flex justify-between items-start mb-2">
                  <h3 class="font-bold text-base">{{ app.name }}</h3>
                  <span class="px-2 py-0.5 text-xs rounded-full bg-green-100 text-green-800 dark:bg-green-900/30 dark:text-green-400">
                    {{ app.status }}
                  </span>
                </div>
                <p class="text-xs text-slate-500 mb-2 font-mono">slug: {{ app.slug }}</p>
                <p class="text-sm text-slate-600 dark:text-slate-400 line-clamp-2">{{ app.description || 'No description provided' }}</p>
              </div>
            } @empty {
              <div class="col-span-full bg-white dark:bg-slate-800 p-12 text-center rounded-lg border border-dashed border-slate-300 dark:border-slate-700">
                <p class="text-slate-500">No applications registered yet.</p>
              </div>
            }
          </div>
        }
      </main>
    </div>
  `
})
export class AdminDashboardComponent implements OnInit {
  private http = inject(HttpClient);
  private router = inject(Router);

  apps = signal<AppDto[]>([]);
  loading = signal(true);

  ngOnInit(): void {
    this.http.get<AppDto[]>('/api/v1/platform/apps').subscribe({
      next: (data) => {
        this.apps.set(data);
        this.loading.set(false);
      },
      error: () => {
        this.loading.set(false);
      }
    });
  }

  logout(): void {
    localStorage.removeItem('uaa_access_token');
    localStorage.removeItem('uaa_refresh_token');
    localStorage.removeItem('uaa_user');
    this.router.navigate(['/auth/login']);
  }
}
