import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const mobileDir = path.resolve(__dirname, '..');
const webSrcDir = path.resolve(mobileDir, '..', 'web');
const wwwDir = path.resolve(mobileDir, 'www');

if (!fs.existsSync(webSrcDir)) {
  console.error(`Source web directory not found: ${webSrcDir}`);
  process.exit(1);
}

fs.rmSync(wwwDir, { recursive: true, force: true });
fs.mkdirSync(wwwDir, { recursive: true });
fs.cpSync(webSrcDir, wwwDir, { recursive: true });

let apiOrigin = (process.env.NEXORA_API_URL || '').trim();
const localCfgPath = path.resolve(mobileDir, 'mobile.config.json');
if (!apiOrigin && fs.existsSync(localCfgPath)) {
  try {
    const cfg = JSON.parse(fs.readFileSync(localCfgPath, 'utf8'));
    if (cfg && typeof cfg.apiOrigin === 'string') {
      apiOrigin = cfg.apiOrigin.trim();
    }
  } catch (err) {
    console.warn(`Ignoring invalid ${localCfgPath}:`, err.message);
  }
}

if (apiOrigin) {
  const normalized = apiOrigin.replace(/\/+$/, '').replace(/\/api$/, '');
  const out = `window.NEXORA_MOBILE_ORIGIN = ${JSON.stringify(normalized)};\n`;
  fs.writeFileSync(path.join(wwwDir, 'mobile-config.js'), out, 'utf8');
  console.log(`Synced web -> www (NEXORA_MOBILE_ORIGIN=${normalized})`);
} else {
  console.log('Synced web -> www (server URL can be entered in-app or via NEXORA_API_URL)');
}
