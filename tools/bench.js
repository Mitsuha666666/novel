const http = require('http');
const { URL } = require('url');

const target = process.argv[2];
const duration = parseInt(process.argv[3] || '10', 10);
const concurrency = parseInt(process.argv[4] || '20', 10);
const token = process.argv[5] || '';

const url = new URL(target);
const lat = [];
let errors = 0;
const end = Date.now() + duration * 1000;

function request() {
  if (Date.now() >= end) return;
  const start = process.hrtime.bigint();
  const options = {
    hostname: url.hostname,
    port: url.port,
    path: url.pathname + url.search,
    headers: token ? { Authorization: token } : {}
  };
  const req = http.get(options, (res) => {
    res.resume();
    res.on('end', () => {
      lat.push(Number(process.hrtime.bigint() - start) / 1e6);
      request();
    });
  });
  req.on('error', () => {
    errors += 1;
    request();
  });
}

for (let i = 0; i < concurrency; i += 1) request();

setTimeout(() => {
  lat.sort((a, b) => a - b);
  const q = (p) => lat[Math.floor(lat.length * p)] || 0;
  console.log(JSON.stringify({
    url: target,
    concurrency,
    duration,
    total: lat.length,
    errors,
    qps: Number((lat.length / duration).toFixed(1)),
    p50: Number(q(0.5).toFixed(2)),
    p95: Number(q(0.95).toFixed(2)),
    p99: Number(q(0.99).toFixed(2))
  }));
  process.exit(0);
}, duration * 1000 + 200);
