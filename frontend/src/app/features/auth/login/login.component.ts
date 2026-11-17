import { Component, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { HttpClient } from '@angular/common/http';

@Component({
  selector: 'app-login',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './login.component.html',
  styleUrl: './login.component.css',
})
export class LoginComponent {
  private http = inject(HttpClient);
  private router = inject(Router);

  email = '';
  password = '';
  loading = signal(false);
  errorMessage = signal('');

  onSubmit(): void {
    if (!this.email || !this.password) return;
    this.loading.set(true);
    this.errorMessage.set('');

    this.http
      .post<any>('/api/v1/platform/auth/login', {
        email: this.email,
        password: this.password,
        clientId: 'uaa-console',
      })
      .subscribe({
        next: (response) => {
          this.loading.set(false);
          if (response.accessToken) {
            localStorage.setItem('uaa_access_token', response.accessToken);
          }
          if (response.refreshToken) {
            localStorage.setItem('uaa_refresh_token', response.refreshToken);
          }
          if (response.user) {
            localStorage.setItem('uaa_user', JSON.stringify(response.user));
          }
          this.router.navigate(['/admin']);
        },
        error: (err) => {
          this.loading.set(false);
          this.errorMessage.set(
            err.error?.message || 'Authentication failed. Please check your credentials.',
          );
        },
      });
  }
}
