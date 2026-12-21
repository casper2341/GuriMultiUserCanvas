// Storage rules (../storage.rules): saved canvas images under canvas/{roomId}/
// (CanvasNetworkServiceImpl.saveCanvasImage).
import { after, before, beforeEach, describe, test } from 'node:test';
import { assertFails, assertSucceeds } from '@firebase/rules-unit-testing';
import { createTestEnv } from './setup.js';

let env;
before(async () => { env = await createTestEnv(); });
after(async () => { await env.cleanup(); });
beforeEach(async () => { await env.clearStorage(); });

const storage = (uid) => (uid ? env.authenticatedContext(uid) : env.unauthenticatedContext()).storage();
const png = new Uint8Array([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]);

describe('saved canvas images', () => {
  test('a signed-in user can save an image and read it back', async () => {
    const ref = storage('alice').ref('canvas/r1/image.png');
    await assertSucceeds(ref.put(png, { contentType: 'image/png' }));
    await assertSucceeds(ref.getDownloadURL());
  });

  test('nobody signed out can save or read images', async () => {
    await env.withSecurityRulesDisabled((ctx) => ctx.storage().ref('canvas/r1/image.png').put(png));
    await assertFails(storage(null).ref('canvas/r1/image.png').put(png));
    await assertFails(storage(null).ref('canvas/r1/image.png').getDownloadURL());
  });

  test('nothing can be stored outside canvas/', async () => {
    await assertFails(storage('alice').ref('other/file.png').put(png));
    await assertFails(storage('alice').ref('image.png').put(png));
  });
});
