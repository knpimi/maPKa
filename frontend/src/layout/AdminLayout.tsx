import type { ReactNode } from "react";
import "./AdminLayout.css";

export interface AdminNavItem {
  label: string;
  to: string;
  badge?: string | number;
}

const ADMIN_NAV_ITEMS: readonly AdminNavItem[] = [
  { label: "Mapa kampusu", to: "/" },
  { label: "Budynki i plany", to: "/buildings" },
  { label: "Beacony iNode", to: "/beacons" },
  { label: "Sale i harmonogramy", to: "/rooms" },
  { label: "Graf nawigacji", to: "/graph" },
] as const;

export interface AdminLayoutProps {
  navItems?: readonly AdminNavItem[];
  currentPath?: string;
  searchSlot?: ReactNode;
  statusSlot?: ReactNode;
  themeToggleSlot?: ReactNode;
  profileSlot?: ReactNode;
  renderLink?: (item: AdminNavItem, isActive: boolean) => ReactNode;
  children?: ReactNode;
}

export function AdminLayout({
  navItems = ADMIN_NAV_ITEMS,
  currentPath,
  searchSlot,
  statusSlot,
  themeToggleSlot,
  profileSlot,
  renderLink,
  children,
}: AdminLayoutProps) {
  return (
    <div className="admin-layout">
      <a className="admin-skip-link" href="#admin-main-content">
        Przejdź do treści
      </a>

      <header className="admin-header">
        <div className="admin-header__left">
          <div className="admin-brand">
            <span className="admin-brand__name">maPKa</span>
            <span className="admin-brand__badge">PK ADMIN</span>
          </div>

          <nav className="admin-nav" aria-label="Nawigacja administratora">
            <ul className="admin-nav__list">
              {navItems.map((item) => {
                const active = item.to === currentPath;
                return (
                  <li key={item.to} className="admin-nav__item">
                    {renderLink ? (
                      renderLink(item, active)
                    ) : (
                      <a
                        className={
                          active
                            ? "admin-nav__link admin-nav__link--active"
                            : "admin-nav__link"
                        }
                        href={item.to}
                        aria-current={active ? "page" : undefined}
                      >
                        <span>{item.label}</span>
                        {item.badge !== undefined && (
                          <span className="admin-nav__badge">{item.badge}</span>
                        )}
                      </a>
                    )}
                  </li>
                );
              })}
            </ul>
          </nav>
        </div>

        <div className="admin-header__right">
          {searchSlot && (
            <div className="admin-header__slot admin-header__slot--search">
              {searchSlot}
            </div>
          )}
          {statusSlot && (
            <div className="admin-header__slot admin-header__slot--status">
              {statusSlot}
            </div>
          )}
          {themeToggleSlot && (
            <div className="admin-header__slot">{themeToggleSlot}</div>
          )}
          {profileSlot && (
            <div className="admin-header__slot admin-header__slot--profile">
              {profileSlot}
            </div>
          )}
        </div>
      </header>

      <main id="admin-main-content" className="admin-main" tabIndex={-1}>
        {children}
      </main>
    </div>
  );
}
