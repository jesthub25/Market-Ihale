// Gercek sunucuyu acar, botlarla /sat, /fiyat, /market ve /ihale akislarini dener.
// Kullanim: node e2e.js <surum> <java> <sunucu klasoru>
const { spawn } = require('child_process')
const fs = require('fs')
const path = require('path')
const mineflayer = require('mineflayer')

const [version, java, dir] = process.argv.slice(2)
const PLUGIN = path.join(dir, 'plugins', 'MarketIhale')
const sleep = ms => new Promise(resolve => setTimeout(resolve, ms))
let log = ''
let server
let failed = 0

function check (name, ok, extra = '') {
  if (!ok) failed++
  console.log(`${ok ? 'OK  ' : 'FAIL'} ${name} ${extra}`)
}

async function until (fn, what, ms = 15000) {
  const end = Date.now() + ms
  while (Date.now() < end) {
    const v = fn()
    if (v) return v
    await sleep(50)
  }
  throw new Error('Zaman asimi: ' + what)
}

async function start () {
  const from = log.length
  server = spawn(java, ['-Xmx1500M', '-Dcom.mojang.eula.agree=true', '-jar', 'server.jar', 'nogui'], { cwd: dir })
  server.stdout.on('data', d => { log += d })
  server.stderr.on('data', d => { log += d })
  await until(() => log.slice(from).includes('Done ('), 'sunucu acilisi', 300000)
  await sleep(2000)
}

async function stop () {
  const done = new Promise(resolve => server.once('exit', resolve))
  server.stdin.write('stop\n')
  await done
}

async function cmd (line, wait = 400) {
  const from = log.length
  server.stdin.write(line + '\n')
  await sleep(wait)
  return log.slice(from)
}

async function join (username) {
  const bot = mineflayer.createBot({ host: '127.0.0.1', port: 25565, username, version, auth: 'offline' })
  bot.chatLog = []
  bot.on('message', m => bot.chatLog.push(m.toString()))
  bot.on('error', e => console.log(username, 'hata', e.message))
  bot.on('kicked', r => console.log(username, 'atildi', JSON.stringify(r)))
  await new Promise((resolve, reject) => {
    bot.once('spawn', resolve)
    setTimeout(() => reject(new Error(username + ' giremedi')), 30000)
  })
  await sleep(1500)
  return bot
}

async function leave (bot) {
  const end = new Promise(resolve => bot.once('end', resolve))
  bot.quit()
  await end
  await sleep(1000)
}

const count = (bot, name) => bot.inventory.items().filter(i => i.name === name).reduce((n, i) => n + i.count, 0)

async function balance (name) {
  const out = await cmd('balance ' + name, 600)
  const m = out.match(/\$([\d,.]+)/)
  if (!m) throw new Error('bakiye okunamadi: ' + out)
  return Number(m[1].replace(/,/g, ''))
}

// Botun ekrani degil, sunucudaki gercek envanter (/clear ... 0 silmeden sayar)
async function real (name, item) {
  const out = await cmd(`minecraft:clear ${name} ${item} 0`)
  const m = out.match(/Found (\d+) matching/)
  return m ? Number(m[1]) : 0
}

async function openWith (bot, line) {
  const w = new Promise((resolve, reject) => {
    bot.once('windowOpen', resolve)
    setTimeout(() => reject(new Error(line + ' menu acmadi; sohbet: ' + bot.chatLog.slice(-3).join(' | '))), 5000)
  })
  bot.chat(line)
  const win = await w
  await sleep(300)
  return win
}

const top = win => win.slots.slice(0, win.inventoryStart).filter(Boolean)
const slotOf = (win, name) => win.slots.findIndex((it, i) => it && i >= win.inventoryStart && it.name === name)

async function shift (bot, win, name) {
  const slot = slotOf(win, name)
  if (slot < 0) throw new Error(name + ' envanterde yok')
  await bot.clickWindow(slot, 0, 1).catch(() => {})
  await sleep(300)
}

async function close (bot, win) {
  bot.closeWindow(win)
  await sleep(700)
}

async function hold (bot, name) {
  await bot.equip(bot.inventory.items().find(i => i.name === name), 'hand')
  await sleep(300)
}

async function said (bot, text) {
  await until(() => bot.chatLog.some(m => m.includes(text)), 'mesaj: ' + text, 5000).catch(() => {})
  const ok = bot.chatLog.some(m => m.includes(text))
  bot.chatLog.length = 0
  return ok
}

// Isimli elmas: esya bilesenleri 1.20.5'te degisti
const minor = version.split('.').map(Number)
const components = minor[1] > 20 || (minor[1] === 20 && minor[2] >= 5)
const named = components
  ? (minor[1] === 21 && minor[2] >= 5 ? 'diamond[custom_name={text:"Level2"}]' : "diamond[custom_name='{\"text\":\"Level2\"}']")
  : 'diamond{display:{Name:\'{"text":"Level2"}\'}}'

async function main () {
  await start()
  let admin = await join('Yetkili')
  let ali = await join('Ali')
  for (const c of ['op Yetkili', 'gamemode survival Yetkili', 'gamemode survival Ali', 'difficulty peaceful',
    'eco set Ali 0', 'eco set Yetkili 0']) await cmd(c)

  // --- fiyat ---
  await cmd('minecraft:give Yetkili diamond 7')
  await hold(admin, 'diamond')
  admin.chat('/fiyat ekle 10')
  check('/fiyat ekle', await said(admin, 'adet fiyatı'))
  const file = fs.readFileSync(path.join(PLUGIN, 'fiyatlar.yml'), 'utf8')
  check('fiyatlar.yml', /DIAMOND: 10\.0/.test(file))
  ali.chat('/fiyat ekle 999')
  await sleep(500)
  check('yetkisiz /fiyat calismaz', /DIAMOND: 10\.0/.test(fs.readFileSync(path.join(PLUGIN, 'fiyatlar.yml'), 'utf8')))
  ali.chatLog.length = 0

  // --- satis, fiyatsiz esya ---
  await cmd('minecraft:give Ali diamond 30')
  await cmd('minecraft:give Ali dirt 5')
  await cmd('minecraft:give Ali ' + named + ' 3')
  let win = await openWith(ali, '/sat')
  check('/sat 54 slot', win.inventoryStart === 54, String(win.inventoryStart))
  await shift(ali, win, 'diamond')
  await shift(ali, win, 'dirt')
  check('fiyatsiz esya menuye girmez', await said(ali, 'satış fiyatı yok') && !top(win).some(i => i.name === 'dirt'))
  check('kapanmadan para yatmaz', await balance('Ali') === 0)
  await close(ali, win)
  check('kapaninca 30x10 yatar', await balance('Ali') === 300, String(await balance('Ali')))
  check('satilan gider, fiyatsiz kalir', count(ali, 'dirt') === 5 && count(ali, 'diamond') === 3)
  await until(() => log.includes('Ali /sat: 30 adet'), 'satis logu')

  // --- isimli elmas normal elmas fiyatina satilmaz ---
  win = await openWith(ali, '/sell')
  check('/sell bizim menu (Essentials varken)', win.inventoryStart === 54)
  await shift(ali, win, 'diamond')
  check('isimli elmas reddedilir', top(win).length === 0)
  // sayi tusu ile (hotbar) sokma denemesi
  for (let b = 0; b < 9; b++) await ali.clickWindow(b, b, 2).catch(() => {})
  await sleep(300)
  await close(ali, win)
  {
    const state = [await balance('Ali'), await real('Ali', 'diamond'), await real('Ali', 'dirt')]
    check('sayi tusu ile de satilmaz', String(state) === '300,3,5', `${state} (bot ekrani: ${count(ali, 'diamond')}, ${count(ali, 'dirt')})`)
  }

  // --- cift kapatma / ust uste acma ile cift odeme yok ---
  await cmd('minecraft:clear Ali')
  await cmd('minecraft:give Ali diamond 5')
  await sleep(1000)
  win = await openWith(ali, '/sat')
  await shift(ali, win, 'diamond')
  const id = win.id
  for (let i = 0; i < 5; i++) ali._client.write('close_window', { windowId: id })
  ali.closeWindow(win)
  await sleep(800)
  check('cift kapatma tek odeme', await balance('Ali') === 350 && count(ali, 'diamond') === 0)

  await cmd('minecraft:give Ali diamond 4')
  await sleep(1000)
  win = await openWith(ali, '/sat')
  await shift(ali, win, 'diamond')
  const win2 = await openWith(ali, '/market')
  check('baska menu acilinca satilir', await balance('Ali') === 390)
  await close(ali, win2)

  // --- menu acikken cikis ---
  await cmd('minecraft:give Ali diamond 6')
  await sleep(1000)
  win = await openWith(ali, '/sat')
  await shift(ali, win, 'diamond')
  await leave(ali)
  check('cikinca satilir', await balance('Ali') === 450, String(await balance('Ali')))
  ali = await join('Ali')
  check('cikis kopyalama yok', count(ali, 'diamond') === 0)

  // --- menu acikken fiyat silinir + oyuncu olur: esya kaybolmaz ---
  const ymlPath = path.join(PLUGIN, 'fiyatlar.yml')
  const yml = fs.readFileSync(ymlPath, 'utf8')
  await cmd('minecraft:gamerule doImmediateRespawn true')
  await cmd('minecraft:clear Yetkili')
  const deaths = []
  let picked = 0
  for (let i = 0; i < 10; i++) {
    fs.writeFileSync(ymlPath, yml)
    await cmd('market reload')
    // Son turda diger oyuncu tam yaninda durur ve yere dusenleri toplar; digerlerinde uzaktadir
    await cmd('minecraft:execute at Ali run tp Yetkili ' + (i === 9 ? '~ ~ ~' : '~30 ~ ~30'))
    await cmd('minecraft:give Ali diamond 8')
    win = await openWith(ali, '/sat')
    await shift(ali, win, 'diamond')
    const inMenu = top(win).reduce((n, it) => n + it.count, 0)
    fs.writeFileSync(ymlPath, yml.replace('  DIAMOND: 10.0', '  EMERALD: 5'))
    await cmd('market reload')
    await cmd('minecraft:kill Ali', 1500)
    const drops = await cmd('minecraft:execute as @e[type=item] run data get entity @s Item', 600)
    const ground = [...drops.matchAll(/\{[^{}]*minecraft:diamond"[^{}]*\}/g)].reduce((n, m) => n + Number(m[0].match(/[Cc]ount: (\d+)/)[1]), 0)
    const own = await real('Ali', 'diamond')
    const other = await real('Yetkili', 'diamond')
    if (i === 9) picked = other
    deaths.push(`${inMenu}>${ground}+${own}+${other}`)
    if (inMenu !== 8 || ground + own + other !== 8) console.log(drops)
    await cmd('minecraft:kill @e[type=item]')
    await cmd('minecraft:clear Ali')
    await cmd('minecraft:clear Yetkili')
  }
  // menude > yerde + kendi envanteri + yandaki oyuncu
  check('10 olumde esya kaybolmaz/kopyalanmaz', deaths.every(d => {
    const [m, rest] = d.split('>')
    return m === '8' && rest.split('+').reduce((n, x) => n + Number(x), 0) === 8
  }), deaths.join(' '))
  check('yandaki oyuncu yerden toplayabilir', picked > 0, String(picked))
  check('olumde para yatmaz', await balance('Ali') === 450)
  await cmd('minecraft:kill @e[type=item]')
  await cmd('minecraft:clear Ali')

  // --- elle yazilan fiyat ---
  await cmd('minecraft:give Ali emerald 10')
  await sleep(500)
  win = await openWith(ali, '/sat')
  await shift(ali, win, 'emerald')
  await close(ali, win)
  check('elle yazilan fiyat', await balance('Ali') === 500)

  // --- isimli elmasa ozel fiyat ---
  await cmd('minecraft:clear Yetkili')
  await cmd('minecraft:give Yetkili ' + named + ' 1')
  await sleep(500)
  await hold(admin, 'diamond')
  admin.chat('/fiyat ekle 50')
  check('isimli esyaya fiyat', await said(admin, 'adet fiyatı'))

  // --- market ---
  await cmd('minecraft:clear Yetkili')
  await cmd('minecraft:give Yetkili emerald 1')
  await sleep(500)
  await hold(admin, 'emerald')
  admin.chat('/market urunsatis 4 10')
  check('ucuz market urunu uyarisi', await said(admin, 'sınırsız para'))
  win = await openWith(ali, '/market')
  let next = new Promise(resolve => ali.once('windowOpen', resolve))
  await ali.clickWindow(11, 0, 0).catch(() => {})
  await next; await sleep(400)
  next = new Promise(resolve => ali.once('windowOpen', resolve))
  await ali.clickWindow(0, 0, 0).catch(() => {})
  win = await next; await sleep(400)
  await ali.clickWindow(22, 0, 0).catch(() => {})
  await sleep(600)
  await close(ali, win)
  check('marketten 5 adet alim', await balance('Ali') === 480 && count(ali, 'emerald') === 5, `${await balance('Ali')} ${count(ali, 'emerald')}`)

  // --- ihale ---
  await hold(ali, 'emerald')
  ali.chat('/ihale ekle 100 4')
  check('/ihale ekle', await said(ali, 'ihaleye eklendi') && count(ali, 'emerald') === 1)
  await cmd('eco set Yetkili 1000')
  await cmd('minecraft:clear Yetkili')
  await openWith(admin, '/ihale')
  await admin.clickWindow(0, 0, 0).catch(() => {})
  check('ihale adet sorar', await said(admin, 'Kaç adet'))
  admin.chat('3')
  await sleep(1000)
  check('ihaleden 3 adet alim', await balance('Yetkili') === 700 && await balance('Ali') === 780 && count(admin, 'emerald') === 3)

  // --- menu acikken sunucu kapanir ---
  await cmd('minecraft:clear Ali')
  await cmd('minecraft:give Ali emerald 9')
  await cmd('minecraft:give Yetkili ' + named + ' 2')
  await sleep(500)
  win = await openWith(ali, '/sat')
  await shift(ali, win, 'emerald')
  check('menuye kondu', top(win).length === 1)
  await stop()
  // Eski surumden gecis: config.yml'de /sat bolumu yoksa eklenir, diger ayarlar kalir
  const cfgPath = path.join(PLUGIN, 'config.yml')
  const cfg = fs.readFileSync(cfgPath, 'utf8')
  fs.writeFileSync(cfgPath, cfg.slice(0, cfg.indexOf('# ==== /sat')).replace('maks-ihale: 10', 'maks-ihale: 7'))
  await start()
  const upgraded = fs.readFileSync(cfgPath, 'utf8')
  check('eski config.yml guncellenir', upgraded.includes('Kapatınca satılır') && upgraded.includes('maks-ihale: 7') && upgraded.split('\nsat:').length === 2)
  ali = await join('Ali')
  admin = await join('Yetkili')
  check('kapanista esya geri verilir', count(ali, 'emerald') === 9 && await balance('Ali') === 780, `${count(ali, 'emerald')} ${await balance('Ali')}`)
  win = await openWith(admin, '/sat')
  await shift(admin, win, 'diamond')
  await close(admin, win)
  check('isimli fiyat yeniden baslatmadan sonra da gecerli', await balance('Yetkili') === 800, String(await balance('Yetkili')))
  await stop()

  const bad = log.split('\n').filter(l => /marketihale/i.test(l) && /(ERROR|SEVERE|Exception|Could not|NoSuch|WARN)/.test(l))
  check('konsolda eklenti hatasi yok', bad.length === 0, bad.slice(0, 10).join('\n'))
}

main().catch(e => { failed++; console.log('FAIL', e.stack) }).finally(() => {
  if (server.exitCode === null) server.kill('SIGKILL')
  fs.writeFileSync(path.join(dir, 'test.log'), log)
  if (failed) console.log(log.slice(-6000))
  process.exit(failed ? 1 : 0)
})
