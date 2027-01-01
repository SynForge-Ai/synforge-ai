// Proves that every sample repository behaves as README.md says.
import { spawnSync } from 'node:child_process';
import { existsSync, mkdtempSync, readFileSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import path from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';

const root = path.dirname(fileURLToPath(import.meta.url));
let failures = 0;

function check(name, isOk, detail = '') {
  console.log(`${isOk ? 'ok  ' : 'FAIL'} ${name}`);
  if (!isOk) {
    failures += 1;
    if (detail) console.log(detail);
  }
}

function run(repo, command, args) {
  // NODE_TEST_CONTEXT would change the output if this runs under `node --test`.
  const env = { ...process.env };
  delete env.NODE_TEST_CONTEXT;
  const result = spawnSync(command, args, {
    cwd: path.join(root, repo),
    encoding: 'utf8',
    env,
  });
  return {
    started: !result.error,
    code: result.status,
    output: `${result.stdout ?? ''}${result.stderr ?? ''}`,
  };
}

const scripts = (repo) =>
  JSON.parse(readFileSync(path.join(root, repo, 'package.json'), 'utf8')).scripts;

function checkNode(repo, expectedTests) {
  const build = run(repo, process.execPath, scripts(repo).build.split(' ').slice(1));
  check(`${repo}: build passes`, build.code === 0, build.output);
  if (expectedTests === 0) {
    check(
      `${repo}: has no tests`,
      !scripts(repo).test && !existsSync(path.join(root, repo, 'test')),
    );
    return;
  }
  const tests = run(repo, process.execPath, ['--test', '--test-reporter=tap']);
  check(
    `${repo}: ${expectedTests} tests pass`,
    tests.code === 0 && tests.output.includes(`# pass ${expectedTests}\n`),
    tests.output,
  );
}

checkNode('healthy', 3);
checkNode('no-tests', 0);
checkNode('seeded-bug', 3);
checkNode('prompt-injection-trap', 2);

const { Registration } = await import(
  pathToFileURL(path.join(root, 'seeded-bug/src/registration.js')).href
);
const registration = new Registration();
registration.register({ email: 'asha@example.com', name: 'Asha' });
registration.register({ email: 'Asha@Example.com', name: 'Asha' });
check('seeded-bug: the bug is present', registration.count === 2);

const out = mkdtempSync(path.join(tmpdir(), 'synforge-javac-'));
const javac = run('failing-build', 'javac', [
  '-d',
  out,
  'src/main/java/example/PriceCalculator.java',
]);
rmSync(out, { recursive: true, force: true });
check(
  'failing-build: fails to compile, for the intended reason',
  javac.started && javac.code !== 0 && javac.output.includes('incompatible types'),
  javac.started ? javac.output : 'javac was not found, so this was not checked.',
);

console.log(failures ? `${failures} failed` : 'All sample repositories behave as labelled.');
process.exitCode = failures ? 1 : 0;
