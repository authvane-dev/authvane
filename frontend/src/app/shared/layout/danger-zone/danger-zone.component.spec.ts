import { ComponentFixture, TestBed } from '@angular/core/testing';
import { describe, it, expect, beforeEach } from 'vitest';
import { Component } from '@angular/core';
import { DangerZoneComponent, DangerZoneItemComponent } from './danger-zone.component';

@Component({
  standalone: true,
  imports: [DangerZoneComponent, DangerZoneItemComponent],
  template: `
    <app-danger-zone description="Irreversible actions">
      <app-danger-zone-item title="Delete application" description="Permanently delete this app">
        <button id="test-delete-btn">Delete</button>
      </app-danger-zone-item>
    </app-danger-zone>
  `,
})
class TestHostComponent {}

describe('DangerZoneComponent', () => {
  let fixture: ComponentFixture<TestHostComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [TestHostComponent],
    }).compileComponents();

    fixture = TestBed.createComponent(TestHostComponent);
    fixture.detectChanges();
  });

  it('should render danger zone item title, description and projected button', () => {
    const el = fixture.nativeElement;
    expect(el.textContent).toContain('Danger zone');
    expect(el.textContent).toContain('Irreversible actions');
    expect(el.textContent).toContain('Delete application');
    expect(el.textContent).toContain('Permanently delete this app');

    const button = el.querySelector('#test-delete-btn');
    expect(button).toBeTruthy();
    expect(button.textContent).toBe('Delete');
  });
});
