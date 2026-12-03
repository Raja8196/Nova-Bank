const byId = id => document.getElementById(id);
const transferForm = byId("transfer");
const money = new Intl.NumberFormat("en-IN", { style: "currency", currency: "INR" });
let account;
let pending;
let nextBeforeId;
let busy = false;

function showStatus(message, error = false) {
    const status = byId("status");
    status.textContent = message;
    status.classList.toggle("error", error);
    status.hidden = !message;
}

async function api(path, { method = "GET", data, form = false } = {}) {
    const headers = { Accept: "application/json" };
    if (method !== "GET") {
        const csrf = await api("/api/csrf");
        headers[csrf.header] = csrf.token;
    }
    if (data && !form) {
        headers["Content-Type"] = "application/json";
    }
    const response = await fetch(path, {
        method,
        headers,
        cache: "no-store",
        body: form ? new URLSearchParams(data) : JSON.stringify(data)
    });
    if (!response.ok) {
        const body = await response.json().catch(() => ({}));
        const message = body.message || (response.status === 401 ? "Sign in to continue."
            : response.status === 403 ? "The session could not verify this request. Try again."
            : "The request could not be completed.");
        const error = new Error(message);
        error.status = response.status;
        throw error;
    }
    return response.status === 204 || response.status === 201 ? null : response.json();
}

function renderAccount(details) {
    account = details;
    byId("greeting").textContent = "Hello, " + account.displayName;
    byId("balance").textContent = money.format(account.balance);
    byId("account-number").textContent = account.accountNumber;
    byId("profile").elements.displayName.value = account.displayName;
}

function pendingKey() {
    return "nova-transfer:" + account.accountNumber;
}

function showPendingTransfer() {
    const fields = transferForm.elements;
    if (pending) {
        fields.recipientAccount.value = pending.recipientAccount;
        fields.amount.value = pending.amount;
    }
    fields.recipientAccount.readOnly = Boolean(pending);
    fields.amount.readOnly = Boolean(pending);
    transferForm.querySelector("button").textContent = pending ? "Retry transfer" : "Send demo funds";
}

function clearPendingTransfer() {
    sessionStorage.removeItem(pendingKey());
    pending = null;
    showPendingTransfer();
}

async function loadHistory(reset = true) {
    const query = reset ? "" : "?beforeId=" + encodeURIComponent(nextBeforeId);
    const page = await api("/api/transfers" + query);
    const history = byId("history");
    if (reset) history.replaceChildren();
    for (const transaction of page.items) {
        const row = history.insertRow();
        const values = [
            new Date(transaction.createdAt).toLocaleString(),
            transaction.direction === "SENT" ? "Sent" : "Received",
            transaction.otherAccount,
            money.format(transaction.amount)
        ];
        for (const value of values) row.insertCell().textContent = value;
    }
    nextBeforeId = page.nextBeforeId;
    byId("history-table").hidden = !history.rows.length;
    byId("empty-history").hidden = Boolean(history.rows.length);
    byId("more").hidden = !nextBeforeId;
}

function displaySignedOut() {
    account = null;
    pending = null;
    transferForm.reset();
    showPendingTransfer();
    byId("welcome").hidden = false;
    byId("dashboard").hidden = true;
    byId("logout").hidden = true;
}

async function openDashboard() {
    renderAccount(await api("/api/account"));
    pending = JSON.parse(sessionStorage.getItem(pendingKey()));
    showPendingTransfer();
    byId("welcome").hidden = true;
    byId("dashboard").hidden = false;
    byId("logout").hidden = false;
    await loadHistory();
    if (pending) showStatus("A transfer is awaiting confirmation. Retry to check its result.");
}

async function runAction(button, action) {
    if (busy) return;
    busy = true;
    button.disabled = true;
    showStatus("");
    try {
        await action();
    } catch (error) {
        if (error.status === 401 && account) displaySignedOut();
        showStatus(error.message, true);
    } finally {
        button.disabled = false;
        busy = false;
    }
}

function bindForm(id, action) {
    byId(id).addEventListener("submit", event => {
        event.preventDefault();
        const form = event.currentTarget;
        runAction(form.querySelector("button"),
            () => action(Object.fromEntries(new FormData(form)), form));
    });
}

bindForm("register", async (data, form) => {
    await api("/api/register", { method: "POST", data });
    form.reset();
    byId("login").elements.email.value = data.email;
    byId("login").elements.password.focus();
    showStatus("Account created with ₹10,000.00 in demo funds. Sign in to continue.");
});

bindForm("login", async (data, form) => {
    try {
        await api("/api/login", { method: "POST", data, form: true });
    } catch (error) {
        if (error.status === 401) error.message = "Email or password is incorrect.";
        throw error;
    }
    form.reset();
    await openDashboard();
});

bindForm("profile", async data => {
    renderAccount(await api("/api/account", { method: "PATCH", data }));
    showStatus("Display name saved.");
});

bindForm("transfer", async (data, form) => {
    if (!pending) {
        pending = { ...data, requestId: crypto.randomUUID() };
        sessionStorage.setItem(pendingKey(), JSON.stringify(pending));
        showPendingTransfer();
    }

    let receipt;
    try {
        receipt = await api("/api/transfers", { method: "POST", data: pending });
    } catch (error) {
        if ([400, 404, 409].includes(error.status)) {
            clearPendingTransfer();
        } else if (error.status !== 401) {
            error.message = "Transfer unconfirmed. Use Retry transfer to check without sending twice.";
        }
        throw error;
    }

    clearPendingTransfer();
    form.reset();
    const confirmation = "Transfer #" + receipt.id + " complete.";
    try {
        renderAccount(await api("/api/account"));
        await loadHistory();
        showStatus(confirmation);
    } catch {
        showStatus(confirmation + " Refresh the page to reload the balance and history.");
    }
});

byId("more").addEventListener("click", event => {
    runAction(event.currentTarget, () => loadHistory(false));
});

byId("logout").addEventListener("click", event => {
    runAction(event.currentTarget, async () => {
        await api("/api/logout", { method: "POST" });
        displaySignedOut();
        showStatus("Signed out.");
    });
});

openDashboard().catch(error => {
    if (error.status !== 401) showStatus(error.message, true);
});
