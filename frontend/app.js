import { createLedger, settlePayment, encryptPayment, decryptPayment } from './payment.js';

const $ = id => document.getElementById(id);
const money = paise => new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR' }).format(paise / 100);
const wait = ms => new Promise(resolve => setTimeout(resolve, ms));
let ledger = createLedger();
let lastPacket = null;
let busy = false;

function render() {
    $('balances').replaceChildren(...Object.entries(ledger.balances).map(([name, balance]) => {
        const card = document.createElement('div');
        card.className = 'balance';
        const label = document.createElement('span');
        label.textContent = name[0].toUpperCase() + name.slice(1);
        const value = document.createElement('strong');
        value.textContent = money(balance);
        card.append(label, value);
        return card;
    }));
    $('history').replaceChildren(...ledger.history.map(payment => {
        const row = document.createElement('tr');
        for (const value of [payment.receiver, money(payment.amount), payment.status]) {
            row.insertCell().textContent = value;
        }
        return row;
    }));
    $('send').disabled = busy;
    $('reset').disabled = busy;
    $('replay').disabled = busy || !lastPacket;
}

function showStage(stage) {
    document.querySelectorAll('#journey li').forEach((item, index) => {
        item.classList.toggle('done', index < stage);
    });
}

$('payment').addEventListener('submit', async event => {
    event.preventDefault();
    if (busy) return;
    const amount = Math.round(Number($('amount').value) * 100);
    if (!Number.isSafeInteger(amount) || amount <= 0 || amount > ledger.balances.alice) {
        $('status').textContent = 'Enter a valid amount within your balance.';
        return;
    }
    busy = true;
    render();
    showStage(1);
    try {
        const payment = { id: crypto.randomUUID(), sender: 'alice', receiver: $('receiver').value, amount };
        $('status').textContent = 'Encrypting payment…';
        const packet = await encryptPayment(payment);
        showStage(2);
        await wait(500);
        $('status').textContent = 'Forwarding through nearby devices…';
        showStage(3);
        await wait(700);
        $('status').textContent = 'Bridge connected. Verifying payment…';
        showStage(4);
        await wait(500);
        const result = settlePayment(ledger, await decryptPayment(packet));
        lastPacket = packet;
        if (result === 'SETTLED') showStage(5);
        $('status').textContent = result === 'SETTLED' ? 'Payment settled successfully.' : result;
    } catch (error) {
        $('status').textContent = 'Payment failed: ' + error.message;
    } finally {
        busy = false;
        render();
    }
});

$('replay').addEventListener('click', async () => {
    if (busy || !lastPacket) return;
    busy = true;
    render();
    try {
        const result = settlePayment(ledger, await decryptPayment(lastPacket));
        $('status').textContent = result === 'DUPLICATE_DROPPED' ? 'Duplicate blocked. Balances are unchanged.' : result;
    } catch (error) {
        $('status').textContent = error.message;
    } finally {
        busy = false;
        render();
    }
});

$('reset').addEventListener('click', () => {
    ledger = createLedger();
    lastPacket = null;
    showStage(0);
    $('status').textContent = 'Ready to send.';
    render();
});
render();
