
/* 
 * ReportToolbar Component
 *
 * Provides report filters:
 * 1. High-value transaction threshold
 * 2. Top transactions count
 *
 * Event:
 * change
 * Event detail: { threshold, topN }
 *
 * Supports additional buttons through the "actions" slot.
 */

const STYLE = `
:host {
    display: block;
}

* {
    box-sizing: border-box;
}

.row {
    display: flex;
    flex-wrap: wrap;
    gap: 16px;
    align-items: end;
    background: var(--color-surface);
    border: 1px solid var(--color-line);
    border-radius: var(--radius-lg);
    padding: 18px 22px;
    box-shadow: var(--shadow-sm);
}

.field {
    display: flex;
    flex-direction: column;
    gap: 6px;
    min-width: 180px;
}

label {
    font-size: 11.5px;
    font-weight: 700;
    color: var(--color-muted);
    text-transform: uppercase;
    letter-spacing: 0.05em;
}

input,
select {
    padding: 10px 12px;
    min-height: 42px;
    border: 1px solid #cbd5e1;
    border-radius: 10px;
    background: #f8fafc;
    color: var(--color-ink);
    font: inherit;
    font-size: var(--text-base);
    outline: none;
    transition: all 0.2s ease;
}

input:focus,
select:focus {
    border-color: var(--color-primary);
    background: #ffffff;
    box-shadow: 0 0 0 4px rgba(37, 99, 235, 0.12);
}
`;

class ReportToolbar extends HTMLElement {

    static observedAttributes = ["threshold", "top-n"];

    constructor() {
        super();

        this.attachShadow({ mode: "open" });
    }

    connectedCallback() {
        this.#render();
    }

    #emit() {
        const root = this.shadowRoot;

        this.dispatchEvent(
            new CustomEvent("change", {
                bubbles: true,
                composed: true,

                detail: {
                    threshold:
                        parseFloat(
                            root.querySelector("#threshold").value
                        ) || 0,

                    topN:
                        parseInt(
                            root.querySelector("#topn").value,
                            10
                        ) || 3
                }
            })
        );
    }

    #render() {
        const th = this.getAttribute("threshold") || "5000";
        const n = this.getAttribute("top-n") || "3";

        this.shadowRoot.innerHTML = `
            <style>${STYLE}</style>

            <div class="row">

                <div class="field">
                    <label for="threshold">
                        High-value threshold
                    </label>

                    <input
                        id="threshold"
                        type="number"
                        min="0"
                        step="100"
                        value="${th}"
                    >
                </div>

                <div class="field">
                    <label for="topn">
                        Top transactions
                    </label>

                    <select id="topn">
                        ${[3, 5, 10].map(v =>
                            `<option
                                value="${v}"
                                ${String(v) === n ? "selected" : ""}
                            >
                                Top ${v}
                            </option>`
                        ).join("")}
                    </select>
                </div>

                <slot name="actions"></slot>

            </div>
        `;

        this.shadowRoot
            .querySelector("#threshold")
            .addEventListener("change", () => this.#emit());

        this.shadowRoot
            .querySelector("#topn")
            .addEventListener("change", () => this.#emit());
    }
}

customElements.define("report-toolbar", ReportToolbar);
