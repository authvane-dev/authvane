import { TestBed } from '@angular/core/testing';
import { Title } from '@angular/platform-browser';
import { RouterStateSnapshot } from '@angular/router';
import { describe, it, expect, beforeEach } from 'vitest';
import { AuthvaneTitleStrategy } from './authvane-title.strategy';

describe('AuthvaneTitleStrategy', () => {
  let strategy: AuthvaneTitleStrategy;
  let titleService: Title;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [AuthvaneTitleStrategy, Title],
    });
    strategy = TestBed.inject(AuthvaneTitleStrategy);
    titleService = TestBed.inject(Title);
  });

  it('should set title to "Clients · Authvane Console" when page title is Clients', () => {
    vi.spyOn(strategy, 'buildTitle').mockReturnValue('Clients');
    strategy.updateTitle({} as RouterStateSnapshot);
    expect(titleService.getTitle()).toBe('Clients · Authvane Console');
  });

  it('should set title to "Authvane Console" when page title is empty', () => {
    vi.spyOn(strategy, 'buildTitle').mockReturnValue(undefined);
    strategy.updateTitle({} as RouterStateSnapshot);
    expect(titleService.getTitle()).toBe('Authvane Console');
  });
});
