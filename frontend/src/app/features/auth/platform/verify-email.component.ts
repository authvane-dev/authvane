import { Component, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../../core/auth/auth.service';

@Component({
  selector: 'app-platform-verify-email',
  standalone: true,
  imports: [CommonModule, RouterLink],
  template: `
    <div class="w-full max-w-md mx-auto p-6 bg-card border rounded-lg shadow-sm text-center">
      <div class="mb-4">
        <h1 class="text-2xl font-bold tracking-tight text-foreground">Email Verification</h1>
      </div>

      <div *ngIf="verifying()" class="py-6 space-y-2">
        <div class="inline-block animate-spin rounded-full h-8 w-8 border-b-2 border-primary"></div>
        <p class="text-sm text-muted-foreground">Verifying your email address...</p>
      </div>

      <div *ngIf="success()" class="p-4 rounded-md bg-green-500/10 border border-green-500/20 text-green-700 dark:text-green-300">
        <h2 class="font-semibold text-sm">Account Verified Successfully!</h2>
        <p class="text-xs mt-1">Your email address has been verified. You can now log in to the management console.</p>
        <div class="mt-4">
          <a routerLink="/platform/login" class="inline-block px-4 py-2 bg-primary text-primary-foreground text-xs font-semibold rounded-md hover:bg-primary/90 transition-colors">
            Sign In to Console
          </a>
        </div>
      </div>

      <div *ngIf="errorMessage()" class="p-4 rounded-md bg-destructive/10 border border-destructive/20 text-destructive text-left">
        <h2 class="font-semibold text-sm">Verification Failed</h2>
        <p class="text-xs mt-1">{{ errorMessage() }}</p>
        <div class="mt-4 text-center">
          <a routerLink="/platform/login" class="text-xs font-semibold text-primary underline underline-offset-4">
            Back to Sign In
          </a>
        </div>
      </div>
    </div>
  `
})
export class PlatformVerifyEmailComponent implements OnInit {
  private authService = inject(AuthService);
  private router = inject(Router);

  verifying = signal(true);
  success = signal(false);
  errorMessage = signal<string | null>(null);

  ngOnInit(): void {
    const token = this.extractTokenFromFragment();

    if (!token) {
      this.verifying.set(false);
      this.errorMessage.set('No verification token provided in the URL fragment.');
      return;
    }

    // Clear fragment immediately from browser history so token is not exposed in logs or back navigation
    if (typeof window !== 'undefined' && window.history) {
      window.history.replaceState(null, '', window.location.pathname + window.location.search);
    }

    this.authService.verifyEmail(token).subscribe({
      next: () => {
        this.verifying.set(false);
        this.success.set(true);
      },
      error: (err) => {
        this.verifying.set(false);
        this.errorMessage.set(err?.error?.detail || err?.message || 'Verification link is invalid or has expired.');
      }
    });
  }

  private extractTokenFromFragment(): string | null {
    if (typeof window === 'undefined') {
      return null;
    }

    const hash = window.location.hash; // e.g. "#token=abc123xyz"
    if (!hash) {
      return null;
    }

    const match = hash.match(/[#&]token=([^&]+)/);
    return match ? decodeURIComponent(match[1]) : null;
  }
}
