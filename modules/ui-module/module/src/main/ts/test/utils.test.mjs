import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';
import test from 'node:test';

const source = await readFile(new URL(
	'../../resources/manager/js/modules/utils.js',
	import.meta.url
));
const moduleUrl = `data:text/javascript;base64,${source.toString('base64')}`;
const {uuid} = await import(moduleUrl);

test('uses crypto.randomUUID when the browser provides it', () => {
	const expected = '7cf9ab7b-4866-4e8a-aac1-f3f337d35a85';
	globalThis.window = {
		crypto: {
			randomUUID: () => expected,
			getRandomValues: () => {
				throw new Error('fallback must not be used');
			}
		}
	};

	assert.equal(uuid(), expected);
});

test('creates an RFC 4122 UUID v4 with getRandomValues as fallback', () => {
	globalThis.window = {
		crypto: {
			getRandomValues: bytes => {
				bytes.forEach((_, index) => bytes[index] = index);
				return bytes;
			}
		}
	};

	assert.equal(uuid(), '00010203-0405-4607-8809-0a0b0c0d0e0f');
});

test('only visible trusted editor activity extends the session and expiry never replays input', async () => {
    const {observeActivity, checkSession} = await import(moduleUrl);
    const listeners = {};
    let touches = 0, prompts = 0, now = 0;
    globalThis.performance = {now: () => now};
    globalThis.document = {
        visibilityState: 'hidden',
        addEventListener: (type, handler) => { listeners[type] = handler; }
    };
    globalThis.window = {
        confirm: () => { prompts++; return false; },
        addEventListener: (type, handler) => { listeners[type] = handler; }
    };
    observeActivity(() => touches++);
    listeners.input({isTrusted: true});
    document.visibilityState = 'visible';
    listeners.input({isTrusted: false});
    assert.equal(touches, 0);
    listeners.keydown({isTrusted: true});
    listeners.input({isTrusted: true});
    assert.equal(touches, 1);
    now = 30000;
    listeners.input({isTrusted: true});
    assert.equal(touches, 2);
    assert.throws(() => checkSession(403), /forbidden/);
    assert.equal(prompts, 0);
    now = 60000;
    listeners.input({isTrusted: true});
    assert.equal(touches, 3);
    assert.throws(() => checkSession(401));
    assert.throws(() => checkSession(403));
    assert.equal(prompts, 1);
    assert.equal(typeof listeners.beforeunload, 'function');
    let prevented = false;
    listeners.beforeunload({preventDefault: () => { prevented = true; }});
    assert.equal(prevented, true);
    now = 90000;
    listeners.input({isTrusted: true});
    assert.equal(touches, 3);
});
