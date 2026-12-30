
/*
 * Phase 6 - ModalDrawer Component
 *
 * Displays a reusable modal popup.
 *
 * Attributes:
 * open, title, size
 *
 * JavaScript property:
 * modal.open = true / false
 *
 * Events:
 * close (bubbles + composed)
 *
 * Uses native HTML dialog for accessibility.
 */

const SIZES = {
    sm: "420px",
    md: "560px",
    lg: "720px"
};

const STYLE = `
:host {
    display: contents;
}

dialog {
    border: 1px solid var(--color-line);
    border-radius: 20px;
    padding: 0;
    width: min(92vw, var(--w));
    box-shadow: var(--shadow-lg);
    color: var(--color-ink);
    background: var(--color-surface);
    animation: modalPop 0.2s ease;
}

@keyframes modalPop {
    from { opacity: 0; transform: translateY(10px) scale(0.98); }
    to { opacity: 1; transform: translateY(0) scale(1); }
}

dialog::backdrop {
    background: rgba(11, 20, 38, 0.55);
    backdrop-filter: blur(4px);
    -webkit-backdrop-filter: blur(4px);
}

.head {
    display: flex;
    align-items: center;
    justify-content: space-between;
    padding: 18px 24px;
    border-bottom: 1px solid var(--color-line);
    background: #f8fafc;
}

h2 {
    margin: 0;
    font-size: 18px;
    font-weight: 800;
    color: var(--color-navy);
}

.x {
    background: #f1f5f9;
    border: 0;
    width: 32px;
    height: 32px;
    border-radius: 9px;
    font-size: 15px;
    cursor: pointer;
    color: var(--color-muted);
    transition: all 0.18s ease;
}

.x:hover {
    background: #fee2e2;
    color: #dc2626;
}

.body {
    padding: 24px;
}
`;

class ModalDrawer extends HTMLElement {

    static observedAttributes = [
        "open",
        "title",
        "size"
    ];

    #renderedTitle = null;

    constructor() {
        super();

        this.attachShadow({ mode: "open" });

        this._boundOnCancel = this.#onCancel.bind(this);
        this._boundOnClick = this.#onClick.bind(this);
    }

    // Opens or closes the modal through JavaScript.
    set open(value) {

        this.toggleAttribute("open", !!value);

        this.#sync();
    }

    get open() {
        return this.hasAttribute("open");
    }

    connectedCallback() {

        this.#render();
        this.#sync();
    }

    disconnectedCallback() {

        const dialog = this.shadowRoot.querySelector("dialog");

        if (dialog) {

            dialog.removeEventListener(
                "cancel",
                this._boundOnCancel
            );

            dialog.removeEventListener(
                "click",
                this._boundOnClick
            );

            if (dialog.open) {
                dialog.close();
            }
        }
    }

    attributeChangedCallback() {

        if (this.isConnected) {

            this.#render();
            this.#sync();
        }
    }

    // Safely displays the modal title.
    #escapeHTML(value) {

        return String(value).replace(/[&<>"']/g, character => ({
            "&": "&amp;",
            "<": "&lt;",
            ">": "&gt;",
            '"': "&quot;",
            "'": "&#39;"
        })[character]);
    }

    // Sends the close event to the parent page.
    #emitClose() {

        this.open = false;

        this.dispatchEvent(
            new CustomEvent("close", {
                bubbles: true,
                composed: true
            })
        );
    }

    // Handles Escape key.
    #onCancel(event) {

        event.preventDefault();

        this.#emitClose();
    }

    // Handles close button and backdrop clicks.
    #onClick(event) {

        const dialog = this.shadowRoot.querySelector("dialog");

        if (!dialog) {
            return;
        }

        if (event.target === dialog) {

            this.#emitClose();

            return;
        }

        const button = event.target.closest(
            "[data-action='close']"
        );

        if (button) {
            this.#emitClose();
        }
    }

    // Synchronizes the open attribute with native dialog.
    #sync() {

        const dialog = this.shadowRoot.querySelector("dialog");

        if (!dialog) {
            return;
        }

        if (this.open && !dialog.open) {

            dialog.showModal();

        } else if (!this.open && dialog.open) {

            dialog.close();
        }
    }

    // Builds the modal structure.
    #render() {

        const title = this.getAttribute("title") || "";

        if (
            this.shadowRoot.querySelector("dialog") &&
            this.#renderedTitle === title
        ) {
            return;
        }

        this.#renderedTitle = title;

        const size = SIZES[
            this.getAttribute("size") || "md"
        ] || SIZES.md;

        this.shadowRoot.innerHTML = `

            <style>
                ${STYLE.replace("var(--w)", size)}
            </style>

            <dialog
                role="dialog"
                aria-modal="true"
                aria-labelledby="modal-title">

                <div class="head">

                    <h2 id="modal-title">
                        ${this.#escapeHTML(title)}
                    </h2>

                    <button
                        class="x"
                        data-action="close"
                        aria-label="Close">
                        ✕
                    </button>

                </div>

                <div class="body">
                    <slot></slot>
                </div>

            </dialog>
        `;

        const dialog = this.shadowRoot.querySelector("dialog");

        dialog.addEventListener(
            "cancel",
            this._boundOnCancel
        );

        dialog.addEventListener(
            "click",
            this._boundOnClick
        );
    }
}

customElements.define("modal-drawer", ModalDrawer);
