import { TestBed } from '@angular/core/testing';
import { Title } from '@angular/platform-browser';
import { RouterStateSnapshot } from '@angular/router';
import { describe, it, expect, beforeEach } from 'vitest';
import { UaaTitleStrategy } from './uaa-title.strategy';

describe('UaaTitleStrategy', () => {
  let strategy: UaaTitleStrategy;
  let titleService: Title;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [UaaTitleStrategy, Title],
    });
    strategy = TestBed.inject(UaaTitleStrategy);
    titleService = TestBed.inject(Title);
  });

  it('should set title to "Clients · UAA Console" when page title is Clients', () => {
    vi.spyOn(strategy, 'buildTitle').mockReturnValue('Clients');
    strategy.updateTitle({} as RouterStateSnapshot);
    expect(titleService.getTitle()).toBe('Clients · UAA Console');
  });

  it('should set title to "UAA Console" when page title is empty', () => {
    vi.spyOn(strategy, 'buildTitle').mockReturnValue(undefined);
    strategy.updateTitle({} as RouterStateSnapshot);
    expect(titleService.getTitle()).toBe('UAA Console');
  });
});
