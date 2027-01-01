import { request } from 'node:https'
import { readFileSync } from 'node:fs'
import assert from 'node:assert/strict'

const ca = readFileSync('.env.placeflow/tls/localhost.crt')
const password = readFileSync('.env.placeflow/settings', 'utf8').match(/^DEMO_PASSWORD=(.+)$/m)?.[1]
if (!password) throw Error('Missing demo password')

function check(path, expected, token, body) {
  return new Promise((resolve, reject) => {
    const req = request({
      hostname: 'localhost', family: 4, port: 8443, ca, path,
      method: body ? 'POST' : 'GET',
      headers: {
        Origin: 'https://localhost:8443',
        ...(token && { Authorization: 'Bearer ' + token }),
        ...(body && { 'Content-Type': 'application/json' }),
      },
    }, res => {
      let data = ''
      res.setEncoding('utf8')
      res.on('data', chunk => { data += chunk })
      res.on('end', () => {
        if (res.statusCode !== expected) return reject(Error(path + ' returned ' + res.statusCode))
        if (!res.headers['content-security-policy']) return reject(Error('Missing CSP'))
        resolve(data)
      })
      res.on('error', reject)
    })
    req.on('error', reject)
    req.setTimeout(15000, () => req.destroy(Error('Timeout on ' + path)))
    req.end(body && JSON.stringify(body))
  })
}

const index = await check('/', 200)
assert.ok(index.includes('PlaceFlow') && index === await check('/student/drives', 200))
const asset = index.match(/src="(\/assets\/[^"]+\.js)"/)?.[1]
assert.ok(asset && (await check(asset, 200)).length > 100)
for (const path of ['/actuator/health','/swagger-ui/index.html','/v3/api-docs']) await check(path, 404)
await check('/api/v1/users/me', 401)
for (const [name, portal, role] of [
  ['admin','admin','TPO_ADMIN'], ['student9','student','STUDENT'], ['recruiter1','recruiter','COMPANY_RECRUITER'],
]) {
  const login = await check('/api/v1/auth/login', 200, null, { email: name + '@example.invalid', password })
  const token = JSON.parse(login).accessToken
  assert.ok(token)
  assert.equal(JSON.parse(await check('/api/v1/users/me', 200, token)).role, role)
  JSON.parse(await check('/api/v1/dashboard/' + portal, 200, token))
  if (portal !== 'admin') await check('/api/v1/audit-logs', 403, token)
  console.log(portal + ' login, role and dashboard OK')
  if (portal === 'admin') {
    const start = performance.now()
    for (let batch = 0; batch < 5; batch++) {
      await Promise.all(Array.from({ length: 5 }, () => check('/api/v1/students?size=10', 200, token)))
    }
    console.log('25 roster reads, concurrency 5, elapsed ms', Math.round(performance.now() - start))
  }
}
console.log('Local TLS, SPA, assets, access controls and API checks passed')
