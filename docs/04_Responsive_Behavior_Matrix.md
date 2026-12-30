# Responsive Behavior Matrix

This matrix summarizes the target layout behavior for the SecureBank web interface (`src/main/resources/static/`) across desktop, tablet, and mobile viewports.

| Page / Component | Desktop (`≥ 1024px`) | Tablet (`768px – 1023px`) | Mobile (`< 768px`) |
|---|---|---|---|
| **Login (`index.html`)** | Two-column hero card + sign-in/register form side by side | Stacked or narrowed two-column layout with balanced padding | Single-column layout; form takes full width, hero stacks above or compacts |
| **AppShell Navigation** | Persistent sidebar/top navigation with role-gated links | Compact navigation bar preserving role-gated links | Collapsible/stacked nav with touch-friendly hit targets |
| **KPI Cards (`KpiCard`)** | Multi-column horizontal grid (3–4 cards per row) | 2 cards per row | 1 card per row, full width |
| **Accounts Table (`AccountsTable`)** | Full column table with inline actions (`Statement`, etc.) | Horizontal scroll or condensed column spacing | Scrollable container so text never clips or overflows viewport |
| **Statement Ledger (`StatementLedger`)** | Full transaction table (type, amount, balance after, timestamp) | Reduced padding with horizontal scroll fallback | Scrollable ledger card without page-level horizontal overflow |
| **Transfer Form (`TransferFormCard`)** | Centered/grid form card with clear field alignment | Full-width card inside content area | Stacked single-column inputs and full-width submit button |
| **Reports (`reports.html`)** | Toolbar + multi-column report tables/summaries | Wrapped toolbar + stacked summary cards | Vertical stacked controls and horizontally scrollable data tables |

## Verification Notes
- Check each page at `1440×900`, `1024×768`, `768×1024`, and `390×844` in browser DevTools device mode.
- Confirm zero horizontal page overflow (`document.documentElement.scrollWidth <= window.innerWidth`).
- Confirm all buttons/links remain accessible and readable on touch viewports.
