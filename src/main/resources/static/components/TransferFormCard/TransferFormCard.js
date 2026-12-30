
/*
 * TransferFormCard
 *
 * Properties:
 *   accounts = [{ accountNumber, accountType, balance, overdraftLimit }]
 *
 * Events:
 *   transfer-success
 *   transfer-error
 *
 * Supports:
 *   Source account selection
 *   Destination account number input
 *   Transfer amount
 *   Optional description
 *   Live transfer summary
 *   Field validation
 *   Duplicate-submission prevention
 *   Idempotency key
 */

import api from "../../api/bankApi.js";

import {
    newIdempotencyKey,
    validateField,
    messageFor
} from "../../js/forms.js";

import { money } from "../../js/ui.js";

const STYLE = `
:host {
    display: block;
}

* {
    box-sizing: border-box;
}

.form {
    display: flex;
    flex-direction: column;
    gap: var(--space-4);
}

.field {
    display: flex;
    flex-direction: column;
    gap: 6px;
}

label {
    font-size: var(--text-sm);
    font-weight: 600;
}

select,
input {
    padding: 11px 14px;
    min-height: 46px;
    border: 1px solid #cbd5e1;
    border-radius: 10px;
    font: inherit;
    font-size: var(--text-base);
    background: #f8fafc;
    color: inherit;
    width: 100%;
    outline: none;
    transition: all 0.2s ease;
}

select:focus,
input:focus {
    border-color: var(--color-primary);
    background: #ffffff;
    box-shadow: 0 0 0 4px rgba(37, 99, 235, 0.12);
}

[aria-invalid="true"] {
    border-color: var(--color-danger);
}

.hint {
    font-size: var(--text-xs);
    color: var(--color-muted);
}

.err {
    color: var(--color-danger);
    font-size: var(--text-xs);
}

.banner {
    padding: var(--space-3) var(--space-4);
    border-radius: var(--radius-md);
    font-size: var(--text-base);
    font-weight: 500;
}

.banner.success {
    background: var(--color-success-bg);
    color: var(--color-success);
}

.banner.error {
    background: var(--color-danger-bg);
    color: var(--color-danger);
}

.summary-card {
    padding: 18px 20px;
    border: 1px solid var(--color-line);
    border-radius: 14px;
    background: linear-gradient(180deg, #f8fafc 0%, #ffffff 100%);
}

.summary-card h3 {
    margin: 0 0 12px;
    font-size: 13px;
    text-transform: uppercase;
    letter-spacing: 0.06em;
    color: var(--color-muted);
}

.summary-card p {
    display: flex;
    justify-content: space-between;
    gap: var(--space-3);
    margin: 0;
    padding: 9px 0;
    border-bottom: 1px dashed var(--color-line);
    font-size: var(--text-sm);
    color: var(--color-muted);
}

.summary-card p:last-child {
    border-bottom: none;
    padding-bottom: 0;
}

.summary-card strong {
    overflow-wrap: anywhere;
    text-align: right;
    color: var(--color-navy);
    font-weight: 700;
    font-variant-numeric: tabular-nums;
}

.btn {
    min-height: 46px;
    padding: 12px 18px;
    border: 0;
    border-radius: 10px;
    background: linear-gradient(135deg, #2563eb 0%, #0d9488 100%);
    color: #fff;
    font-weight: 700;
    cursor: pointer;
    font-size: var(--text-base);
    box-shadow: 0 8px 18px rgba(37, 99, 235, 0.25);
    transition: all 0.2s ease;
}

.btn:hover:not(:disabled) {
    transform: translateY(-1px);
    filter: brightness(1.06);
    box-shadow: 0 12px 24px rgba(37, 99, 235, 0.32);
}

.btn:disabled {
    opacity: .65;
    cursor: progress;
}
`;

class TransferFormCard extends HTMLElement {
    #accounts = [];
    #idemKey = newIdempotencyKey();
    #busy = false;

    constructor() {
        super();
        this.attachShadow({ mode: "open" });
    }

    set accounts(value) {
        this.#accounts = Array.isArray(value) ? value : [];
        this.#renderOptions();
    }

    get accounts() {
        return this.#accounts;
    }

    connectedCallback() {
        this.shadowRoot.innerHTML = `
            <style>${STYLE}</style>

            <form class="form" novalidate>
                <div
                    class="banner"
                    role="status"
                    aria-live="polite"
                    hidden>
                </div>

                <div class="field">
                    <label for="from">From Account</label>
                    <select id="from" name="fromAccount" required>
                        <option value="">Select source account</option>
                    </select>
                </div>

                <div class="field">
                    <label for="to">To Account</label>
                    <input
                        id="to"
                        name="toAccount"
                        type="text"
                        placeholder="Enter destination account (e.g., ACC1002)"
                        pattern="ACC[0-9]{4,}"
                        title="Enter a valid account number, such as ACC1002"
                        autocomplete="off"
                        required>
                </div>

                <div class="field">
                    <label for="amount">Amount ($)</label>
                    <input
                        id="amount"
                        name="amount"
                        type="number"
                        min="0.01"
                        step="0.01"
                        placeholder="0.00"
                        required>

                    <span class="hint">
                        Savings accounts must keep a balance of at least $1,000.00.
                    </span>
                </div>

                <div class="field">
                    <label for="description">Transfer Description</label>
                    <input
                        id="description"
                        name="description"
                        type="text"
                        maxlength="255"
                        placeholder="Enter transfer purpose">
                </div>

                <section class="summary-card">
                    <h3>Transfer Summary</h3>

                    <p>
                        <span>From:</span>
                        <strong id="sum-from">Not selected</strong>
                    </p>

                    <p>
                        <span>To:</span>
                        <strong id="sum-to">Not selected</strong>
                    </p>

                    <p>
                        <span>Amount:</span>
                        <strong id="sum-amount">$0.00</strong>
                    </p>

                    <p>
                        <span>Description:</span>
                        <strong id="sum-description">Not provided</strong>
                    </p>
                </section>

                <button class="btn" type="submit">
                    Send money
                </button>
            </form>
        `;

        const root = this.shadowRoot;

        root.querySelector("form").addEventListener("submit", event => {
            this.#submit(event);
        });

        ["#from", "#to", "#amount", "#description"].forEach(selector => {
            const input = root.querySelector(selector);

            input.addEventListener("input", () => {
                this.#refreshSummary();

                if (input.getAttribute("aria-invalid") === "true") {
                    this.#fieldError(input, null);
                }
            });

            input.addEventListener("change", () => {
                this.#refreshSummary();
            });
        });

        root.querySelector("#from").addEventListener("change", () => {
            this.#refreshSummary();
        });

        this.#renderOptions();
        this.#refreshSummary();
    }

    #renderOptions() {
        const select = this.shadowRoot.querySelector("#from");

        if (!select) {
            return;
        }

        const previousValue = select.value;

        select.innerHTML = `
            <option value="">Select source account</option>
            ${this.#accounts.map(account => {
                const type = account.accountType === "SAVINGS"
                    ? "Savings"
                    : "Current";

                return `
                    <option value="${this.#escapeHTML(account.accountNumber)}">
                        ${type} ·
                        ${this.#escapeHTML(account.accountNumber)} ·
                        ${money(account.balance)}
                    </option>
                `;
            }).join("")}
        `;

        if (this.#accounts.some(account =>
            account.accountNumber === previousValue
        )) {
            select.value = previousValue;
        }

        this.#refreshSummary();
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

    #fieldError(input, message) {
        const wrapper = input.closest(".field");
        let errorElement = wrapper.querySelector(".err");

        if (!errorElement) {
            errorElement = document.createElement("div");
            errorElement.className = "err";
            wrapper.appendChild(errorElement);
        }

        if (message) {
            errorElement.textContent = message;
            input.setAttribute("aria-invalid", "true");
        } else {
            errorElement.textContent = "";
            input.removeAttribute("aria-invalid");
        }
    }

    #banner(kind, message) {
        const banner = this.shadowRoot.querySelector(".banner");

        banner.className = "banner " + kind;
        banner.textContent = message || "";
        banner.hidden = !message;
    }

    #refreshSummary() {
        const root = this.shadowRoot;

        const from = root.querySelector("#from");
        const to = root.querySelector("#to");
        const amount = root.querySelector("#amount");
        const description = root.querySelector("#description");

        root.querySelector("#sum-from").textContent =
            from.value || "Not selected";

        root.querySelector("#sum-to").textContent =
            to.value.trim() || "Not selected";

        root.querySelector("#sum-amount").textContent =
            money(parseFloat(amount.value) || 0);

        root.querySelector("#sum-description").textContent =
            description.value.trim() || "Not provided";
    }

    async #submit(event) {
        event.preventDefault();

        if (this.#busy) {
            return;
        }

        const root = this.shadowRoot;

        const from = root.querySelector("#from");
        const to = root.querySelector("#to");
        const amount = root.querySelector("#amount");
        const description = root.querySelector("#description");
        const button = root.querySelector("button[type='submit']");

        [from, to, amount].forEach(input => {
            this.#fieldError(input, null);
        });

        this.#banner("", "");

        let isValid = true;

        const sourceError = validateField(
            "accountNumber",
            from.value
        );

        if (sourceError) {
            this.#fieldError(from, sourceError);
            isValid = false;
        }

        const destinationError = validateField(
            "accountNumber",
            to.value.trim()
        );

        if (destinationError) {
            this.#fieldError(to, destinationError);
            isValid = false;
        }

        if (
            from.value &&
            to.value.trim() &&
            from.value === to.value.trim()
        ) {
            this.#fieldError(
                to,
                "Source and destination accounts must be different."
            );

            isValid = false;
        }

        const amountError = validateField(
            "amount",
            amount.value
        );

        if (amountError) {
            this.#fieldError(amount, amountError);
            isValid = false;
        }

        if (!isValid) {
            this.#banner("error", "Fix the highlighted fields.");
            return;
        }

        const payload = {
            fromAccount: from.value,
            toAccount: to.value.trim(),
            amount: parseFloat(amount.value),
            description: description.value.trim()
        };

        this.#busy = true;
        button.disabled = true;
        button.textContent = "Processing Transfer...";

        try {
            const result = await api.transactions.transfer(
                payload.fromAccount,
                payload.toAccount,
                payload.amount,
                this.#idemKey
            );

            this.#banner(
                "success",
                `Transfer of ${money(payload.amount)} completed successfully.`
            );

            amount.value = "";
            description.value = "";

            this.#idemKey = newIdempotencyKey();
            this.#refreshSummary();

            this.dispatchEvent(
                new CustomEvent("transfer-success", {
                    bubbles: true,
                    composed: true,
                    detail: {
                        result,
                        transfer: payload
                    }
                })
            );

        } catch (error) {
            const message = messageFor(error.code, error.message);

            this.#banner("error", message);

            if (error.field === "amount") {
                this.#fieldError(amount, message);
            }

            if (
                error.field === "toAccount" ||
                error.field === "to"
            ) {
                this.#fieldError(to, message);
            }

            if (
                error.field === "fromAccount" ||
                error.field === "from"
            ) {
                this.#fieldError(from, message);
            }

            this.dispatchEvent(
                new CustomEvent("transfer-error", {
                    bubbles: true,
                    composed: true,
                    detail: {
                        code: error.code,
                        message
                    }
                })
            );

        } finally {
            this.#busy = false;
            button.disabled = false;
            button.textContent = "Send money";
        }
    }
}

customElements.define("transfer-form-card", TransferFormCard);
