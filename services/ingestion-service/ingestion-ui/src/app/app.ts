import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { filter } from 'rxjs';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NavbarComponent } from './components/navbar/navbar.component';

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [RouterOutlet, RouterLink, RouterLinkActive, NavbarComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './app.html',
  styleUrl: './app.css'
})
export class App {
  private readonly router = inject(Router);
  readonly currentLabel = signal('Tableau de bord');

  constructor() {
    this.updateLabel(this.router.url);
    this.router.events
      .pipe(
        filter((e): e is NavigationEnd => e instanceof NavigationEnd),
        takeUntilDestroyed()
      )
      .subscribe(e => this.updateLabel(e.urlAfterRedirects));
  }

  private updateLabel(url: string): void {
    if (url.includes('/resources')) {
      this.currentLabel.set('Ressources');
    } else if (url.includes('/history')) {
      this.currentLabel.set('Historique');
    } else {
      this.currentLabel.set('Tableau de bord');
    }
  }
}
