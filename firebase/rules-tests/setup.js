// Shared set-up for the rules tests. Each test file gets a test environment that loads the rule
// files from the folder above, so a test always checks the rules that `firebase deploy` would publish.
// The emulators' hosts and ports come from firebase.json (`npm test` starts them with
// `firebase emulators:exec`, which also tells this library where they are).
import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { initializeTestEnvironment } from '@firebase/rules-unit-testing';

const rulesFile = (name) => readFileSync(fileURLToPath(new URL(`../${name}`, import.meta.url)), 'utf8');

// A "demo-" project id needs no real Firebase project or credentials: the emulators only.
export const PROJECT_ID = 'demo-guri-canvas';

export function createTestEnv() {
  return initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: { rules: rulesFile('firestore.rules') },
    database: { rules: rulesFile('database.rules.json') },
    storage: { rules: rulesFile('storage.rules') },
  });
}
