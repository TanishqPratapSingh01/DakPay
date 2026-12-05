import test from 'node:test';
import assert from 'node:assert/strict';
import { createLedger, settlePayment, encryptPayment, decryptPayment } from './payment.js';
const payment = { id: 'demo-1', sender: 'alice', receiver: 'bob', amount: 50000 };
test('settlement and duplicate delivery', () => {
    const ledger = createLedger();
    assert.equal(settlePayment(ledger, payment), 'SETTLED');
    assert.equal(settlePayment(ledger, payment), 'DUPLICATE_DROPPED');
    assert.equal(ledger.balances.alice, 450000);
    assert.equal(ledger.balances.bob, 150000);
});
test('insufficient funds', () => {
    const ledger = createLedger();
    assert.equal(settlePayment(ledger, {...payment, amount: 999999}), 'INVALID');
    assert.equal(ledger.balances.alice, 500000);
});
test('encryption and tamper detection', async () => {
    const packet = await encryptPayment(payment);
    assert.deepEqual(await decryptPayment(packet), payment);
    new Uint8Array(packet.ciphertext)[0] ^= 1;
    await assert.rejects(decryptPayment(packet));
});
