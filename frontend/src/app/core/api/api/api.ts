export * from './app-manager.service';
import { AppManagerService } from './app-manager.service';
export * from './auth.service';
import { AuthService } from './auth.service';
export * from './tenant-manager.service';
import { TenantManagerService } from './tenant-manager.service';
export const APIS = [AppManagerService, AuthService, TenantManagerService];
