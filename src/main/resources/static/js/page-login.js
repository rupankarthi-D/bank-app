/*
 * SecureBank - Login & Registration Page Controller
 *
 * Handles:
 * 1. Switching between Sign In and Create Account modes
 * 2. Form validation
 * 3. Authentication & customer registration
 * 4. Error handling & loading state
 * 5. Dashboard redirection
 */

import api from "../api/bankApi.js";
import { sessionStore } from "../auth/sessionStore.js";

import {
    showBanner,
    setFieldError,
    validateField,
    setLoading,
    messageFor
} from "./forms.js";

const form = document.getElementById("login-form");
const nameGroup = document.getElementById("name-group");
const nameInput = document.getElementById("name");
const email = document.getElementById("email");
const pass = document.getElementById("password");
const banner = document.getElementById("form-error");
const heading = document.getElementById("auth-heading");
const subtitle = document.getElementById("auth-subtitle");
const tabLogin = document.getElementById("tab-login");
const tabRegister = document.getElementById("tab-register");
const submit = document.getElementById("auth-submit") || form?.querySelector("button[type=submit]");

if (!form || !email || !pass || !banner || !submit) {
    throw new Error("Required login form elements were not found.");
}

const fields = {
    name: nameInput,
    email: email,
    password: pass
};

let mode = "login";

function applyMode(nextMode) {
    mode = nextMode;
    const isRegister = mode === "register";

    if (nameGroup) {
        nameGroup.hidden = !isRegister;
    }
    if (nameInput) {
        nameInput.required = isRegister;
    }
    if (heading) {
        heading.textContent = isRegister ? "Create a customer profile" : "Sign in to SecureBank";
    }
    if (subtitle) {
        subtitle.textContent = isRegister
            ? "Fill in your details below to get started."
            : "Enter your email and password to continue.";
    }

    pass.setAttribute("autocomplete", isRegister ? "new-password" : "current-password");
    submit.textContent = isRegister ? "Create profile" : "Sign in";
    submit.dataset.label = submit.textContent;

    if (tabLogin && tabRegister) {
        tabLogin.setAttribute("aria-selected", String(!isRegister));
        tabRegister.setAttribute("aria-selected", String(isRegister));
        tabLogin.classList.toggle("is-active", !isRegister);
        tabRegister.classList.toggle("is-active", isRegister);
    }

    showBanner(banner, "error", "");
    Object.values(fields).forEach(field => setFieldError(field, null));
}

tabLogin?.addEventListener("click", () => applyMode("login"));
tabRegister?.addEventListener("click", () => applyMode("register"));

form.addEventListener("submit", async (event) => {
    event.preventDefault();

    if (submit.disabled) {
        return;
    }

    showBanner(banner, "error", "");
    Object.values(fields).forEach(field => setFieldError(field, null));

    let valid = true;

    if (mode === "register" && nameInput) {
        if (!nameInput.value.trim()) {
            setFieldError(nameInput, "Full name is required.");
            valid = false;
        }
    }

    for (const key of ["email", "password"]) {
        const field = fields[key];
        const error = validateField(key, field.value);
        if (error) {
            setFieldError(field, error);
            valid = false;
        }
    }

    if (!valid) {
        showBanner(banner, "error", "Fix the highlighted fields.");
        return;
    }

    form.dataset.state = "loading";
    setLoading(submit, true);

    try {
        const result = mode === "register"
            ? await api.auth.register(
                nameInput.value.trim(),
                email.value.trim(),
                pass.value
            )
            : await api.auth.login(
                email.value.trim(),
                pass.value
            );

        sessionStore.set({ token: result.token, customer: result.customer });
        localStorage.setItem("BANK_TOKEN", result.token);
        localStorage.setItem("BANK_CUSTOMER", JSON.stringify(result.customer));

        location.href = "dashboard.html";

    } catch (error) {
        form.dataset.state = "error";
        const message = messageFor(error.code, error.message);

        showBanner(banner, "error", message);

        if (error.field && fields[error.field]) {
            setFieldError(fields[error.field], message);
        }

    } finally {
        setLoading(submit, false);
    }
});
