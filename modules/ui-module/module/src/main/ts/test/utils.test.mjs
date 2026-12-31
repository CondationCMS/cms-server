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
        removeEventListener: type => { delete listeners[type]; },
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

test('session replacement in another tab protects edits until the editor is visible', async () => {
    const {observeSessionChanges, checkResponse} = await import(moduleUrl + '#tabs');
    const listeners = {};
    const messages = [];
    const channels = new Map();
    globalThis.document = {
        visibilityState: 'hidden',
        addEventListener: (type, handler) => { listeners[type] = handler; },
        removeEventListener: type => { delete listeners[type]; }
    };
    globalThis.window = {
        manager: {baseUrl: '/de/manager'},
        BroadcastChannel: class {
            constructor(name) { channels.set(name, this); }
            postMessage(data) { messages.push(data); }
        },
        confirm: text => { messages.push(text); return false; },
        addEventListener: (type, handler) => { listeners[type] = handler; }
    };
    const notifyLogout = observeSessionChanges();
    const channel = channels.get('cms-session:/de/manager');
    assert.ok(channel);
    notifyLogout();
    assert.deepEqual(messages, ['logout']);
    channel.onmessage({data: 'login'});
    assert.equal(typeof listeners.beforeunload, 'function');
    assert.equal(messages.length, 1);
    document.visibilityState = 'visible';
    listeners.visibilitychange();
    assert.match(messages[1], /changed.*unsaved/);
    channel.onmessage({data: 'logout'});
    assert.throws(() => checkResponse(new Response(null, {status: 401})));
    assert.equal(messages.length, 2);
});

test('stale CSRF triggers the warning without a channel, ordinary forbidden responses do not', async () => {
    const {observeSessionChanges, checkResponse} = await import(moduleUrl + '#csrf');
    const messages = [];
    globalThis.document = {visibilityState: 'visible', removeEventListener() {}};
    globalThis.window = {
        confirm: text => { messages.push(text); return false; },
        addEventListener() {}
    };
    observeSessionChanges()();
    assert.throws(() => checkResponse(new Response(null, {status: 403})), /forbidden/);
    assert.deepEqual(messages, []);
    const response = new Response(null, {status: 403, headers: {'X-CSRF-Invalid': 'true'}});
    assert.throws(() => checkResponse(response), /unavailable/);
    assert.match(messages[0], /changed.*unsaved/);
    assert.throws(() => checkResponse(response), /unavailable/);
    assert.equal(messages.length, 1);
});
