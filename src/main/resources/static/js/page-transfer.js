
/*
 * SecureBank - Transfer Page Controller
 *
 * Phase 6:
 * Connects TransferFormCard with the Bank API.
 *
 * Responsibilities:
 * 1. Initialize AppShell.
 * 2. Load customer accounts.
 * 3. Pass accounts to TransferFormCard.
 * 4. Refresh accounts after successful transfers.
 * 5. Handle transfer errors.
 */

import api from "../api/bankApi.js";

import { bootShell } from "./shell-boot.js";

import "../components/AppShell/AppShell.js";
import "../components/TransferFormCard/TransferFormCard.js";


// Initialize application shell.
bootShell();


// Get transfer component.
const transferCard = document.getElementById("transfer-form-card");


// Verify component exists.
if (!transferCard) {
    throw new Error("TransferFormCard component was not found.");
}


// Load customer accounts.
async function loadAccounts() {

    try {

        const accounts = await api.accounts.list();

        // Pass account data to the component.
        transferCard.accounts = accounts;

        return true;

    } catch (error) {

        console.error("Unable to load accounts:", error);

        transferCard.dispatchEvent(

            new CustomEvent("transfer-error", {

                bubbles: true,
                composed: true,

                detail: {
                    code: error.code || "ACCOUNT_LOAD_FAILED",
                    message: error.message || "Unable to load accounts."
                }

            })
        );

        return false;
    }
}


// Handle successful transfers.
transferCard.addEventListener("transfer-success", async (event) => {

    console.log("Transfer completed:", event.detail);

    // Refresh account balances.
    await loadAccounts();

});


// Handle transfer errors.
transferCard.addEventListener("transfer-error", (event) => {

    console.error("Transfer failed:", event.detail);

});


// Load accounts when the page starts.
loadAccounts();
