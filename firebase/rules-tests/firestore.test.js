// Firestore rules (../firestore.rules): profiles, block lists, reports, rooms and participants.
// Writes mirror what the app sends (core/network's UserNetworkServiceImpl, RoomNetworkServiceImpl
// and ModerationNetworkServiceImpl).
import { after, before, beforeEach, describe, test } from 'node:test';
import { assertFails, assertSucceeds } from '@firebase/rules-unit-testing';
import { createTestEnv } from './setup.js';

let env;
before(async () => { env = await createTestEnv(); });
after(async () => { await env.cleanup(); });
beforeEach(async () => { await env.clearFirestore(); });

const db = (uid) => (uid ? env.authenticatedContext(uid) : env.unauthenticatedContext()).firestore();

// Puts a document in place without going through the rules.
async function seed(path, data) {
  await env.withSecurityRulesDisabled((ctx) => ctx.firestore().doc(path).set(data));
}

const room = (overrides = {}) => ({
  id: 'r1',
  code: 'K7MP2QX9R',
  creatorId: 'alice',
  creatorName: 'Alice',
  participantIds: ['alice'],
  maxParticipants: 5,
  isActive: true,
  isLocked: false,
  ...overrides,
});

describe('users', () => {
  test('a signed-in user can read anyone\'s profile', async () => {
    await seed('users/bob', { id: 'bob', displayName: 'Bob' });
    await assertSucceeds(db('alice').doc('users/bob').get());
  });

  test('nobody signed out can read a profile', async () => {
    await seed('users/bob', { id: 'bob', displayName: 'Bob' });
    await assertFails(db(null).doc('users/bob').get());
  });

  test('a user can write their own profile only', async () => {
    await assertSucceeds(db('alice').doc('users/alice').set({ id: 'alice', displayName: 'Alice' }));
    await assertFails(db('alice').doc('users/bob').set({ id: 'bob', displayName: 'Not Bob' }));
  });
});

describe('block lists', () => {
  test('a user can block, list and unblock on their own list', async () => {
    const mine = db('alice');
    await assertSucceeds(mine.doc('users/alice/blocked/bob').set({ blockedAt: 1 }));
    await assertSucceeds(mine.collection('users/alice/blocked').get());
    await assertSucceeds(mine.doc('users/alice/blocked/bob').delete());
  });

  test('nobody else can read or change someone\'s block list', async () => {
    await seed('users/alice/blocked/bob', { blockedAt: 1 });
    await assertFails(db('bob').doc('users/alice/blocked/bob').get());
    await assertFails(db('bob').collection('users/alice/blocked').get());
    await assertFails(db('bob').doc('users/alice/blocked/bob').delete());
    await assertFails(db('bob').doc('users/alice/blocked/carol').set({ blockedAt: 1 }));
  });
});

describe('reports', () => {
  const report = (overrides = {}) => ({
    reporterId: 'alice',
    reportedUserId: 'bob',
    roomId: 'r1',
    reason: 'SPAM',
    details: 'Keeps scribbling over everything',
    ...overrides,
  });

  test('a user can report someone else', async () => {
    await assertSucceeds(db('alice').collection('reports').add(report()));
  });

  test('every reason the app offers is accepted', async () => {
    for (const reason of ['SPAM', 'HARASSMENT', 'INAPPROPRIATE_DRAWING', 'INAPPROPRIATE_MESSAGE', 'OTHER']) {
      await assertSucceeds(db('alice').collection('reports').add(report({ reason })));
    }
  });

  test('a report must come from the signed-in user and be about someone else', async () => {
    await assertFails(db('alice').collection('reports').add(report({ reporterId: 'carol' })));
    await assertFails(db('alice').collection('reports').add(report({ reportedUserId: 'alice' })));
    await assertFails(db(null).collection('reports').add(report()));
  });

  test('an unknown reason or details over 500 characters are refused', async () => {
    await assertFails(db('alice').collection('reports').add(report({ reason: 'BORED' })));
    await assertFails(db('alice').collection('reports').add(report({ details: 'x'.repeat(501) })));
    await assertSucceeds(db('alice').collection('reports').add(report({ details: 'x'.repeat(500) })));
  });

  test('nobody can read, change or delete a report from the app', async () => {
    await seed('reports/rep1', report());
    await assertFails(db('alice').doc('reports/rep1').get());
    await assertFails(db('bob').collection('reports').get());
    await assertFails(db('alice').doc('reports/rep1').update({ details: 'changed' }));
    await assertFails(db('alice').doc('reports/rep1').delete());
  });
});

// What RoomNetworkServiceImpl.createRoom's transaction writes: the code's claim and the room, together.
function createRoom(firestore, roomId, data, claim = { roomId, creatorId: data.creatorId }) {
  const batch = firestore.batch();
  batch.set(firestore.doc(`roomCodes/${data.code}`), claim);
  batch.set(firestore.doc(`rooms/${roomId}`), data);
  return batch.commit();
}

describe('room codes', () => {
  test('a room can\'t be created without claiming its code', async () => {
    await assertFails(db('alice').doc('rooms/r1').set(room()));
  });

  test('a code that is already claimed can\'t be used again', async () => {
    await assertSucceeds(createRoom(db('alice'), 'r1', room()));
    await assertFails(createRoom(db('bob'), 'r2', room({ id: 'r2', creatorId: 'bob' })));
    await assertFails(db('bob').doc('rooms/r2').set(room({ id: 'r2', creatorId: 'bob' })));
  });

  test('a claim can\'t be overwritten, moved or deleted, even by its owner', async () => {
    await assertSucceeds(createRoom(db('alice'), 'r1', room()));
    await assertFails(db('bob').doc('roomCodes/K7MP2QX9R').set({ roomId: 'r2', creatorId: 'bob' }));
    await assertFails(db('alice').doc('roomCodes/K7MP2QX9R').set({ roomId: 'r9', creatorId: 'alice' }));
    await assertFails(db('alice').doc('roomCodes/K7MP2QX9R').delete());
  });

  test('a claim must name its own room, with that code, for the signed-in creator', async () => {
    // Claiming for someone else, or for a room with another code, or with extra fields.
    await assertFails(createRoom(db('alice'), 'r1', room(), { roomId: 'r1', creatorId: 'bob' }));
    await assertFails(createRoom(db('alice'), 'r1', room(), { roomId: 'r2', creatorId: 'alice' }));
    await assertFails(createRoom(db('alice'), 'r1', room(), { roomId: 'r1', creatorId: 'alice', extra: 1 }));
    // A bare claim with no room to go with it.
    await assertFails(db('alice').doc('roomCodes/AAAAAAAAA').set({ roomId: 'nope', creatorId: 'alice' }));
  });

  test('anyone signed in can check whether a code is taken; nobody can list them all', async () => {
    await assertSucceeds(createRoom(db('alice'), 'r1', room()));
    await assertSucceeds(db('bob').doc('roomCodes/K7MP2QX9R').get());
    await assertSucceeds(db('bob').doc('roomCodes/UNUSED234').get());
    await assertFails(db('bob').collection('roomCodes').get());
    await assertFails(db(null).doc('roomCodes/K7MP2QX9R').get());
  });
});

describe('rooms', () => {
  test('a signed-in user can create a room and anyone signed in can read it', async () => {
    await assertSucceeds(createRoom(db('alice'), 'r1', room()));
    await assertSucceeds(db('bob').doc('rooms/r1').get());
    await assertSucceeds(db('bob').collection('rooms').where('code', '==', 'K7MP2QX9R').get());
    await assertFails(db(null).doc('rooms/r1').get());
  });

  test('the creator can change anything: lock, end, delete', async () => {
    await seed('rooms/r1', room());
    await assertSucceeds(db('alice').doc('rooms/r1').update({ isLocked: true }));
    await assertSucceeds(db('alice').doc('rooms/r1').update({ isActive: false }));
    await assertSucceeds(db('alice').doc('rooms/r1').delete());
  });

  test('someone else can join an open room by adding only themselves', async () => {
    await seed('rooms/r1', room());
    await assertSucceeds(db('bob').doc('rooms/r1').update({ participantIds: ['alice', 'bob'] }));
  });

  test('joining twice changes nothing and is allowed', async () => {
    await seed('rooms/r1', room({ participantIds: ['alice', 'bob'] }));
    await assertSucceeds(db('bob').doc('rooms/r1').update({ participantIds: ['alice', 'bob'] }));
  });

  test('nobody can join a locked, ended or full room', async () => {
    await seed('rooms/locked', room({ isLocked: true }));
    await assertFails(db('bob').doc('rooms/locked').update({ participantIds: ['alice', 'bob'] }));

    await seed('rooms/ended', room({ isActive: false }));
    await assertFails(db('bob').doc('rooms/ended').update({ participantIds: ['alice', 'bob'] }));

    await seed('rooms/full', room({ maxParticipants: 2, participantIds: ['alice', 'carol'] }));
    await assertFails(db('bob').doc('rooms/full').update({ participantIds: ['alice', 'carol', 'bob'] }));
  });

  test('a joiner can\'t add someone else, remove someone, or change other fields', async () => {
    await seed('rooms/r1', room({ participantIds: ['alice', 'carol'] }));
    const bob = db('bob');
    await assertFails(bob.doc('rooms/r1').update({ participantIds: ['alice', 'carol', 'dave'] }));
    await assertFails(bob.doc('rooms/r1').update({ participantIds: ['alice', 'bob'] }));
    await assertFails(bob.doc('rooms/r1').update({ participantIds: ['alice', 'carol', 'bob'], maxParticipants: 10 }));
    await assertFails(bob.doc('rooms/r1').update({ isLocked: true }));
    await assertFails(bob.doc('rooms/r1').delete());
  });

  test('a participant can leave by removing only themselves, even from a locked room', async () => {
    await seed('rooms/r1', room({ participantIds: ['alice', 'bob', 'carol'], isLocked: true }));
    await assertFails(db('bob').doc('rooms/r1').update({ participantIds: ['alice'] }));
    await assertSucceeds(db('bob').doc('rooms/r1').update({ participantIds: ['alice', 'carol'] }));
  });
});

describe('participants', () => {
  const participant = (userId, overrides = {}) =>
    ({ userId, userName: userId, roomId: 'r1', isAdmin: false, isActive: true, ...overrides });

  beforeEach(async () => { await seed('rooms/r1', room()); });

  test('a user can write their own participant entry', async () => {
    await assertSucceeds(db('bob').doc('rooms/r1/participants/bob').set(participant('bob')));
    await assertSucceeds(db('bob').doc('rooms/r1/participants/bob').delete());
  });

  test('the creator can remove someone (kick); others can\'t touch another entry', async () => {
    await seed('rooms/r1/participants/bob', participant('bob'));
    await assertFails(db('carol').doc('rooms/r1/participants/bob').delete());
    await assertFails(db('carol').doc('rooms/r1/participants/bob').update({ isAdmin: true }));
    await assertSucceeds(db('alice').doc('rooms/r1/participants/bob').delete());
  });

  test('anyone signed in can list a room\'s participants', async () => {
    await seed('rooms/r1/participants/alice', participant('alice', { isAdmin: true }));
    await assertSucceeds(db('bob').collection('rooms/r1/participants').get());
    await assertFails(db(null).collection('rooms/r1/participants').get());
  });
});
