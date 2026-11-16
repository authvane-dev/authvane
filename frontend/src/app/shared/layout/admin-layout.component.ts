import { Component } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterOutlet, RouterLink, RouterLinkActive } from '@angular/router';

@Component({
  selector: 'app-admin-layout',
  standalone: true,
  imports: [CommonModule, RouterOutlet, RouterLink, RouterLinkActive],
  template: `
    <div class="min-h-screen flex bg-background">
      <!-- Sidebar -->
      <aside class="w-64 border-r bg-card flex flex-col shrink-0">
        <div class="h-16 flex items-center px-6 border-b font-semibold text-lg tracking-tight">
          UAA Console
        </div>
        <nav class="flex-1 p-4 space-y-1">
          <a
            routerLink="/platform"
            routerLinkActive="bg-accent text-accent-foreground font-medium"
            class="flex items-center px-3 py-2 rounded-md text-sm text-muted-foreground hover:bg-accent hover:text-accent-foreground transition-colors"
          >
            Platform
          </a>
          <a
            routerLink="/admin"
            routerLinkActive="bg-accent text-accent-foreground font-medium"
            class="flex items-center px-3 py-2 rounded-md text-sm text-muted-foreground hover:bg-accent hover:text-accent-foreground transition-colors"
          >
            Admin
          </a>
        </nav>
      </aside>

      <!-- Main content area -->
      <div class="flex-1 flex flex-col min-w-0">
        <header class="h-16 border-b bg-card flex items-center justify-between px-6">
          <div class="text-sm text-muted-foreground">Management Console</div>
        </header>
        <main class="flex-1 p-6 overflow-auto">
          <router-outlet></router-outlet>
        </main>
      </div>
    </div>
  `
})
export class AdminLayoutComponent {}
