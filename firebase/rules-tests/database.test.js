// Realtime Database rules (../database.rules.json): the canvas and its lock, cursors, chat, and
// Guess the drawing. Writes mirror CanvasNetworkServiceImpl, RoomNetworkServiceImpl and
// GameNetworkServiceImpl in core/network.
import { after, before, beforeEach, describe, test } from 'node:test';
import { assertFails, assertSucceeds } from '@firebase/rules-unit-testing';
import { createTestEnv } from './setup.js';

let env;
before(async () => { env = await createTestEnv(); });
after(async () => { await env.cleanup(); });
beforeEach(async () => { await env.clearDatabase(); });

const rtdb = (uid) => (uid ? env.authenticatedContext(uid) : env.unauthenticatedContext()).database();

async function seed(path, value) {
  await env.withSecurityRulesDisabled((ctx) => ctx.database().ref(path).set(value));
}

const stroke = (userId) => ({ id: 'p1', roomId: 'r1', userId, color: -16777216, strokeWidth: 5, isDeleted: false });

describe('canvas', () => {
  test('the creator sets up a new room\'s canvas (creatorId and the lock)', async () => {
    await assertSucceeds(rtdb('alice').ref('canvas/r1').update({ creatorId: 'alice', isLocked: false }));
  });

  test('in an unlocked room anyone signed in can draw, undo and read', async () => {
    await seed('canvas/r1', { creatorId: 'alice', isLocked: false });
    await assertSucceeds(rtdb('bob').ref('canvas/r1/paths/p1').set(stroke('bob')));
    await assertSucceeds(rtdb('bob').ref('canvas/r1/paths/p1/isDeleted').set(true));
    await assertSucceeds(rtdb('bob').ref('canvas/r1/actions/a1').set({ id: 'a1', userId: 'bob', undone: false }));
    await assertSucceeds(rtdb('bob').ref('canvas/r1').once('value'));
  });

  test('in a locked room only the creator can draw', async () => {
    await seed('canvas/r1', { creatorId: 'alice', isLocked: true });
    await assertFails(rtdb('bob').ref('canvas/r1/paths/p1').set(stroke('bob')));
    await assertFails(rtdb('bob').ref('canvas/r1/isLocked').set(false));
    await assertSucceeds(rtdb('alice').ref('canvas/r1/paths/p1').set(stroke('alice')));
    await assertSucceeds(rtdb('alice').ref('canvas/r1/isLocked').set(false));
  });

  test('nobody signed out can read or draw', async () => {
    await seed('canvas/r1', { creatorId: 'alice', isLocked: false });
    await assertFails(rtdb(null).ref('canvas/r1').once('value'));
    await assertFails(rtdb(null).ref('canvas/r1/paths/p1').set(stroke('x')));
  });
});

describe('cursors', () => {
  test('a user moves and removes only their own cursor', async () => {
    await assertSucceeds(rtdb('bob').ref('cursors/r1/bob').set({ userId: 'bob', x: 10, y: 20 }));
    await assertSucceeds(rtdb('bob').ref('cursors/r1/bob').remove());
    await assertFails(rtdb('bob').ref('cursors/r1/alice').set({ userId: 'alice', x: 0, y: 0 }));
  });

  test('anyone signed in can see a room\'s cursors', async () => {
    await seed('cursors/r1/alice', { userId: 'alice', x: 1, y: 2 });
    await assertSucceeds(rtdb('bob').ref('cursors/r1').once('value'));
    await assertFails(rtdb(null).ref('cursors/r1').once('value'));
  });
});

describe('chat', () => {
  test('anyone signed in can send and read messages; signed out can\'t', async () => {
    await assertSucceeds(rtdb('bob').ref('chat/r1/m1').set({ id: 'm1', userId: 'bob', message: 'hi' }));
    await assertSucceeds(rtdb('carol').ref('chat/r1').once('value'));
    await assertFails(rtdb(null).ref('chat/r1/m2').set({ id: 'm2', message: 'hi' }));
    await assertFails(rtdb(null).ref('chat/r1').once('value'));
  });
});

describe('Guess the drawing', () => {
  const game = (overrides = {}) => ({
    status: 'CHOOSING',
    turn: 0,
    totalTurns: 2,
    players: ['bob', 'carol'],
    drawerId: 'bob',
    drawers: { t0: 'bob' },
    ...overrides,
  });

  beforeEach(async () => { await seed('canvas/r1', { creatorId: 'alice', isLocked: false }); });

  test('the host starts, moves on and ends the game', async () => {
    await assertSucceeds(rtdb('alice').ref('games/r1').set(game()));
    await assertSucceeds(rtdb('alice').ref('games/r1').update({ status: 'ROUND_OVER' }));
    await assertSucceeds(rtdb('alice').ref('games/r1').remove());
  });

  test('the drawer writes their word choice and the reveal', async () => {
    await seed('games/r1', game());
    await assertSucceeds(rtdb('bob').ref('games/r1').update({ status: 'DRAWING', wordHash: 'abc', wordPattern: '_ _ _' }));
    await assertSucceeds(rtdb('bob').ref('games/r1/revealedWord').set('cat'));
  });

  test('a guesser can\'t start a game or change it', async () => {
    await assertFails(rtdb('carol').ref('games/r1').set(game({ drawerId: 'carol' })));
    await seed('games/r1', game());
    await assertFails(rtdb('carol').ref('games/r1/status').set('FINISHED'));
    await assertFails(rtdb('carol').ref('games/r1/revealedWord').set('cat'));
  });

  test('a guesser writes their own correct guess once, as a time', async () => {
    await seed('games/r1', game({ status: 'DRAWING' }));
    const guess = rtdb('carol').ref('games/r1/guesses/t0/carol');
    await assertFails(guess.set('cat'));
    await assertSucceeds(guess.set(1734700000000));
    await assertFails(guess.set(1734700005000));
    await assertFails(rtdb('carol').ref('games/r1/guesses/t0/dave').set(1734700000000));
  });

  test('everyone signed in can watch the game', async () => {
    await seed('games/r1', game());
    await assertSucceeds(rtdb('carol').ref('games/r1').once('value'));
    await assertFails(rtdb(null).ref('games/r1').once('value'));
  });
});
