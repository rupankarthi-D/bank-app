
/*
 * StatementLedger
 *
 * Props:
 *   transactions = [
 *     { id, type, amount, balanceAfter, description, createdAt }
 *   ]
 *
 * Attributes:
 *   currency="$"
 *   highlight-top="3"
 *
 * Features:
 *   1. All transactions
 *   2. Deposit filter
 *   3. Withdraw filter
 *   4. Transfer filter
 *   5. CSV export
 *   6. Highlight top transactions
 *
 * Events:
 *   export-csv { count }
 *   filter-change { filter, count }
 */

import {
    money,
    formatDate,
    isDebit
} from "../../js/ui.js";

import "../AccountBadge/AccountBadge.js";


const STYLE = `

:host {
    display: block;
}

* {
    box-sizing: border-box;
}

.toolbar {
    display: flex;
    justify-content: space-between;
    align-items: center;
    flex-wrap: wrap;
    gap: var(--space-3);
    margin-bottom: var(--space-3);
}

.filters {
    display: flex;
    flex-wrap: wrap;
    gap: 8px;
}

.filter {
    background: var(--color-surface);
    border: 1px solid #cbd5e1;
    border-radius: 999px;
    padding: 7px 15px;
    cursor: pointer;
    font: inherit;
    font-size: 13px;
    font-weight: 600;
    color: #475569;
    transition: all 0.18s ease;
}

.filter:hover {
    background: #eff6ff;
    border-color: #93c5fd;
    color: var(--color-primary);
}

.filter.active {
    background: linear-gradient(135deg, #0b1426 0%, #1e3a6d 100%);
    color: #ffffff;
    border-color: transparent;
    box-shadow: 0 4px 10px rgba(11, 20, 38, 0.18);
}

.export {
    background: var(--color-surface);
    border: 1px solid #cbd5e1;
    border-radius: 10px;
    padding: 8px 14px;
    cursor: pointer;
    font: inherit;
    font-size: 13px;
    font-weight: 700;
    color: var(--color-navy);
    transition: all 0.18s ease;
}

.export:hover {
    background: #eff6ff;
    border-color: #93c5fd;
    color: var(--color-primary);
}

.wrap {
    background: var(--color-surface);
    border: 1px solid var(--color-line);
    border-radius: var(--radius-lg);
    box-shadow: var(--shadow-md);
    overflow: hidden;
}

table {
    width: 100%;
    border-collapse: collapse;
    font-size: var(--text-base);
}

th,
td {
    text-align: left;
    padding: 14px 18px;
    border-bottom: 1px solid #f1f5f9;
}

thead th {
    background: #f8fafc;
    border-bottom: 1px solid var(--color-line);
    font-size: 11.5px;
    font-weight: 700;
    text-transform: uppercase;
    letter-spacing: 0.06em;
    color: var(--color-muted);
}

.right {
    text-align: right;
    font-variant-numeric: tabular-nums;
    font-weight: 700;
}

tbody tr:last-child td { border-bottom: none; }
tbody tr:hover { background: #f8fafc; }

tr.top {
    background: #fffbeb;
}

tr.top:hover {
    background: #fef3c7;
}

.empty {
    padding: var(--space-5);
    text-align: center;
    color: var(--color-muted);
}

@media (max-width: 640px) {

    .toolbar {
        align-items: flex-start;
        flex-direction: column;
    }

    .filters {
        width: 100%;
    }

    .filter {
        flex: 1;
    }

    thead {
        display: none;
    }

    tr {
        display: block;
        border: 1px solid var(--color-line);
        border-radius: var(--radius-lg);
        margin: var(--space-3);
    }

    td {
        display: flex;
        justify-content: space-between;
        gap: var(--space-3);
        border-bottom: 1px dashed var(--color-line);
    }

    td:last-child {
        border-bottom: 0;
    }

    td::before {
        content: attr(data-label);
        font-weight: 600;
        color: var(--color-muted);
        font-size: var(--text-xs);
        text-transform: uppercase;
    }
}

`;


class StatementLedger extends HTMLElement {

    static observedAttributes = [
        "highlight-top",
        "currency"
    ];

    #txs = [];

    #topIds = new Set();

    #activeFilter = "ALL";


    constructor() {

        super();

        this.attachShadow({ mode: "open" });
    }


    // Receives the complete transaction list.
    set transactions(value) {

        this.#txs = Array.isArray(value) ? value : [];

        this.#recomputeTop();

        this.#renderRows();
    }


    get transactions() {

        return this.#txs;
    }


    connectedCallback() {

        this.#render();

        this.#recomputeTop();

        this.#renderRows();
    }


    attributeChangedCallback() {

        if (this.isConnected) {

            this.#recomputeTop();

            this.#renderRows();
        }
    }


    #escapeHTML(value) {

        return String(value ?? "").replace(/[&<>"']/g, character => ({

            "&": "&amp;",
            "<": "&lt;",
            ">": "&gt;",
            '"': "&quot;",
            "'": "&#39;"

        })[character]);
    }


    // Returns a consistent transaction identifier.
    #getTransactionId(transaction) {

        return transaction.id ??
            transaction.transactionId ??
            transaction.transaction_id ??
            null;
    }


    // Identify the top transactions by amount.
    #recomputeTop() {

        const count = parseInt(
            this.getAttribute("highlight-top") || "0",
            10
        );

        this.#topIds = new Set(

            count > 0

                ? [...this.#txs]

                    .sort((a, b) =>
                        Number(b.amount) - Number(a.amount)
                    )

                    .slice(0, count)

                    .map(transaction =>
                        this.#getTransactionId(transaction)
                    )

                : []
        );
    }


    // Apply the currently selected filter.
    #getFilteredTransactions() {

        if (this.#activeFilter === "ALL") {
            return this.#txs;
        }

        return this.#txs.filter(transaction => {

            const type = String(
                transaction.type || ""
            ).toUpperCase();

            if (this.#activeFilter === "DEPOSIT") {
                return type === "DEPOSIT";
            }

            if (this.#activeFilter === "WITHDRAW") {
                return type === "WITHDRAW";
            }

            if (this.#activeFilter === "TRANSFER") {
                return type.startsWith("TRANSFER");
            }

            return true;
        });
    }


    // Handle filter button clicks.
    #handleFilter(filter) {

        this.#activeFilter = filter;

        // Update active button styling.
        this.shadowRoot
            .querySelectorAll("[data-filter]")
            .forEach(button => {

                button.classList.toggle(
                    "active",
                    button.dataset.filter === filter
                );

                button.setAttribute(
                    "aria-pressed",
                    String(button.dataset.filter === filter)
                );
            });

        // Refresh displayed rows.
        this.#renderRows();

        // Notify the parent page.
        this.dispatchEvent(
            new CustomEvent("filter-change", {

                bubbles: true,
                composed: true,

                detail: {
                    filter: this.#activeFilter,
                    count: this.#getFilteredTransactions().length
                }

            })
        );
    }


    // Export the complete statement, not just filtered rows.
    #export() {

        const currency =
            this.getAttribute("currency") || "$";

        const escapeCSV = value =>
            `"${String(value ?? "").replace(/"/g, '""')}"`;

        const header = [

            "Date",
            "Type",
            "Description",
            `Amount (${currency})`,
            "Balance after"

        ];

        const lines = [

            header.map(escapeCSV).join(","),

            ...this.#txs.map(transaction => {

                const amount = Number(transaction.amount || 0);

                const balance = Number(
                    transaction.balanceAfter || 0
                );

                return [

                    formatDate(transaction.createdAt),

                    transaction.type,

                    transaction.description || "",

                    (isDebit(transaction.type) ? "-" : "") +
                        amount.toFixed(2),

                    balance.toFixed(2)

                ].map(escapeCSV).join(",");
            })
        ];

        const blob = new Blob(

            [lines.join("\n")],

            { type: "text/csv;charset=utf-8" }
        );

        const url = URL.createObjectURL(blob);

        const link = document.createElement("a");

        link.href = url;

        link.download = "statement.csv";

        document.body.appendChild(link);

        link.click();

        link.remove();

        URL.revokeObjectURL(url);

        this.dispatchEvent(

            new CustomEvent("export-csv", {

                bubbles: true,
                composed: true,

                detail: {
                    count: this.#txs.length
                }

            })
        );
    }


    // Create the component structure.
    #render() {

        this.shadowRoot.innerHTML = `

            <style>${STYLE}</style>

            <div class="toolbar">

                <div class="filters" role="group"
                     aria-label="Filter transactions">

                    <button
                        type="button"
                        class="filter active"
                        data-filter="ALL"
                        aria-pressed="true">
                        All
                    </button>

                    <button
                        type="button"
                        class="filter"
                        data-filter="DEPOSIT"
                        aria-pressed="false">
                        Deposit
                    </button>

                    <button
                        type="button"
                        class="filter"
                        data-filter="WITHDRAW"
                        aria-pressed="false">
                        Withdraw
                    </button>

                    <button
                        type="button"
                        class="filter"
                        data-filter="TRANSFER"
                        aria-pressed="false">
                        Transfer
                    </button>

                </div>

                <button
                    class="export"
                    type="button"
                    data-action="export">

                    ⤓ Export CSV

                </button>

            </div>

            <div class="wrap">

                <table>

                    <thead>

                        <tr>

                            <th>Date</th>

                            <th>Type</th>

                            <th>Description</th>

                            <th class="right">Amount</th>

                            <th class="right">Balance after</th>

                        </tr>

                    </thead>

                    <tbody></tbody>

                </table>

            </div>

        `;


        // Register filter button events.
        this.shadowRoot
            .querySelectorAll("[data-filter]")
            .forEach(button => {

                button.addEventListener("click", () => {

                    this.#handleFilter(button.dataset.filter);

                });
            });


        // Register CSV export event.
        this.shadowRoot
            .querySelector("[data-action=export]")
            .addEventListener("click", () => this.#export());
    }


    // Render the filtered transaction rows.
    #renderRows() {

        const body = this.shadowRoot.querySelector("tbody");

        if (!body) return;

        const filteredTransactions =
            this.#getFilteredTransactions();


        body.innerHTML = filteredTransactions.length

            ? filteredTransactions.map(transaction => {

                const amount = Number(transaction.amount || 0);

                const balance = Number(
                    transaction.balanceAfter || 0
                );

                const debit = isDebit(transaction.type);

                const transactionId =
                    this.#getTransactionId(transaction);

                return `

                    <tr class="${

                        this.#topIds.has(transactionId)
                            ? "top"
                            : ""

                    }">

                        <td data-label="Date">

                            ${this.#escapeHTML(
                                formatDate(transaction.createdAt)
                            )}

                        </td>

                        <td data-label="Type">

                            <account-badge
                                tx-type="${this.#escapeHTML(transaction.type)}">
                            </account-badge>

                        </td>

                        <td data-label="Description">

                            ${this.#escapeHTML(transaction.description)}

                        </td>

                        <td data-label="Amount" class="right">

                            ${debit ? "−" : "+"}${this.#escapeHTML(
                                money(amount)
                            )}

                        </td>

                        <td data-label="Balance after" class="right">

                            ${this.#escapeHTML(money(balance))}

                        </td>

                    </tr>

                `;

            }).join("")

            : `

                <tr>

                    <td colspan="5" class="empty">

                        No transactions found for this filter.

                    </td>

                </tr>

            `;
    }

}


customElements.define(
    "statement-ledger",
    StatementLedger
);
