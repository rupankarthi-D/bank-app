
/*
 * Shared UI Utilities
 * Phase 6 - SecureBank
 *
 * Contains reusable formatting and UI helper functions.
 */

// Format numbers as US dollar currency
export function money(n) {

    return "$" + Number(n).toLocaleString("en-US", {
        minimumFractionDigits: 2,
        maximumFractionDigits: 2
    });

}


// Return the CSS badge class based on transaction type
export function badgeClass(type) {

    return ({
        DEPOSIT: "success",
        WITHDRAW: "danger",
        TRANSFER_IN: "info",
        TRANSFER_OUT: "warn",
        INTEREST: "warn"
    }[type]) || "";

}


// Convert transaction type into a readable label
export function badgeLabel(type) {

    return String(type || "")
        .replace(/_/g, " ")
        .toLowerCase()
        .replace(/^\w/, c => c.toUpperCase());

}


// Format date and time
export function formatDate(iso) {

    return new Date(iso).toLocaleString("en-US", {
        year: "numeric",
        month: "2-digit",
        day: "2-digit",
        hour: "2-digit",
        minute: "2-digit"
    });

}


// Read a query parameter from the current URL
export function query(name) {

    return new URLSearchParams(window.location.search).get(name);

}


// Check whether a transaction is a debit
export function isDebit(type) {

    return type === "WITHDRAW" || type === "TRANSFER_OUT";

}
