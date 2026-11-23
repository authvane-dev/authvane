import { ComponentFixture, TestBed } from '@angular/core/testing';
import { describe, it, expect, beforeEach } from 'vitest';
import { PaginationComponent } from './pagination.component';

describe('PaginationComponent', () => {
  let fixture: ComponentFixture<PaginationComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [PaginationComponent],
    }).compileComponents();

    fixture = TestBed.createComponent(PaginationComponent);
    fixture.componentRef.setInput('page', 0);
    fixture.componentRef.setInput('totalPages', 3);
  });

  it('1. should show "1 application" when totalElements is 1 and itemLabelSingular is application', () => {
    fixture.componentRef.setInput('totalElements', 1);
    fixture.componentRef.setInput('itemLabel', 'applications');
    fixture.componentRef.setInput('itemLabelSingular', 'application');
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('1 application');
  });

  it('2. should show "4 applications" when totalElements is 4 and itemLabel is applications', () => {
    fixture.componentRef.setInput('totalElements', 4);
    fixture.componentRef.setInput('itemLabel', 'applications');
    fixture.componentRef.setInput('itemLabelSingular', 'application');
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('4 applications');
  });

  it('3. should disable Previous page button on first page (page 0)', () => {
    fixture.componentRef.setInput('totalElements', 10);
    fixture.componentRef.setInput('page', 0);
    fixture.detectChanges();

    const prevButton = fixture.nativeElement.querySelector(
      'button[aria-label="Previous page"]',
    ) as HTMLButtonElement;
    expect(prevButton).toBeTruthy();
    expect(prevButton.disabled).toBe(true);
  });
});
