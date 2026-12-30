
/*
 * Phase 6 - Form Validation and UI Helpers
 *
 * Reusable functions for form validation,
 * error handling, banners and loading states.
 */

"use strict";

// Error code to user-friendly message
export const ERROR_MESSAGES = {

    ACCOUNT_NOT_FOUND:
        "That account number doesn't exist.",

    INSUFFICIENT_FUNDS:
        "Not enough funds — minimum balance or overdraft limit would be exceeded.",

    INVALID_AMOUNT:
        "Amount must be a positive number with at most two decimals.",

    VALIDATION_ERROR:
        "Please check the highlighted field.",

    DUPLICATE_EMAIL:
        "A customer with this email already exists.",

    UNAUTHORIZED:
        "Invalid email or password.",

    FORBIDDEN:
        "You don't have permission to access this resource.",

    NETWORK_ERROR:
        "Cannot reach the server. Check your connection.",

    NOT_IMPLEMENTED:
        "This action is not available yet.",

    HTTP_500:
        "Server error. Please try again."

};


// Return the appropriate error message
export function messageFor(code, fallback) {

    return ERROR_MESSAGES[code] ||
        fallback ||
        "Something went wrong.";

}


// Field validation rules
const rules = {

    // Validate transaction amount
    amount(value) {

        if (value === "" || value == null) {
            return "Amount is required.";
        }

        const number = Number(value);

        if (!Number.isFinite(number) || number <= 0) {
            return "Amount must be greater than 0.";
        }

        if (Math.round(number * 100) !== number * 100) {
            return "At most 2 decimal places.";
        }

        return null;
    },


    // Validate account number
    accountNumber(value) {

        if (!value) {
            return "Account number is required.";
        }

        if (!/^ACC\d{4,}$/.test(value)) {
            return "Format: ACC1000 (ACC + 4+ digits).";
        }

        return null;
    },


    // Validate email
    email(value) {

        if (!value) {
            return "Email is required.";
        }

        if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(value)) {
            return "Enter a valid email.";
        }

        return null;
    },


    // Validate password
    password(value) {

        if (!value) {
            return "Password is required.";
        }

        if (value.length < 8) {
            return "At least 8 characters.";
        }

        return null;
    }

};


// Validate one field
export function validateField(field, value) {

    return rules[field] ? rules[field](value) : null;

}


// Display or clear a field error
export function setFieldError(input, message) {

    if (!input) {
        return;
    }

    const wrapper = input.closest(".field");

    if (!wrapper) {
        return;
    }

    let errorElement = wrapper.querySelector(".field-error");

    if (!errorElement) {

        errorElement = document.createElement("div");

        errorElement.className = "field-error";

        errorElement.setAttribute("role", "alert");

        errorElement.id = (input.id || "field") + "-error";

        wrapper.appendChild(errorElement);

        input.setAttribute(
            "aria-describedby",
            errorElement.id
        );
    }

    if (message) {

        errorElement.textContent = message;

        errorElement.hidden = false;

        input.setAttribute("aria-invalid", "true");

    } else {

        errorElement.textContent = "";

        errorElement.hidden = true;

        input.removeAttribute("aria-invalid");

    }

}


// Display a success, error, or information banner
export function showBanner(element, kind, message) {

    if (!element) {
        return;
    }

    element.className = "banner banner--" + kind;

    element.textContent = message || "";

    element.hidden = !message;

}


// Disable or enable a button during loading
export function setLoading(button, loading) {

    if (!button) {
        return;
    }

    button.disabled = loading;

    if (!button.dataset.label) {
        button.dataset.label = button.textContent;
    }

    button.textContent = loading
        ? "Working…"
        : button.dataset.label;

}


// Generate an idempotency key for transfer requests
export function newIdempotencyKey() {

    if (typeof crypto.randomUUID === "function") {
        return crypto.randomUUID();
    }

    return "idem-" +
        Date.now() +
        "-" +
        Math.random().toString(36).slice(2);

}
