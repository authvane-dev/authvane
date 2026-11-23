import { ComponentFixture, TestBed } from '@angular/core/testing';
import { describe, it, expect, beforeEach } from 'vitest';
import { PageHeaderComponent } from './page-header.component';

describe('PageHeaderComponent', () => {
  let fixture: ComponentFixture<PageHeaderComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [PageHeaderComponent],
    }).compileComponents();

    fixture = TestBed.createComponent(PageHeaderComponent);
  });

  it('should render title inside h1 and description inside p', () => {
    fixture.componentRef.setInput('title', 'Applications');
    fixture.componentRef.setInput('description', 'Manage your registered applications');
    fixture.detectChanges();

    const h1 = fixture.nativeElement.querySelector('h1');
    const p = fixture.nativeElement.querySelector('p');

    expect(h1?.textContent?.trim()).toBe('Applications');
    expect(p?.textContent?.trim()).toBe('Manage your registered applications');
  });
});
