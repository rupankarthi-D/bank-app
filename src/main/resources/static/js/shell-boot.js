
/*
 * SecureBank - Shell Boot Helper
 *
 * Phase 6 - ES Module
 *
 * Responsibilities:
 * 1. Read the logged-in customer.
 * 2. Pass the customer role to AppShell.
 * 3. Handle logout.
 * 4. Allow pages to register their own navigation handler.
 */

import api from "../api/bankApi.js";
import { sessionStore } from "../auth/sessionStore.js";

export function bootShell({ onNavigate } = {}) {

    // Require a login session on protected pages when using the real HTTP backend.
    if (api.mode !== "mock" && !sessionStore.isAuthenticated() && !localStorage.getItem("BANK_TOKEN")) {
        location.href = "index.html";
        return null;
    }

    // Find the AppShell component.
    const shell = document.querySelector("app-shell");


    // Stop if the current page does not contain AppShell.
    if (!shell) {
        return null;
    }


    // Read the logged-in customer safely.
    let customer = sessionStore.getCustomer();

    if (!customer) {
        try {
            customer = JSON.parse(
                localStorage.getItem("BANK_CUSTOMER") || "null"
            );
        } catch (error) {
            console.error(
                "Unable to read customer information:",
                error
            );
            localStorage.removeItem("BANK_CUSTOMER");
        }
    }


    // Pass the customer's role to AppShell.
    if (customer?.role) {

        shell.setAttribute(
            "user-role",
            customer.role
        );

    }


    // Handle logout.
    shell.addEventListener("logout", async () => {

        try {
            await api.auth.logout();
        } catch (error) {
            // Proceed with local sign-out even if server call fails.
        }

        sessionStore.clear();

        localStorage.removeItem("BANK_TOKEN");

        localStorage.removeItem("BANK_CUSTOMER");

        location.href = "index.html";

    });


    // Allow individual pages to handle navigation events.
    if (typeof onNavigate === "function") {

        shell.addEventListener(
            "navigate",
            onNavigate
        );

    }


    // Return the initialized shell.
    return shell;

}
