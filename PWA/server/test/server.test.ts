import assert from 'node:assert/strict'
import { spawn, type ChildProcess } from 'node:child_process'
import { existsSync, mkdtempSync, rmSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { after, before, test } from 'node:test'
import { blank, BLUE, date, pack, RED, sentence, shown, unpack, type Row, type State } from '../../shared/notes.ts'

const PORT = 18099
const base = `http://127.0.0.1:${PORT}`
const work = mkdtempSync(join(tmpdir(), 'dnote-'))
let server: ChildProcess

async function start() {
  server = spawn(process.execPath, ['--disable-warning=ExperimentalWarning', 'src/main.ts'],
    { env: { ...process.env, DATA_DIR: work, PORT: String(PORT), INVITE_CODE: 'prova' }, stdio: ['ignore', 'ignore', 'inherit'] })
  for (let i = 0; i < 100; i++) {
    if (await fetch(`${base}/api/session`).then((r) => r.ok, () => false)) return
    await new Promise((r) => setTimeout(r, 100))
  }
  throw new Error('Il server non parte')
}
const stop = () => new Promise<void>((resolve) => { server.once('exit', () => resolve()); server.kill() })
before(start)
after(async () => { await stop(); rmSync(work, { recursive: true, force: true }) })

const post = async (cookie: string, path: string, body: unknown) => {
  const r = await fetch(base + path, { method: 'POST', headers: { cookie }, body: JSON.stringify(body) })
  return { status: r.status, body: await r.json() as { error?: string }, cookie: r.headers.get('set-cookie')?.split(';')[0] ?? '' }
}
const register = async (username: string) => {
  const r = await post('', '/api/register', { username, password: 'segreta', invite: 'prova' })
  assert.equal(r.status, 200)
  return r.cookie
}
const state = async (cookie: string, since = '') => await (await fetch(`${base}/api/state?since=${since}`, { headers: { cookie } })).json() as State
const note = (id: string, body: string, sheets = ''): Row => ({ id, body, modified: 1, sheets })
const base64 = (bytes: Uint8Array) => Buffer.from(bytes).toString('base64')

test('frasi, date, note vuote, colori', () => {
  assert.equal(sentence('  ricordati   il pane  '), 'Ricordati il pane.')
  assert.equal(sentence('è domani?'), 'È domani?')
  assert.equal(sentence('  '), '')
  assert.equal(date(new Date(2026, 11, 23, 9, 5).getTime()), 'Mer 23 dic  ·  09:05')
  assert.ok(blank({ text: '  ', sheets: [] }))
  assert.ok(blank({ text: '', sheets: [[]] }))
  assert.ok(!blank({ text: '', sheets: [[{ color: 1, points: [0.5, 0.5] }]] }))
  assert.equal(shown(BLUE), '#ffd84d')
  assert.equal(shown(-145678), '#fdc6f2')
})

test('fogli: gli stessi byte dell’app Android', () => {
  const points = [0, 0.3, 0.6, 1]
  const bytes = pack([[], [{ color: RED, points }]])
  // DataOutputStream: 2 fogli, 0 tratti, 1 tratto, colore, 4 numeri, 4 short.
  assert.equal(Buffer.from(bytes).toString('hex'), '00000002' + '00000000' + '00000001' + 'ffaa4234' + '00000004' + '0000' + '4ccd' + '9999' + 'ffff')
  const back = unpack(bytes)
  assert.equal(back.length, 2)
  assert.equal(back[1][0].color, RED)
  back[1][0].points.forEach((p, i) => assert.ok(Math.abs(p - points[i]) < 0.00002))
  assert.deepEqual(pack(back), bytes)
  assert.throws(() => unpack(bytes.slice(0, -1)))
  assert.throws(() => unpack(new Uint8Array([...bytes, 0])))
  assert.throws(() => unpack(new Uint8Array([127, 255, 255, 255])))
})

test('account: codice di invito, nomi, accesso obbligatorio, password', async () => {
  assert.equal((await fetch(`${base}/api/state`)).status, 401)
  assert.equal((await post('', '/api/notes', note('a', 'x'))).status, 401)
  assert.equal((await post('', '/api/register', { username: 'mario', password: 'segreta', invite: 'no' })).status, 400)
  assert.equal((await post('', '/api/register', { username: '../x', password: 'segreta', invite: 'prova' })).status, 400)
  const mario = await register('mario')
  assert.equal((await post('', '/api/register', { username: 'MARIO', password: 'segreta', invite: 'prova' })).status, 400)
  assert.equal((await post('', '/api/login', { username: 'mario', password: 'sbagliata' })).status, 401)
  assert.equal((await post(mario, '/api/account/password', { current: 'no', password: 'nuova1' })).status, 400)
  const phone = (await post('', '/api/login', { username: 'mario', password: 'segreta' })).cookie
  assert.equal((await post(mario, '/api/account/password', { current: 'segreta', password: 'nuova1' })).status, 200)
  assert.equal((await fetch(`${base}/api/state`, { headers: { cookie: mario } })).status, 200)
  assert.equal((await fetch(`${base}/api/state`, { headers: { cookie: phone } })).status, 401)
  assert.equal((await post('', '/api/login', { username: 'Mario', password: 'nuova1' })).status, 200)
})

test('note: separate per account, solo i cambiamenti, eliminazione, validazione', async () => {
  const anna = await register('anna')
  const luca = await register('luca')
  const sheets = base64(pack([[{ color: BLUE, points: [0, 0, 1, 1] }]]))
  assert.equal((await post(anna, '/api/notes', note('n1', 'Pane.'))).status, 200)
  assert.equal((await post(anna, '/api/notes', note('n2', '', sheets))).status, 200)
  const first = await state(anna)
  assert.ok(first.reset)
  assert.deepEqual(first.notes, [note('n1', 'Pane.'), note('n2', '', sheets)])
  assert.deepEqual((await state(luca)).notes, [])

  assert.deepEqual((await state(anna, first.revision)), { revision: first.revision, reset: false, notes: [] })
  await post(anna, '/api/notes', note('n1', 'Pane e latte.'))
  await post(anna, '/api/notes', note('n2', '', base64(pack([[]]))))
  const changes = await state(anna, first.revision)
  assert.equal(changes.reset, false)
  assert.deepEqual(changes.notes, [note('n1', 'Pane e latte.'), note('n2', '')]) // n2 vuota: eliminata
  assert.deepEqual((await state(anna)).notes, [note('n1', 'Pane e latte.')])
  assert.ok((await state(luca, first.revision)).reset) // la revisione di un altro database non vale

  for (const bad of [null, {}, note('../x', 'x'), { ...note('n3', 'x'), modified: 'ieri' }, note('n3', '', 'AAAA'), { ...note('n3', 'x'), sheets: 3 }]) {
    assert.equal((await post(anna, '/api/notes', bad)).status, 400)
  }
  assert.deepEqual((await state(anna)).notes, [note('n1', 'Pane e latte.')])
})

test('le note restano dopo un riavvio, l’account eliminato no', async () => {
  const eva = await register('eva')
  await post(eva, '/api/notes', note('n1', 'Resta.'))
  const { revision } = await state(eva)
  await stop()
  await start()
  assert.deepEqual(await state(eva, revision), { revision, reset: false, notes: [] })
  assert.deepEqual((await state(eva)).notes, [note('n1', 'Resta.')])
  const dirs = () => ['1', '2', '3', '4'].filter((id) => existsSync(join(work, 'users', id))).length
  const before = dirs()
  assert.equal((await post(eva, '/api/account/delete', { password: 'no' })).status, 400)
  assert.equal((await post(eva, '/api/account/delete', { password: 'segreta' })).status, 200)
  assert.equal((await fetch(`${base}/api/state`, { headers: { cookie: eva } })).status, 401)
  assert.equal(dirs(), before - 1)
})

test('file statici: niente pagina al posto di un file mancante', async () => {
  assert.equal((await fetch(`${base}/model/manca.tar.gz`)).status, 404)
  assert.equal((await fetch(`${base}/assets/vecchio.js`)).status, 404)
})
