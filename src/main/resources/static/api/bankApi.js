
/*
 * Phase 6 - SecureBank API Module
 *
 * Supports:
 * 1. Mock API mode
 * 2. HTTP API mode for future Spring Boot integration
 * 3. Banking operations
 * 4. Error handling
 * 5. Transfer idempotency protection
 */

import { MOCK_DB } from "../js/fixtures.js";
import { sessionStore } from "../auth/sessionStore.js";


// --------------------------------------------------
// API CONFIGURATION
// --------------------------------------------------

export const API_MODE =
    new URLSearchParams(window.location.search).get("mode") ||
    localStorage.getItem("API_MODE") ||
    "live";

const API_BASE = "/api/v1";

/** List endpoints now return either [...] (mock/legacy) or {content: [...]} (live paged). */
function listItems(data) {
    if (Array.isArray(data)) return data;
    if (data && Array.isArray(data.content)) return data.content;
    return [];
}

const idempotencyCache = new Map();


// --------------------------------------------------
// API ERROR CLASS
// --------------------------------------------------

export class ApiError extends Error {

    constructor(code, message, field = null, status = 0) {

        super(message);

        this.name = "ApiError";
        this.code = code;
        this.field = field;
        this.status = status;

    }

}


// --------------------------------------------------
// MOCK API ROUTER
// --------------------------------------------------

function mockRequest(method, path, body = {}, headers = {}) {

    const [p, qs] = path.split("?");

    const q = new URLSearchParams(qs || "");

    const db = MOCK_DB;

    const m = method.toUpperCase();

    const findAcc = number =>
        db.accounts.find(
            account => account.accountNumber === number
        );


    // ----------------------------------------------
    // LOGIN
    // ----------------------------------------------

    if (m === "POST" && p === "/auth/login") {

        const customer = db.customers.find(
            customer => customer.email === body.email
        );

        if (!customer || body.password !== "alice123") {

            throw new ApiError(
                "UNAUTHORIZED",
                "Invalid email or password",
                "password",
                401
            );

        }

        return {
            token: "mock-token-" + customer.id,

            customer: {
                id: customer.id,
                name: customer.name,
                email: customer.email,
                role: customer.role
            }
        };

    }


    // ----------------------------------------------
    // REGISTER (MOCK)
    // ----------------------------------------------

    if (m === "POST" && p === "/auth/register") {

        if (!body.name || !body.email || !body.password) {
            throw new ApiError("VALIDATION_ERROR", "Name, email, and password are required.", "email", 400);
        }

        if (db.customers.some(c => c.email.toLowerCase() === body.email.toLowerCase())) {
            throw new ApiError("DUPLICATE_EMAIL", "A customer with this email already exists.", "email", 409);
        }

        const newCustomer = {
            id: "C" + String(db.customers.length + 1).padStart(3, "0"),
            name: body.name.trim(),
            email: body.email.trim().toLowerCase(),
            passwordHash: "$mock$" + body.password,
            role: "CUSTOMER"
        };

        db.customers.push(newCustomer);

        return {
            token: "mock-token-" + newCustomer.id,
            customer: {
                id: newCustomer.id,
                name: newCustomer.name,
                email: newCustomer.email,
                role: newCustomer.role
            }
        };

    }


    // ----------------------------------------------
    // LOGOUT / ME (MOCK)
    // ----------------------------------------------

    if (m === "POST" && p === "/auth/logout") {
        return { ok: true };
    }

    if (m === "GET" && p === "/auth/me") {
        const stored = JSON.parse(localStorage.getItem("BANK_CUSTOMER") || "null");
        if (!stored) {
            throw new ApiError("UNAUTHORIZED", "Please sign in to continue.", null, 401);
        }
        return stored;
    }


    // ----------------------------------------------
    // CREATE ACCOUNT (MOCK)
    // ----------------------------------------------

    if (m === "POST" && p === "/accounts") {

        const type = String(body.accountType || "").toUpperCase();
        const initialDeposit = Number(body.initialDeposit ?? 0);
        const overdraftLimit = type === "CURRENT" ? Number(body.overdraftLimit ?? 0) : null;

        if (type !== "SAVINGS" && type !== "CURRENT") {
            throw new ApiError("VALIDATION_ERROR", "Account type must be SAVINGS or CURRENT.", "accountType", 400);
        }

        if (type === "SAVINGS" && initialDeposit < 1000) {
            throw new ApiError("VALIDATION_ERROR", "Savings account requires minimum initial deposit of 1000.", "initialDeposit", 400);
        }

        if (initialDeposit < 0) {
            throw new ApiError("INVALID_AMOUNT", "Initial deposit cannot be negative.", "initialDeposit", 400);
        }

        const stored = JSON.parse(localStorage.getItem("BANK_CUSTOMER") || "null");
        const customerId = stored?.id || db.customers[0]?.id || "C001";
        const nextNum = 1001 + db.accounts.length;
        const account = {
            accountNumber: "ACC" + nextNum,
            customerId,
            accountType: type,
            balance: initialDeposit,
            overdraftLimit,
            createdAt: new Date().toISOString()
        };

        db.accounts.push(account);
        if (initialDeposit > 0) {
            record(account, "DEPOSIT", initialDeposit, "Initial deposit");
        }

        return withCustomer(account);

    }


    // ----------------------------------------------
    // GET ALL ACCOUNTS
    // ----------------------------------------------

    if (m === "GET" && p === "/accounts") {

        return db.accounts.map(withCustomer);

    }


    // ----------------------------------------------
    // GET ONE ACCOUNT
    // ----------------------------------------------

    if (m === "GET" && /^\/accounts\/[^/]+$/.test(p)) {

        const number = p.split("/")[2];

        const account = findAcc(number);

        if (!account) {

            throw new ApiError(
                "ACCOUNT_NOT_FOUND",
                `Account not found: ${number}`,
                "accountNumber",
                404
            );

        }

        return withCustomer(account);

    }


    // ----------------------------------------------
    // GET ACCOUNT TRANSACTIONS
    // ----------------------------------------------

    if (
        m === "GET" &&
        /^\/accounts\/[^/]+\/transactions$/.test(p)
    ) {

        const number = p.split("/")[2];

        if (!findAcc(number)) {

            throw new ApiError(
                "ACCOUNT_NOT_FOUND",
                `Account not found: ${number}`,
                "accountNumber",
                404
            );

        }

        return db.transactions.filter(
            transaction => transaction.accountNumber === number
        );

    }


    // ----------------------------------------------
    // DEPOSIT
    // ----------------------------------------------

    if (m === "POST" && p === "/transactions/deposit") {

        const account = findAcc(body.accountNumber);

        if (!account) {

            throw new ApiError(
                "ACCOUNT_NOT_FOUND",
                "Account not found: " + body.accountNumber,
                "accountNumber",
                404
            );

        }

        validateAmount(body.amount);

        account.balance += body.amount;

        const transaction = record(
            account,
            "DEPOSIT",
            body.amount,
            "Deposit"
        );

        return {
            account,
            transaction
        };

    }


    // ----------------------------------------------
    // WITHDRAW
    // ----------------------------------------------

    if (m === "POST" && p === "/transactions/withdraw") {

        const account = findAcc(body.accountNumber);

        if (!account) {

            throw new ApiError(
                "ACCOUNT_NOT_FOUND",
                "Account not found: " + body.accountNumber,
                "accountNumber",
                404
            );

        }

        validateAmount(body.amount);

        const minimumBalance =
            account.accountType === "SAVINGS"
                ? 1000
                : -(account.overdraftLimit || 0);

        if (account.balance - body.amount < minimumBalance) {

            throw new ApiError(
                "INSUFFICIENT_FUNDS",
                "Withdrawal denied: minimum balance or overdraft limit would be exceeded",
                "amount",
                422
            );

        }

        account.balance -= body.amount;

        const transaction = record(
            account,
            "WITHDRAW",
            body.amount,
            "Withdrawal"
        );

        return {
            account,
            transaction
        };

    }


    // ----------------------------------------------
    // TRANSFER
    // ----------------------------------------------

    if (m === "POST" && p === "/transactions/transfer") {

        const key = headers["Idempotency-Key"];

        const payload = JSON.stringify(body);


        // Check whether this request was already processed
        if (key && idempotencyCache.has(key)) {

            const cached = idempotencyCache.get(key);

            if (cached.payload !== payload) {

                throw new ApiError(
                    "VALIDATION_ERROR",
                    "This request key was already used with different transfer details",
                    "amount",
                    400
                );

            }

            return cached.result;

        }


        const from = findAcc(body.fromAccount);

        const to = findAcc(body.toAccount);


        if (!from) {

            throw new ApiError(
                "ACCOUNT_NOT_FOUND",
                "Source account not found",
                "fromAccount",
                404
            );

        }


        if (!to) {

            throw new ApiError(
                "ACCOUNT_NOT_FOUND",
                "Destination account not found",
                "toAccount",
                404
            );

        }


        if (from.accountNumber === to.accountNumber) {

            throw new ApiError(
                "VALIDATION_ERROR",
                "Cannot transfer to the same account",
                "toAccount",
                400
            );

        }


        validateAmount(body.amount);


        const minimumBalance =
            from.accountType === "SAVINGS"
                ? 1000
                : -(from.overdraftLimit || 0);


        if (from.balance - body.amount < minimumBalance) {

            throw new ApiError(
                "INSUFFICIENT_FUNDS",
                "Insufficient funds for transfer",
                "amount",
                422
            );

        }


        // Update account balances
        from.balance -= body.amount;

        to.balance += body.amount;


        // Create outgoing transaction
        const txOut = record(
            from,
            "TRANSFER_OUT",
            body.amount,
            "Transfer to " + to.accountNumber
        );


        // Create incoming transaction
        const txIn = record(
            to,
            "TRANSFER_IN",
            body.amount,
            "Transfer from " + from.accountNumber
        );


        const result = {
            from,
            to,
            txOut,
            txIn
        };


        // Cache the successful request
        if (key) {

            idempotencyCache.set(key, {
                payload,
                result
            });

        }

        return result;

    }


    // ----------------------------------------------
    // APPLY SAVINGS INTEREST
    // ----------------------------------------------

    if (
        m === "POST" &&
        /^\/accounts\/[^/]+\/interest$/.test(p)
    ) {

        const number = p.split("/")[2];

        const account = findAcc(number);

        if (!account) {

            throw new ApiError(
                "ACCOUNT_NOT_FOUND",
                "Account not found: " + number,
                "accountNumber",
                404
            );

        }


        if (account.accountType !== "SAVINGS") {

            throw new ApiError(
                "VALIDATION_ERROR",
                "Interest applies only to savings accounts",
                "accountNumber",
                400
            );

        }


        const interest = account.balance * 0.04;

        account.balance += interest;


        const transaction = record(
            account,
            "INTEREST",
            interest,
            "Annual interest @ 4%"
        );


        return {
            account,
            interest,
            transaction
        };

    }


    // ----------------------------------------------
    // HIGH VALUE ACCOUNTS REPORT
    // ----------------------------------------------

    if (m === "GET" && p === "/reports/high-value") {

        const threshold = parseFloat(
            q.get("threshold") || "0"
        );

        return db.accounts
            .filter(account => account.balance >= threshold)
            .sort((a, b) => b.balance - a.balance)
            .map(withCustomer);

    }


    // ----------------------------------------------
    // TOTALS BY ACCOUNT TYPE
    // ----------------------------------------------

    if (m === "GET" && p === "/reports/totals-by-type") {

        return db.accounts.reduce((result, account) => {

            result[account.accountType] =
                (result[account.accountType] || 0) +
                account.balance;

            return result;

        }, {});

    }


    // ----------------------------------------------
    // DEPOSITS BY ACCOUNT TYPE
    // ----------------------------------------------

    if (m === "GET" && p === "/reports/deposits-by-type") {

        const result = {};

        db.transactions
            .filter(transaction => transaction.type === "DEPOSIT")
            .forEach(transaction => {

                const account = findAcc(transaction.accountNumber);

                if (account) {

                    result[account.accountType] =
                        (result[account.accountType] || 0) +
                        transaction.amount;

                }

            });

        return result;

    }


    // ----------------------------------------------
    // TOP TRANSACTIONS
    // ----------------------------------------------

    if (m === "GET" && p === "/reports/top-transactions") {

        const n = parseInt(q.get("n") || "5", 10);

        return [...db.transactions]
            .sort((a, b) => b.amount - a.amount)
            .slice(0, Math.max(0, n));

    }


    // ----------------------------------------------
    // UNKNOWN ROUTE
    // ----------------------------------------------

    throw new ApiError(
        "NOT_IMPLEMENTED",
        `Mock route missing: ${method} ${path}`,
        null,
        501
    );

}


// --------------------------------------------------
// VALIDATE TRANSACTION AMOUNT
// --------------------------------------------------

function validateAmount(amount) {

    if (
        typeof amount !== "number" ||
        !Number.isFinite(amount) ||
        amount <= 0
    ) {

        throw new ApiError(
            "INVALID_AMOUNT",
            "Amount must be positive",
            "amount",
            400
        );

    }


    if (Math.round(amount * 100) !== amount * 100) {

        throw new ApiError(
            "INVALID_AMOUNT",
            "Amount can have at most 2 decimal places",
            "amount",
            400
        );

    }

}


// --------------------------------------------------
// RECORD A TRANSACTION
// --------------------------------------------------

function record(account, type, amount, description) {

    const transaction = {

        id: MOCK_DB.nextTxId++,

        accountNumber: account.accountNumber,

        type,

        amount,

        balanceAfter: account.balance,

        description,

        createdAt: new Date().toISOString()

    };


    MOCK_DB.transactions.push(transaction);

    return transaction;

}


// --------------------------------------------------
// ATTACH CUSTOMER INFORMATION TO ACCOUNT
// --------------------------------------------------

function withCustomer(account) {

    const customer = MOCK_DB.customers.find(
        customer => customer.id === account.customerId
    );

    return {

        ...account,

        customerName: customer ? customer.name : "?",

        customerEmail: customer ? customer.email : "?"

    };

}


// --------------------------------------------------
// HTTP API ROUTER
// Used for future Spring Boot integration
// --------------------------------------------------

async function httpRequest(method, path, body, headers) {

    let response;

    const token = sessionStore.getToken() || localStorage.getItem("BANK_TOKEN");

    try {

        response = await fetch(API_BASE + path, {

            method,

            headers: {

                "Content-Type": "application/json",

                ...(token ? { Authorization: `Bearer ${token}` } : {}),

                ...(headers || {})

            },

            body: body ? JSON.stringify(body) : undefined

        });

    } catch (error) {

        throw new ApiError(
            "NETWORK_ERROR",
            "Cannot reach server",
            null,
            0
        );

    }


    let data = {};

    try {

        data = await response.json();

    } catch (error) {

        // Response did not contain JSON.

    }


    if (response.status === 401) {
        sessionStore.clear();
        localStorage.removeItem("BANK_TOKEN");
        localStorage.removeItem("BANK_CUSTOMER");
        if (!path.startsWith("/auth/login") && !path.startsWith("/auth/register")) {
            if (!location.pathname.endsWith("/index.html") && location.pathname !== "/") {
                location.href = "index.html";
            }
        }
        throw new ApiError("UNAUTHORIZED", "Please sign in again", null, 401);
    }

    if (!response.ok) {

        throw new ApiError(

            data.code || ("HTTP_" + response.status),

            data.message || response.statusText,

            data.field,

            response.status

        );

    }


    return data;

}


// --------------------------------------------------
// REQUEST DISPATCHER AND DEBUG LOGGING
// --------------------------------------------------

function request(method, path, body, headers) {

    const debug =
        API_MODE !== "mock" ||
        localStorage.getItem("API_DEBUG");


    if (debug) {

        console.log(
            `[api:${API_MODE}] → ${method} ${path}`,
            body || ""
        );

    }


    const promise =
        API_MODE === "mock"

            ? Promise.resolve().then(
                () => mockRequest(method, path, body, headers)
            )

            : httpRequest(method, path, body, headers);


    return promise.then(result => {

        if (debug) {

            console.log(
                `[api:${API_MODE}] ← ${method} ${path}`,
                result
            );

        }

        return result;

    });

}


// --------------------------------------------------
// PUBLIC API METHODS
// --------------------------------------------------

export const api = {

    mode: API_MODE,

    ApiError,


    // Authentication
    auth: {

        login: (email, password) =>

            request("POST", "/auth/login", {

                email,

                password

            }),


        register: (name, email, password, id) =>

            request("POST", "/auth/register", {

                id: id || ("C" + String(Date.now()).slice(-8)),

                name,

                email,

                password

            }),


        logout: () =>

            request("POST", "/auth/logout", {}),


        me: () =>

            request("GET", "/auth/me")

    },


    // Account operations
    accounts: {

        list: async () =>

            listItems(await request("GET", "/accounts")),


        listPaged: ({
            page = 0,
            size = 20,
            type = "",
            customerId = "",
            minBalance = "",
            search = "",
            sort = ""
        } = {}) => {

            const q = new URLSearchParams();
            q.set("page", page);
            q.set("size", size);
            if (type) q.set("type", type);
            if (customerId) q.set("customerId", customerId);
            if (minBalance !== "") q.set("minBalance", minBalance);
            if (search) q.set("search", search);
            if (sort) q.set("sort", sort);

            return request("GET", `/accounts?${q}`);

        },


        create: payload => {

            const body = { ...payload };
            if (!body.customer) {
                const stored = JSON.parse(localStorage.getItem("BANK_CUSTOMER") || "null");
                if (stored) {
                    body.customer = {
                        id: stored.id,
                        name: stored.name,
                        email: stored.email
                    };
                }
            }

            return request("POST", "/accounts", body);

        },


        get: number =>

            request(
                "GET",
                `/accounts/${encodeURIComponent(number)}`
            ),


        transactions: async number =>

            listItems(await request(
                "GET",
                `/accounts/${encodeURIComponent(number)}/transactions`
            )),


        patch: (number, payload) =>

            request(
                "PATCH",
                `/accounts/${encodeURIComponent(number)}`,
                payload
            ),


        remove: number =>

            request(
                "DELETE",
                `/accounts/${encodeURIComponent(number)}`
            ),


        applyInterest: number =>

            request(
                "POST",
                `/accounts/${encodeURIComponent(number)}/interest`,
                {}
            )

    },


    // Transaction operations
    transactions: {

        deposit: (accountNumber, amount) =>

            request("POST", "/transactions/deposit", {

                accountNumber,

                amount

            }),


        withdraw: (accountNumber, amount) =>

            request("POST", "/transactions/withdraw", {

                accountNumber,

                amount

            }),


        transfer: (fromAccount, toAccount, amount, idemKey) =>

            request(

                "POST",

                "/transactions/transfer",

                {

                    fromAccount,

                    toAccount,

                    amount

                },

                idemKey
                    ? { "Idempotency-Key": idemKey }
                    : undefined

            )

    },


    // Reports
    reports: {

        highValue: threshold =>

            request(
                "GET",
                `/reports/high-value?threshold=${encodeURIComponent(threshold)}`
            ),


        totalsByType: () =>

            request("GET", "/reports/totals-by-type"),


        depositsByType: () =>

            request("GET", "/reports/deposits-by-type"),


        topTransactions: n =>

            request(
                "GET",
                `/reports/top-transactions?n=${n || 5}`
            )

    }

};


// Default export
export default api;
