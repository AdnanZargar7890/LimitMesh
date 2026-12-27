import { build } from 'esbuild';
import { copyFile, mkdir, readFile } from 'node:fs/promises';
import { resolve } from 'node:path';
import assert from 'node:assert/strict';

const { dependencies } = JSON.parse(await readFile('package.json', 'utf8'));
const version = dependencies['swagger-ui'];
const config = await readFile('../../src/main/resources/application.properties', 'utf8');
assert.ok(config.split(/\r?\n/).includes('springdoc.swagger-ui.version=' + version),
  'Springdoc and the Swagger UI package versions must match');
const output = resolve('../../target/classes/META-INF/resources/webjars/swagger-ui', version);
await mkdir(output, { recursive: true });

// The distribution bundles embed a private copy of DOMPurify. Only the modular
// entry imports it from the audited, locked npm dependency tree.
const result = await build({
  stdin: {
    contents: 'import SwaggerUI from "swagger-ui"; window.SwaggerUIBundle = SwaggerUI;',
    resolveDir: process.cwd()
  },
  outfile: resolve(output, 'swagger-ui-bundle.js'),
  bundle: true,
  platform: 'browser',
  minify: true,
  metafile: true,
  legalComments: 'eof',
  define: { 'process.env.NODE_ENV': '"production"' },
});
const sanitizers = Object.keys(result.metafile.inputs).filter(path => path.includes('/dompurify/'));
assert.equal(sanitizers.length, 1, 'Expected one DOMPurify implementation');
const bundle = await readFile(resolve(output, 'swagger-ui-bundle.js'), 'utf8');
assert.ok(bundle.includes(dependencies.dompurify) && !bundle.includes('3.4.17'),
  'Unexpected DOMPurify version in Swagger UI bundle');

for (const file of ['swagger-ui.css', 'swagger-ui-standalone-preset.js', 'oauth2-redirect.html', 'oauth2-redirect.js']) {
  await copyFile('node_modules/swagger-ui/dist/' + file, resolve(output, file));
}
for (const file of ['LICENSE', 'NOTICE']) {
  await copyFile('node_modules/swagger-ui/' + file, resolve(output, file));
}
for (const file of ['index.html', 'swagger-initializer.js']) {
  await copyFile(file, resolve(output, file));
}
