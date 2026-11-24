import { TestBed } from '@angular/core/testing';
import { Title } from '@angular/platform-browser';
import { RouterStateSnapshot } from '@angular/router';
import { describe, it, expect, beforeEach } from 'vitest';
import { BrehonTitleStrategy } from './brehon-title.strategy';

describe('BrehonTitleStrategy', () => {
  let strategy: BrehonTitleStrategy;
  let titleService: Title;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [BrehonTitleStrategy, Title],
    });
    strategy = TestBed.inject(BrehonTitleStrategy);
    titleService = TestBed.inject(Title);
  });

  it('should set title to "Clients · Brehon Console" when page title is Clients', () => {
    vi.spyOn(strategy, 'buildTitle').mockReturnValue('Clients');
    strategy.updateTitle({} as RouterStateSnapshot);
    expect(titleService.getTitle()).toBe('Clients · Brehon Console');
  });

  it('should set title to "Brehon Console" when page title is empty', () => {
    vi.spyOn(strategy, 'buildTitle').mockReturnValue(undefined);
    strategy.updateTitle({} as RouterStateSnapshot);
    expect(titleService.getTitle()).toBe('Brehon Console');
  });
});
