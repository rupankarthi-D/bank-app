/*
 * SecureBank - Account Page Controller
 *
 * Loads account information, transaction history, and handles
 * Deposit, Withdraw, and Apply Interest actions.
 */

import api from "../api/bankApi.js";

import { bootShell } from "./shell-boot.js";
import { money } from "./ui.js";
import {
    showBanner,
    setFieldError,
    validateField,
    setLoading,
    messageFor
} from "./forms.js";

import "../components/AppShell/AppShell.js";
import "../components/KpiCard/KpiCard.js";
import "../components/StatementLedger/StatementLedger.js";

// Initialize the application shell.
bootShell();

// Read account number from URL (or auto-pick the user's first account).
let accountNumber = new URLSearchParams(location.search).get("account");

const title = document.getElementById("account-title");
const balanceCard = document.getElementById("acc-balance");
const ownerCard = document.getElementById("acc-owner");
const minimumCard = document.getElementById("acc-min");
const ledger = document.getElementById("ledger");
const emailElement = document.getElementById("account-email");

const actionsSection = document.getElementById("account-actions");
const actionBanner = document.getElementById("action-banner");
const depositForm = document.getElementById("deposit-form");
const depositInput = document.getElementById("deposit-amount");
const depositSubmit = document.getElementById("deposit-submit");
const withdrawForm = document.getElementById("withdraw-form");
const withdrawInput = document.getElementById("withdraw-amount");
const withdrawSubmit = document.getElementById("withdraw-submit");
const interestBox = document.getElementById("interest-box");
const interestBtn = document.getElementById("interest-btn");

async function load() {
    try {
        if (!accountNumber) {
            const accounts = await api.accounts.list();
            if (!accounts.length) {
                title.textContent = "No accounts yet";
                balanceCard.data = { loading: false };
                ownerCard.data = { loading: false };
                minimumCard.data = { loading: false };
                emailElement.textContent = "Open an account from the Dashboard to get started.";
                ledger.transactions = [];
                if (actionsSection) actionsSection.hidden = true;
                return;
            }
            accountNumber = accounts[0].accountNumber;
        }

        const [account, transactions] = await Promise.all([
            api.accounts.get(accountNumber),
            api.accounts.transactions(accountNumber)
        ]);

        title.textContent =
            `${account.accountType === "SAVINGS" ? "Savings" : "Current"} · ${account.accountNumber}`;

        balanceCard.data = {
            value: account.balance,
            loading: false
        };

        ownerCard.data = {
            value: account.customerName,
            loading: false
        };

        emailElement.textContent =
            `${account.customerId} · ${account.customerEmail}`;

        if (account.accountType === "SAVINGS") {
            minimumCard.setAttribute("label", "Minimum Balance");
            minimumCard.data = { value: 1000, loading: false };
            if (interestBox) interestBox.hidden = false;
        } else {
            minimumCard.setAttribute("label", "Overdraft Limit");
            minimumCard.data = { value: account.overdraftLimit || 0, loading: false };
            if (interestBox) interestBox.hidden = true;
        }

        if (actionsSection) actionsSection.hidden = false;
        ledger.transactions = transactions;

    } catch (error) {
        title.textContent = "Account not found";
        balanceCard.data = { loading: false };
        ownerCard.data = { loading: false };
        minimumCard.data = { loading: false };
        emailElement.textContent = error.message || "Unable to load customer details.";
        ledger.transactions = [];
        if (actionsSection) actionsSection.hidden = true;
    }
}

depositForm?.addEventListener("submit", async (event) => {
    event.preventDefault();
    if (!accountNumber || depositSubmit.disabled) return;

    showBanner(actionBanner, "success", "");
    setFieldError(depositInput, null);

    const err = validateField("amount", depositInput.value);
    if (err) {
        setFieldError(depositInput, err);
        showBanner(actionBanner, "error", err);
        return;
    }

    const amount = Number(depositInput.value);
    setLoading(depositSubmit, true);

    try {
        await api.transactions.deposit(accountNumber, amount);
        depositInput.value = "";
        showBanner(actionBanner, "success", `Deposited ${money(amount)} successfully.`);
        await load();
    } catch (error) {
        const msg = messageFor(error.code, error.message);
        setFieldError(depositInput, msg);
        showBanner(actionBanner, "error", msg);
    } finally {
        setLoading(depositSubmit, false);
    }
});

withdrawForm?.addEventListener("submit", async (event) => {
    event.preventDefault();
    if (!accountNumber || withdrawSubmit.disabled) return;

    showBanner(actionBanner, "success", "");
    setFieldError(withdrawInput, null);

    const err = validateField("amount", withdrawInput.value);
    if (err) {
        setFieldError(withdrawInput, err);
        showBanner(actionBanner, "error", err);
        return;
    }

    const amount = Number(withdrawInput.value);
    setLoading(withdrawSubmit, true);

    try {
        await api.transactions.withdraw(accountNumber, amount);
        withdrawInput.value = "";
        showBanner(actionBanner, "success", `Withdrew ${money(amount)} successfully.`);
        await load();
    } catch (error) {
        const msg = messageFor(error.code, error.message);
        setFieldError(withdrawInput, msg);
        showBanner(actionBanner, "error", msg);
    } finally {
        setLoading(withdrawSubmit, false);
    }
});

interestBtn?.addEventListener("click", async () => {
    if (!accountNumber || interestBtn.disabled) return;

    showBanner(actionBanner, "success", "");
    setLoading(interestBtn, true);

    try {
        const result = await api.accounts.applyInterest(accountNumber);
        const message = typeof result?.interest === "number"
            ? `Applied interest of ${money(result.interest)} successfully.`
            : typeof result?.balance === "number"
                ? `Interest applied successfully. New balance: ${money(result.balance)}.`
                : "Interest applied successfully.";
        showBanner(actionBanner, "success", message);
        await load();
    } catch (error) {
        showBanner(actionBanner, "error", messageFor(error.code, error.message));
    } finally {
        setLoading(interestBtn, false);
    }
});

load();
