import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { NavigationEnd, Router, RouterLink, RouterLinkActive } from '@angular/router';
import { filter } from 'rxjs';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';

@Component({
  selector: 'app-navbar',
  standalone: true,
  imports: [RouterLink, RouterLinkActive],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './navbar.component.html',
  styleUrl: './navbar.component.css'
})
export class NavbarComponent {
  private readonly router = inject(Router);
  readonly menuOpen = signal(false);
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

  toggleMenu(): void {
    this.menuOpen.update(open => !open);
  }

  closeMenu(): void {
    this.menuOpen.set(false);
  }
}
