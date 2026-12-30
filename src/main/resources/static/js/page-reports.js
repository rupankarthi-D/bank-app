
import api from "../api/bankApi.js";

import { bootShell } from "./shell-boot.js";

import { money, badgeLabel, badgeClass, formatDate } from "./ui.js";

import "../components/AppShell/AppShell.js";
import "../components/ReportToolbar/ReportToolbar.js";

bootShell();

const barsTotals = document.getElementById("bars-totals");
const barsDeposits = document.getElementById("bars-deposits");
const highBody = document.getElementById("high-body");
const topBody = document.getElementById("top-body");
const toolbar = document.getElementById("report-toolbar");

let currentThreshold = 5000;
let currentTopN = 3;
let requestNumber = 0;

function escapeHTML(value) {
    return String(value ?? "").replace(/[&<>"']/g, character => ({
        "&": "&amp;",
        "<": "&lt;",
        ">": "&gt;",
        '"': "&quot;",
        "'": "&#39;"
    })[character]);
}

function renderBars(container, data) {
    if (!data || Object.keys(data).length === 0) {
        container.innerHTML = "<p>No report data available.</p>";
        return;
    }

    const values = Object.values(data).map(Number);
    const max = Math.max(...values, 1);

    container.innerHTML = Object.entries(data).map(([type, value]) => {
        const numericValue = Number(value) || 0;
        const percentage = Math.min(
            100,
            Math.round((numericValue / max) * 100)
        );

        return `
            <div class="bar-row">
                <div>${escapeHTML(badgeLabel(type))}</div>

                <div class="bar-track">
                    <div
                        class="bar-fill ${type === "CURRENT" ? "alt" : ""}"
                        style="width: ${percentage}%">
                    </div>
                </div>

                <div class="right">
                    ${escapeHTML(money(numericValue))}
                </div>
            </div>
        `;
    }).join("");
}

function renderHighValueAccounts(accounts) {
    if (!Array.isArray(accounts) || accounts.length === 0) {
        highBody.innerHTML = `
            <tr>
                <td colspan="4" class="muted">
                    No high-value accounts found.
                </td>
            </tr>
        `;
        return;
    }

    highBody.innerHTML = accounts.map(account => `
        <tr>
            <td data-label="Account Number">
                ${escapeHTML(account.accountNumber)}
            </td>

            <td data-label="Account Type">
                <span class="badge ${
                    account.accountType === "SAVINGS" ? "success" : "info"
                }">
                    ${escapeHTML(badgeLabel(account.accountType))}
                </span>
            </td>

            <td data-label="Balance" class="right">
                ${escapeHTML(money(account.balance))}
            </td>

            <td data-label="Customer">
                ${escapeHTML(account.customerName)}
            </td>
        </tr>
    `).join("");
}

function renderTopTransactions(transactions) {
    if (!Array.isArray(transactions) || transactions.length === 0) {
        topBody.innerHTML = `
            <tr>
                <td colspan="6" class="muted">
                    No transactions found.
                </td>
            </tr>
        `;
        return;
    }

    topBody.innerHTML = transactions.map(transaction => `
        <tr>
            <td data-label="Transaction ID">
                ${escapeHTML(transaction.transactionId ?? transaction.id ?? "—")}
            </td>

            <td data-label="Account Number">
                ${escapeHTML(transaction.accountNumber)}
            </td>

            <td data-label="Transaction Type">
                <span class="badge ${escapeHTML(badgeClass(transaction.type))}">
                    ${escapeHTML(badgeLabel(transaction.type))}
                </span>
            </td>

            <td data-label="Amount" class="right">
                ${escapeHTML(money(transaction.amount))}
            </td>

            <td data-label="Description">
                ${escapeHTML(transaction.description || "—")}
            </td>

            <td data-label="Date">
                ${escapeHTML(formatDate(transaction.createdAt))}
            </td>
        </tr>
    `).join("");
}

function showTableError(container, columnCount, message) {
    container.innerHTML = `
        <tr>
            <td colspan="${columnCount}" class="muted">
                ${escapeHTML(message)}
            </td>
        </tr>
    `;
}

async function loadReports() {
    const thisRequest = ++requestNumber;

    barsTotals.innerHTML = "<p>Loading account totals...</p>";
    barsDeposits.innerHTML = "<p>Loading deposit reports...</p>";

    showTableError(highBody, 4, "Loading high-value accounts...");
    showTableError(topBody, 6, "Loading top transactions...");

    try {
        const [
            totals,
            deposits,
            high,
            top
        ] = await Promise.all([
            api.reports.totalsByType(),
            api.reports.depositsByType(),
            api.reports.highValue(currentThreshold),
            api.reports.topTransactions(currentTopN)
        ]);

        // Ignore an older request if the toolbar was changed again.
        if (thisRequest !== requestNumber) {
            return;
        }

        renderBars(barsTotals, totals);
        renderBars(barsDeposits, deposits);

        renderHighValueAccounts(high);
        renderTopTransactions(top);

    } catch (error) {
        if (thisRequest !== requestNumber) {
            return;
        }

        const message = error.message || "Unable to load reports.";

        barsTotals.innerHTML = `
            <p>Failed to load account totals: ${escapeHTML(message)}</p>
        `;

        barsDeposits.innerHTML = `
            <p>Failed to load deposit reports: ${escapeHTML(message)}</p>
        `;

        showTableError(
            highBody,
            4,
            "Failed to load high-value accounts."
        );

        showTableError(
            topBody,
            6,
            "Failed to load top transactions."
        );

        console.error("Report loading error:", error);
    }
}

// Listen for threshold and Top N changes.
toolbar.addEventListener("change", event => {
    currentThreshold = Number(event.detail.threshold);
    currentTopN = Number(event.detail.topN);

    loadReports();
});

// Load reports when the page opens.
loadReports();
