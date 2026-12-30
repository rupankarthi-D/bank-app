
/*
 * Phase 6 - AppShell Web Component
 */

const stylesheet = new CSSStyleSheet();

stylesheet.replaceSync(
    await (
        await fetch(new URL("./AppShell.css", import.meta.url))
    ).text()
);

const DEFAULT_NAV = [
    { route: "dashboard", label: "Dashboard", href: "dashboard.html" },
    { route: "account", label: "Accounts", href: "accounts.html" },
    { route: "transfer", label: "Transfer", href: "transfer.html" },
    { route: "reports", label: "Reports", href: "reports.html" }
];

function escapeHTML(value) {
    return String(value ?? "").replace(/[&<>"']/g, character => {
        const entities = {
            "&": "&amp;",
            "<": "&lt;",
            ">": "&gt;",
            '"': "&quot;",
            "'": "&#39;"
        };

        return entities[character];
    });
}

class AppShell extends HTMLElement {

    static observedAttributes = [
        "brand",
        "active-route",
        "user-role"
    ];

    #items = DEFAULT_NAV;

    constructor() {
        super();

        this.attachShadow({ mode: "open" });

        this.shadowRoot.adoptedStyleSheets = [stylesheet];

        // Bind the private method to a normal property.
        this._boundOnClick = this.#onClick.bind(this);
    }

    set navItems(value) {
        this.#items =
            Array.isArray(value) && value.length
                ? value
                : DEFAULT_NAV;

        this.#render();
    }

    get navItems() {
        return this.#items;
    }

    set activeRoute(value) {
        this.setAttribute("active-route", value);
    }

    get activeRoute() {
        return this.getAttribute("active-route") || "";
    }

    connectedCallback() {
        this.shadowRoot.addEventListener(
            "click",
            this._boundOnClick
        );

        this.#render();
    }

    disconnectedCallback() {
        this.shadowRoot.removeEventListener(
            "click",
            this._boundOnClick
        );
    }

    attributeChangedCallback() {
        if (this.isConnected) {
            this.#render();
        }
    }

    #onClick(event) {
        const element = event.target.closest(
            "[data-action], [data-route]"
        );

        if (!element) {
            return;
        }

        if (element.dataset.action === "toggle") {
            this.toggleAttribute("drawer-open");
            this.#render();
            return;
        }

        if (element.dataset.action === "logout") {
            event.preventDefault();

            this.removeAttribute("drawer-open");

            this.dispatchEvent(
                new CustomEvent("logout", {
                    bubbles: true,
                    composed: true
                })
            );

            return;
        }

        if (element.dataset.route) {
            event.preventDefault();

            this.removeAttribute("drawer-open");

            const href = element.getAttribute("href");

            const navigationEvent = new CustomEvent(
                "navigate",
                {
                    bubbles: true,
                    composed: true,
                    cancelable: true,
                    detail: {
                        route: element.dataset.route,
                        href: href
                    }
                }
            );

            if (this.dispatchEvent(navigationEvent)) {
                window.location.href = href;
            }
        }
    }

    #render() {
        const brand = escapeHTML(
            this.getAttribute("brand") || "SecureBank"
        );

        const active = this.activeRoute;

        const role = this.getAttribute("user-role") || "CUSTOMER";

        const items = this.#items.filter(item => {
            return !item.roles || item.roles.includes(role);
        });

        const createLink = item => {
            const route = escapeHTML(item.route);
            const label = escapeHTML(item.label);
            const href = escapeHTML(item.href);

            const activeAttribute =
                item.route === active
                    ? 'aria-current="page"'
                    : "";

            return `
                <a
                    class="nav-link"
                    href="${href}"
                    data-route="${route}"
                    ${activeAttribute}>
                    ${label}
                </a>
            `;
        };

        const navigationHTML =
            items.map(createLink).join("") +
            `
                <a
                    class="nav-link logout"
                    href="index.html"
                    data-action="logout">
                    Logout
                </a>
            `;

        this.shadowRoot.innerHTML = `
            <header class="header">
                <div class="bar">

                    <span class="brand">
                        <span class="brand-mark">S</span>
                        ${brand}
                    </span>

                    <nav class="nav" aria-label="Primary navigation">
                        ${navigationHTML}
                    </nav>

                    <button
                        class="toggle"
                        type="button"
                        data-action="toggle"
                        aria-expanded="${this.hasAttribute("drawer-open")}"
                        aria-controls="drawer"
                        aria-label="Toggle navigation">
                        ☰
                    </button>

                    <nav
                        class="drawer"
                        id="drawer"
                        aria-label="Mobile navigation">
                        ${navigationHTML}
                    </nav>

                </div>
            </header>

            <slot></slot>
        `;
    }
}

customElements.define("app-shell", AppShell);
