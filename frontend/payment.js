export function createLedger() {
    // Store money in paise to avoid floating-point balance errors.
    return { balances: { alice: 500000, bob: 100000, carol: 250000, dave: 50000 }, seen: new Set(), history: [] };
}

export function settlePayment(ledger, payment) {
    const { id, sender, receiver, amount } = payment;
    let status;
    if (ledger.seen.has(id)) {
        status = 'DUPLICATE_DROPPED';
    } else if (!id || !Object.hasOwn(ledger.balances, sender) || !Object.hasOwn(ledger.balances, receiver) || sender === receiver || !Number.isSafeInteger(amount) || amount <= 0 || amount > ledger.balances[sender]) {
        status = 'INVALID';
    } else {
        ledger.balances[sender] -= amount;
        ledger.balances[receiver] += amount;
        ledger.seen.add(id);
        status = 'SETTLED';
    }
    ledger.history.unshift({ receiver, amount, status });
    return status;
}

export async function encryptPayment(payment) {
    const key = await crypto.subtle.generateKey({ name: 'AES-GCM', length: 256 }, false, ['encrypt', 'decrypt']);
    const iv = crypto.getRandomValues(new Uint8Array(12));
    const data = new TextEncoder().encode(JSON.stringify(payment));
    const ciphertext = await crypto.subtle.encrypt({ name: 'AES-GCM', iv }, key, data);
    // The key stays in this browser demo; this is not a real key exchange.
    return { key, iv, ciphertext };
}

export async function decryptPayment(packet) {
    const data = await crypto.subtle.decrypt({ name: 'AES-GCM', iv: packet.iv }, packet.key, packet.ciphertext);
    return JSON.parse(new TextDecoder().decode(data));
}
