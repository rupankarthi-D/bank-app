
/*
 * Phase 6 - AccountsTable Component
 *
 * Displays bank accounts in a searchable table.
 *
 * JavaScript property:
 * accounts = [
 *   {
 *     accountNumber,
 *     accountType,
 *     customerName,
 *     balance
 *   }
 * ]
 *
 * Attributes:
 * loading, error, no-create
 *
 * Events:
 * filter-change
 * open-create
 * select-statement
 *
 * Slot:
 * toolbar
 */

import "../AccountBadge/AccountBadge.js";
import { money } from "../../js/ui.js";

const sheet = new CSSStyleSheet();

sheet.replaceSync(
    await (
        await fetch(new URL("./AccountsTable.css", import.meta.url))
    ).text()
);

class AccountsTable extends HTMLElement {

    static observedAttributes = [
        "loading",
        "error",
        "no-create"
    ];

    #accounts = [];
    #search = "";
    #timer = null;

    constructor() {
        super();

        this.attachShadow({ mode: "open" });

        this.shadowRoot.adoptedStyleSheets = [sheet];

        this._boundOnClick = this.#onClick.bind(this);
        this._boundOnInput = this.#onInput.bind(this);
    }

    // Receives account data from the parent page.
    set accounts(value) {

        this.#accounts = Array.isArray(value)
            ? value
            : [];

        this.#renderRows();
    }

    get accounts() {
        return this.#accounts;
    }

    connectedCallback() {

        this.shadowRoot.addEventListener(
            "click",
            this._boundOnClick
        );

        this.shadowRoot.addEventListener(
            "input",
            this._boundOnInput
        );

        this.#render();
    }

    disconnectedCallback() {

        this.shadowRoot.removeEventListener(
            "click",
            this._boundOnClick
        );

        this.shadowRoot.removeEventListener(
            "input",
            this._boundOnInput
        );

        clearTimeout(this.#timer);
    }

    attributeChangedCallback() {

        if (this.isConnected) {
            this.#renderRows();
        }
    }

    // Handles account search.
    #onInput(event) {

        if (!event.target.matches(".search")) {
            return;
        }

        const searchValue = event.target.value;

        clearTimeout(this.#timer);

        this.#timer = setTimeout(() => {

            this.#search = searchValue
                .trim()
                .toLowerCase();

            this.dispatchEvent(
                new CustomEvent("filter-change", {
                    bubbles: true,
                    composed: true,
                    detail: {
                        search: this.#search
                    }
                })
            );

            this.#renderRows();

        }, 150);
    }

    // Handles button clicks.
    #onClick(event) {

        const button = event.target.closest("[data-action]");

        if (!button) {
            return;
        }

        if (button.dataset.action === "create") {

            this.dispatchEvent(
                new CustomEvent("open-create", {
                    bubbles: true,
                    composed: true
                })
            );
        }

        if (button.dataset.action === "statement") {

            this.dispatchEvent(
                new CustomEvent("select-statement", {
                    bubbles: true,
                    composed: true,
                    detail: {
                        accountNumber: button.dataset.account
                    }
                })
            );
        }
    }

    // Safely displays text inside HTML.
    #escapeHTML(value) {

        return String(value).replace(/[&<>"']/g, character => ({
            "&": "&amp;",
            "<": "&lt;",
            ">": "&gt;",
            '"': "&quot;",
            "'": "&#39;"
        })[character]);
    }

    // Creates account table rows.
    #renderRows() {

        const body = this.shadowRoot.querySelector("tbody");

        if (!body) {
            return;
        }

        if (this.hasAttribute("error")) {

            const message = this.#escapeHTML(
                this.getAttribute("error") ||
                "Failed to load accounts."
            );

            body.innerHTML = `
                <tr>
                    <td colspan="5"
                        class="error"
                        data-label="">
                        ${message}
                    </td>
                </tr>
            `;

            return;
        }

        if (this.hasAttribute("loading")) {

            body.innerHTML = Array.from(
                { length: 3 },
                () => `
                    <tr>
                        <td data-label="Account">
                            <div class="skeleton"></div>
                        </td>

                        <td data-label="Type">
                            <div class="skeleton"></div>
                        </td>

                        <td data-label="Owner">
                            <div class="skeleton"></div>
                        </td>

                        <td class="right" data-label="Balance">
                            <div class="skeleton"></div>
                        </td>

                        <td data-label=""></td>
                    </tr>
                `
            ).join("");

            return;
        }

        const rows = this.#accounts.filter(account => {

            const accountNumber = String(
                account.accountNumber || ""
            ).toLowerCase();

            const customerName = String(
                account.customerName || ""
            ).toLowerCase();

            const accountType = String(
                account.accountType || ""
            ).toLowerCase();

            return (
                !this.#search ||
                accountNumber.includes(this.#search) ||
                customerName.includes(this.#search) ||
                accountType.includes(this.#search)
            );
        });

        body.innerHTML = rows.length
            ? rows.map(account => {

                const accountNumber = this.#escapeHTML(
                    account.accountNumber || ""
                );

                const accountType = this.#escapeHTML(
                    account.accountType || ""
                );

                const customerName = this.#escapeHTML(
                    account.customerName || "—"
                );

                const balance = this.#escapeHTML(
                    money(account.balance)
                );

                return `
                    <tr>

                        <td data-label="Account">
                            ${accountNumber}
                        </td>

                        <td data-label="Type">
                            <account-badge
                                account-type="${accountType}">
                            </account-badge>
                        </td>

                        <td data-label="Owner">
                            ${customerName}
                        </td>

                        <td data-label="Balance" class="right">
                            ${balance}
                        </td>

                        <td data-label="" class="right">

                            <button
                                class="link"
                                data-action="statement"
                                data-account="${accountNumber}">
                                Statement →
                            </button>

                        </td>

                    </tr>
                `;

            }).join("")

            : `
                <tr>
                    <td colspan="5"
                        class="empty"
                        data-label="">
                        No matching accounts.
                    </td>
                </tr>
            `;
    }

    // Creates the component structure.
    #render() {

        const createButton = this.hasAttribute("no-create")
            ? ""
            : `
                <button
                    class="link"
                    data-action="create">
                    + New account
                </button>
            `;

        this.shadowRoot.innerHTML = `

            <div class="toolbar">

                <input
                    class="search"
                    type="search"
                    placeholder="Search accounts..."
                    aria-label="Search accounts"
                    value="${this.#escapeHTML(this.#search)}"
                >

                <slot name="toolbar"></slot>

                ${createButton}

            </div>

            <div class="wrap">

                <table class="table">

                    <thead>
                        <tr>
                            <th>Account</th>
                            <th>Type</th>
                            <th>Owner</th>
                            <th class="right">Balance</th>
                            <th></th>
                        </tr>
                    </thead>

                    <tbody></tbody>

                </table>

            </div>
        `;

        this.#renderRows();
    }
}

customElements.define("accounts-table", AccountsTable);
