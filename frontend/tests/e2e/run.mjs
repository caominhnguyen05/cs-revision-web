// npm run test:e2e: prepares the test database and the API, then runs
// Playwright, which starts and stops the servers. Arguments go to Playwright.
import { spawnSync } from "node:child_process";
import { rmSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { jdbc } from "./environment.mjs";

const frontend = fileURLToPath(new URL("../..", import.meta.url));
const backend = fileURLToPath(new URL("../../../backend", import.meta.url));

const run = (command, args, options) => {
  const { status, error } = spawnSync(command, args, {
    stdio: "inherit",
    ...options,
  });
  if (error) throw error;
  if (status !== 0) process.exit(status ?? 1);
};

const windows = process.platform === "win32";
run(
  windows ? ".\\mvnw.cmd" : "./mvnw",
  ["-B", "-q", "-DskipTests", "package", "flyway:migrate"],
  {
    cwd: backend,
    shell: windows, // Node only starts .cmd files through a shell
    env: {
      ...process.env,
      FLYWAY_URL: jdbc.url,
      FLYWAY_USER: jdbc.username,
      FLYWAY_PASSWORD: jdbc.password,
    },
  }
);

// Papers cached by an earlier run would hide a change or an outage of the API.
rmSync(`${frontend}/.next/cache/fetch-cache`, { recursive: true, force: true });

run(
  process.execPath,
  ["node_modules/@playwright/test/cli.js", "test", ...process.argv.slice(2)],
  { cwd: frontend }
);
