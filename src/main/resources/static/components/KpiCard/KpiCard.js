
/*
 * Phase 6 - KpiCard Component
 *
 * Displays a reusable banking statistic.
 *
 * Attributes:
 * label, value, delta, loading, currency
 *
 * JavaScript property:
 * card.data = { label, value, delta, loading }
 *
 * Events: None
 */

const STYLE = `
:host {
    display: block;
}

.card {
    position: relative;
    overflow: hidden;
    background: var(--color-surface);
    border: 1px solid var(--color-line);
    border-radius: var(--radius-lg);
    padding: 20px 22px;
    box-shadow: var(--shadow-md);
    transition: transform 0.2s ease, box-shadow 0.2s ease, border-color 0.2s ease;
}

.card::before {
    content: "";
    position: absolute;
    left: 0;
    right: 0;
    top: 0;
    height: 3px;
    background: linear-gradient(90deg, #2563eb 0%, #14b8a6 100%);
}

.card:hover {
    transform: translateY(-3px);
    box-shadow: var(--shadow-lg);
    border-color: #cbd5e1;
}

.label {
    color: var(--color-muted);
    font-size: 11.5px;
    font-weight: 700;
    text-transform: uppercase;
    letter-spacing: 0.06em;
}

.value {
    font-size: clamp(22px, 2.2vw, 27px);
    font-weight: 800;
    letter-spacing: -0.6px;
    color: var(--color-navy);
    margin-top: 8px;
    font-variant-numeric: tabular-nums;
    overflow-wrap: anywhere;
}

.delta {
    font-size: var(--text-xs);
    font-weight: 600;
    margin-top: 6px;
}

.delta.up { color: var(--color-success); }
.delta.down { color: var(--color-danger); }

.skeleton {
    height: 28px;
    width: 65%;
    border-radius: 8px;
    margin-top: 10px;
    background: var(--skeleton-bg);
    background-size: 400% 100%;
    animation: shimmer 1.2s infinite;
}

@keyframes shimmer {
    0% { background-position: 100% 0; }
    100% { background-position: -100% 0; }
}
`;

class KpiCard extends HTMLElement {

    static observedAttributes = [
        "label",
        "value",
        "delta",
        "loading",
        "currency"
    ];

    constructor() {
        super();
        this.attachShadow({ mode: "open" });
    }

    // Allows JavaScript to update the card using an object.
    set data({ label, value, delta, loading } = {}) {

        if (label !== undefined) {
            this.setAttribute("label", label);
        }

        if (value !== undefined) {
            this.setAttribute("value", value);
        }

        if (delta !== undefined) {
            this.setAttribute("delta", delta);
        }

        if (loading !== undefined) {
            this.toggleAttribute("loading", !!loading);
        }

        this.#render();
    }

    connectedCallback() {
        this.#render();
    }

    attributeChangedCallback() {
        if (this.isConnected) {
            this.#render();
        }
    }

    // Formats the displayed value.
    #fmt(value) {

        if (
            value === null ||
            value === undefined ||
            value === ""
        ) {
            return "—";
        }

        const number = Number(value);

        if (!Number.isFinite(number)) {
            return String(value);
        }

        if (!this.hasAttribute("currency")) {
            return number.toLocaleString("en-US");
        }

        const currency = this.getAttribute("currency") || "$";

        return currency + number.toLocaleString("en-US", {
            minimumFractionDigits: 2,
            maximumFractionDigits: 2
        });
    }

    // Prevents HTML from being interpreted as markup.
    #escapeHTML(value) {
        return String(value).replace(/[&<>"']/g, character => ({
            "&": "&amp;",
            "<": "&lt;",
            ">": "&gt;",
            '"': "&quot;",
            "'": "&#39;"
        })[character]);
    }

    // Creates the component's Shadow DOM content.
    #render() {

        const loading = this.hasAttribute("loading");

        const label = this.#escapeHTML(
            this.getAttribute("label") || ""
        );

        const delta = this.getAttribute("delta");

        const deltaHtml = delta
            ? `<div class="delta ${
                delta.startsWith("-") ? "down" : "up"
            }">${this.#escapeHTML(delta)}</div>`
            : "";

        this.shadowRoot.innerHTML = `
            <style>${STYLE}</style>

            <div class="card">

                <div class="label">
                    ${label}
                </div>

                ${
                    loading
                        ? `<div class="skeleton"
                               aria-busy="true"
                               aria-label="Loading">
                           </div>`
                        : `<div class="value">
                               ${this.#escapeHTML(
                                   this.#fmt(this.getAttribute("value"))
                               )}
                           </div>
                           ${deltaHtml}`
                }

            </div>
        `;
    }
}

customElements.define("kpi-card", KpiCard);
