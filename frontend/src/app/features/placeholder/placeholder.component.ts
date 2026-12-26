import { Component, inject } from '@angular/core';
import { ActivatedRoute } from '@angular/router';

/** Stands in for sections that are not built yet. The title comes from the route data. */
@Component({
  selector: 'app-placeholder',
  standalone: true,
  template: `
    <h2>{{ title }}</h2>
    <p>This section is not built yet.</p>
  `,
})
export class PlaceholderComponent {
  readonly title = inject(ActivatedRoute).snapshot.data['title'] as string;
}
