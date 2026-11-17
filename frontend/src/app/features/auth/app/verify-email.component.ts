import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ActivatedRoute } from '@angular/router';
import { AppAuthService } from '../../../core/api/api/app-auth.service';

@Component({
  selector: 'app-property-verify-email',
  standalone: true,
  imports: [CommonModule],
  template: `
    <div class="w-full max-w-md mx-auto p-6 bg-card border rounded-lg shadow-sm text-center">
      <div class="mb-4">
        <h1 class="text-2xl font-bold tracking-tight text-foreground">{{ appSlug() }}</h1>
        <p class="text-sm text-muted-foreground mt-1">Email Verification</p>
      </div>

      <div *ngIf="verifying()" class="py-6 space-y-2">
        <div class="inline-block animate-spin rounded-full h-8 w-8 border-b-2 border-primary"></div>
        <p class="text-sm text-muted-foreground">Verifying your email address...</p>
      </div>

      <div *ngIf="success()" class="p-4 rounded-md bg-green-500/10 border border-green-500/20 text-green-700 dark:text-green-300">
        <h2 class="font-semibold text-sm">Email Verified Successfully!</h2>
        <p class="text-xs mt-1">Operation completed. You may now return to your application.</p>
      </div>

      <div *ngIf="errorMessage()" class="p-4 rounded-md bg-destructive/10 border border-destructive/20 text-destructive text-left">
        <h2 class="font-semibold text-sm">Verification Failed</h2>
        <p class="text-xs mt-1">{{ errorMessage() }}</p>
      </div>
    </div>
  `
})
export class AppVerifyEmailComponent implements OnInit {
  private route = inject(ActivatedRoute);
  private appAuthService = inject(AppAuthService);

  appSlug = signal<string>('Application');
  verifying = signal(true);
  success = signal(false);
  errorMessage = signal<string | null>(null);

  ngOnInit(): void {
    const slug = this.route.snapshot.paramMap.get('appSlug') ||
      this.route.parent?.snapshot.paramMap.get('appSlug') || '';
    this.appSlug.set(slug);

    const token = this.extractTokenFromFragment();

    if (!token) {
      this.verifying.set(false);
      this.errorMessage.set('No verification token provided in the URL fragment.');
      return;
    }

    if (typeof window !== 'undefined' && window.history) {
      window.history.replaceState(null, '', window.location.pathname + window.location.search);
    }

    this.verifying.set(true);
    this.appAuthService.appVerifyEmail(slug, { token }).subscribe({
      next: () => {
        this.verifying.set(false);
        this.success.set(true);
      },
      error: (err) => {
        this.verifying.set(false);
        this.errorMessage.set(err?.error?.detail || 'Verification failed. The token may be invalid or expired.');
      }
    });
  }

  private extractTokenFromFragment(): string | null {
    if (typeof window === 'undefined') {
      return null;
    }

    const hash = window.location.hash;
    if (!hash) {
      return null;
    }

    const match = hash.match(/[#&]token=([^&]+)/);
    return match ? decodeURIComponent(match[1]) : null;
  }
}
