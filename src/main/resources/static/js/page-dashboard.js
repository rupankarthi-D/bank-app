/*
 * SecureBank - Dashboard Page Controller
 *
 * Uses Web Components for KPIs, AccountsTable, and the Open New Account drawer.
 */

import api from "../api/bankApi.js";

import { bootShell } from "./shell-boot.js";
import {
    showBanner,
    setFieldError,
    setLoading,
    messageFor
} from "./forms.js";

import "../components/AppShell/AppShell.js";
import "../components/KpiCard/KpiCard.js";
import "../components/AccountsTable/AccountsTable.js";
import "../components/ModalDrawer/ModalDrawer.js";

// Initialize application shell (redirects to login if unauthenticated in HTTP mode).
bootShell();

// Read logged-in customer.
const customer = JSON.parse(
    localStorage.getItem("BANK_CUSTOMER") || "null"
);

// Display customer greeting.
const greeting = document.getElementById("greeting");

if (greeting) {
    const firstName = customer?.name
        ? customer.name.trim().split(/\s+/)[0]
        : "";

    greeting.textContent = firstName
        ? `Welcome back, ${firstName}`
        : "Welcome";
}

// Get dashboard components.
const table = document.getElementById("accounts");
const drawer = document.getElementById("create-drawer");
const dashboardBanner = document.getElementById("dashboard-banner");

const createForm = document.getElementById("create-account-form");
const createError = document.getElementById("create-account-error");
const createSubmit = document.getElementById("create-account-submit");
const typeSelect = document.getElementById("new-account-type");
const depositInput = document.getElementById("new-initial-deposit");
const depositHint = document.getElementById("deposit-hint");
const overdraftGroup = document.getElementById("overdraft-group");
const overdraftInput = document.getElementById("new-overdraft-limit");

if (!table) {
    throw new Error("AccountsTable component was not found.");
}
if (!drawer) {
    throw new Error("ModalDrawer component was not found.");
}

// Update create-account form hints based on selected account type.
function syncAccountTypeFields() {
    if (!typeSelect) return;
    const isCurrent = typeSelect.value === "CURRENT";
    if (overdraftGroup) {
        overdraftGroup.hidden = !isCurrent;
    }
    if (depositHint) {
        depositHint.textContent = isCurrent
            ? "Current accounts can start with $0.00 and support an optional overdraft limit."
            : "Savings accounts require at least $1,000.00 initial deposit.";
    }
    if (depositInput) {
        depositInput.placeholder = isCurrent ? "500.00" : "1000.00";
    }
}

typeSelect?.addEventListener("change", syncAccountTypeFields);
syncAccountTypeFields();

// Handle account statement selection.
table.addEventListener("select-statement", (event) => {
    const accountNumber = event.detail?.accountNumber;
    if (!accountNumber) return;

    location.href = `accounts.html?account=${encodeURIComponent(accountNumber)}`;
});

// Handle new account drawer (from AccountsTable button or hero quick action).
function openCreateDrawer() {
    if (createError) {
        showBanner(createError, "error", "");
    }
    setFieldError(depositInput, null);
    setFieldError(overdraftInput, null);
    syncAccountTypeFields();
    drawer.open = true;
}

table.addEventListener("open-create", openCreateDrawer);
document.getElementById("hero-open-create")?.addEventListener("click", openCreateDrawer);

// Handle Open New Account form submission.
createForm?.addEventListener("submit", async (event) => {
    event.preventDefault();

    if (createSubmit?.disabled) {
        return;
    }

    showBanner(createError, "error", "");
    setFieldError(depositInput, null);
    setFieldError(overdraftInput, null);

    const accountType = typeSelect.value;
    const initialDeposit = Number(depositInput.value);
    const overdraftLimit = accountType === "CURRENT"
        ? Number(overdraftInput.value || 0)
        : 0;

    let valid = true;

    if (depositInput.value === "" || !Number.isFinite(initialDeposit) || initialDeposit < 0) {
        setFieldError(depositInput, "Enter a valid non-negative amount.");
        valid = false;
    } else if (Math.abs(Math.round(initialDeposit * 100) - initialDeposit * 100) > 1e-6) {
        setFieldError(depositInput, "At most 2 decimal places.");
        valid = false;
    } else if (accountType === "SAVINGS" && initialDeposit < 1000) {
        setFieldError(depositInput, "Savings accounts require at least $1,000.00.");
        valid = false;
    }

    if (accountType === "CURRENT" && (!Number.isFinite(overdraftLimit) || overdraftLimit < 0)) {
        setFieldError(overdraftInput, "Overdraft limit cannot be negative.");
        valid = false;
    }

    if (!valid) {
        showBanner(createError, "error", "Fix the highlighted fields.");
        return;
    }

    setLoading(createSubmit, true);

    try {
        const created = await api.accounts.create({
            accountType,
            initialDeposit,
            overdraftLimit: accountType === "CURRENT" ? overdraftLimit : null
        });

        createForm.reset();
        syncAccountTypeFields();
        drawer.open = false;

        showBanner(
            dashboardBanner,
            "success",
            `${created.accountType === "SAVINGS" ? "Savings" : "Current"} account ${created.accountNumber} opened successfully.`
        );

        await load();

    } catch (error) {
        const msg = messageFor(error.code, error.message);
        showBanner(createError, "error", msg);
        if (error.field === "initialDeposit") {
            setFieldError(depositInput, msg);
        } else if (error.field === "overdraftLimit") {
            setFieldError(overdraftInput, msg);
        }
    } finally {
        setLoading(createSubmit, false);
    }
});

// Load dashboard information.
async function load() {
    table.setAttribute("loading", "");

    try {
        const accounts = await api.accounts.list();

        const total = accounts.reduce(
            (sum, account) => sum + Number(account.balance || 0),
            0
        );

        const savings = accounts
            .filter(account => account.accountType === "SAVINGS")
            .reduce(
                (sum, account) => sum + Number(account.balance || 0),
                0
            );

        const current = accounts
            .filter(account => account.accountType === "CURRENT")
            .reduce(
                (sum, account) => sum + Number(account.balance || 0),
                0
            );

        document.getElementById("kpi-total").data = {
            value: total,
            loading: false
        };

        document.getElementById("kpi-accounts").data = {
            value: accounts.length,
            loading: false
        };

        document.getElementById("kpi-savings").data = {
            value: savings,
            loading: false
        };

        document.getElementById("kpi-current").data = {
            value: current,
            loading: false
        };

        table.removeAttribute("loading");
        table.removeAttribute("error");
        table.accounts = accounts;

    } catch (error) {
        [
            "kpi-total",
            "kpi-accounts",
            "kpi-savings",
            "kpi-current"
        ].forEach(id => {
            const card = document.getElementById(id);
            if (card) {
                card.data = { loading: false };
            }
        });

        table.removeAttribute("loading");
        table.setAttribute(
            "error",
            error.message || "Failed to load accounts."
        );
    }
}

load();
