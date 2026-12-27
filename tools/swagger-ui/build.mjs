import { copyFile, mkdir, readFile, rm } from 'node:fs/promises';
import { resolve } from 'node:path';
import assert from 'node:assert/strict';

const scalar = 'node_modules/@scalar/api-reference';
// npm overrides affect the install tree, not the vendor's standalone bundle.
// Verify both independently before packaging the browser assets.
const blocked = /(?:^|\/)node_modules\/(?:unplugin|picomatch)\//;
const lock = JSON.parse(await readFile('package-lock.json', 'utf8'));
const { sources } = JSON.parse(await readFile(scalar + '/dist/browser/standalone.js.map', 'utf8'));
assert.ok(sources.length > 0, 'Expected the Scalar browser source list');
for (const path of [...Object.keys(lock.packages), ...sources]) {
  assert.ok(!blocked.test(path + '/'), 'Unexpected unplugin or picomatch dependency: ' + path);
}
const { version } = JSON.parse(await readFile(scalar + '/package.json', 'utf8'));
const config = await readFile('../../src/main/resources/application.properties', 'utf8');
assert.ok(config.split(/\r?\n/).includes('springdoc.swagger-ui.version=' + version),
  'Springdoc asset path must match the installed Scalar version');

// Do not ship stale bundles after incremental Maven builds.
const root = resolve('../../target/classes/META-INF/resources/webjars/swagger-ui');
await rm(root, { recursive: true, force: true });
const output = resolve(root, version);
await mkdir(output, { recursive: true });
await copyFile(scalar + '/dist/browser/standalone.js', resolve(output, 'scalar.js'));
for (const file of ['LICENSE', 'THIRD_PARTY_NOTICES']) {
  await copyFile(scalar + '/' + file, resolve(output, file));
}
for (const file of ['index.html', 'swagger-initializer.js']) {
  await copyFile(file, resolve(output, file));
}
