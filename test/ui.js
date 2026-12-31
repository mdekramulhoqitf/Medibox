// Android emulator e asol app chalay: shob feature er UI, ar asol alarm. CI theke chole; dekho .github/workflows/build.yml
const assert = require('assert'), fs = require('fs'), { execFileSync } = require('child_process');
const JPG = 'data:image/jpeg;base64,' + fs.readFileSync(__dirname + '/photo.jpg').toString('base64');
const wait = ms => new Promise(r => setTimeout(r, ms));

/** Khali app diye shuru. Chrome preview tei-o ek-i flow chole. */
async function flow(p, shot) {
  const load = () => p.evaluate(() => JSON.parse(App.load())), text = s => p.locator(s).innerText();
  const tab = n => p.click(`nav button:nth-child(${n})`), step = s => console.log('ok  ' + s);
  const fits = async () => assert.ok(await p.evaluate(() => document.documentElement.scrollWidth <= innerWidth && [...document.querySelectorAll('.sheet:not([hidden])')].every(e => e.scrollWidth <= e.clientWidth)), 'pashe berye geche');

  assert.match(await text('#hero'), /আজ আর কিছু নেই/); await fits();
  await p.click('.add'); await p.click('#save');
  assert.match(await text('#err'), /ওষুধের নাম/); step('khali form save hoy na');

  await p.evaluate(() => gotVoice('নাপা <b>')); assert.equal(await p.inputValue('#title'), 'নাপা <b>'); step('6 voice theke nam');
  await p.click('#slots button:nth-child(1)'); await p.click('#form .link >> nth=0'); await p.fill('#extra input', '23:59');
  await p.click('#more summary'); await p.click('#course button:nth-child(3)'); // 7 din
  await p.click('#info summary'); await p.click('#food button:nth-child(3)');
  await p.evaluate(j => gotPhoto(j), JPG); assert.equal(await p.locator('#pic img').count(), 1);
  await p.fill('#stock', '4'); await p.fill('#dose', '0'); await p.click('#save'); assert.match(await text('#err'), /প্রতিবার/);
  await p.fill('#dose', '1.5'); await fits(); await shot('form'); await p.click('#save');
  let d = await load(), r = d.items[0];
  assert.equal(r.title, 'নাপা <b>'); assert.equal(r.food, 'after'); assert.equal(r.photo, JPG); assert.deepEqual(r.times, ['23:59']);
  assert.equal((Date.parse(r.until) - Date.parse(r.start)) / 864e5, 6); assert.match(await text('#all'), /শেষ .*\n?.*আছে ৪টা/); step('3 age/pore, 4 course, 5 chobi save');
  await shot('all');

  await tab(1); assert.match(await text('#warn'), /নাপা <b> আর ৪টা|নোটিফিকেশন|ভয়েস|অনুমতি/); assert.ok(r.low); assert.match(await text('#hero'), /খাওয়ার পর/);
  assert.equal(await p.locator('#hero .big').count(), 0); assert.equal(await p.locator('#today img').count(), 1); await shot('home');
  await p.click('#today .row'); d = await load(); assert.equal(d.items[0].stock, 2.5); assert.equal(d.hist.filter(h => h.d).length, 1);
  await p.click('#today .row'); d = await load(); assert.equal(d.items[0].stock, 4); assert.equal(d.hist.length, 0);
  await p.click('#today .row'); step('1 stock kome, undo korle ferot ashe');

  await tab(4); await fits(); await shot('health');
  await p.click('.grid button:nth-child(1)'); assert.ok(await p.locator('#report').isVisible()); assert.match(await text('#report'), /১০০%[^]*১\/১[^]*বাদ পড়েনি/); await fits(); await shot('report'); step('7 report');
  await p.evaluate(() => goBack());

  await p.click('.grid button:nth-child(2)');
  await p.fill('#va', '80'); await p.fill('#vb', '120'); await p.click('#vsave'); assert.match(await text('#verr'), /ঠিক মনে/); // ulta
  await p.fill('#va', '130'); await p.fill('#vb', '85'); await p.click('#vsave'); assert.match(await text('#vlist'), /১৩০\/৮৫/); await fits(); await shot('vitals');
  await p.click('#vkind button:nth-child(2)'); await p.click('#vfood button:nth-child(2)'); await p.fill('#va', '7.8'); await p.click('#vsave'); assert.match(await text('#vlist'), /৭.৮ mmol\/L \(খাওয়ার ২/);
  await p.click('#vkind button:nth-child(3)'); await p.fill('#va', '62'); await p.click('#vsave'); assert.equal((await load()).vitals.length, 3);
  await p.click('#vlist button'); await p.click('#vlist button'); assert.equal((await load()).vitals.length, 2); step('8 pressure, sugar, ojon');
  await p.evaluate(() => goBack());

  assert.ok(await p.locator('#sos').isHidden());
  await p.click('.grid button:nth-child(3)'); await p.click('#blood button:nth-child(3)');
  await p.fill('#c_ill', 'ডায়াবেটিস'); await p.fill('#c_who', 'মিতা'); await p.fill('#c_phone', '01700000000'); await fits(); await shot('card');
  await p.evaluate(() => goBack()); assert.match(await text('#sos'), /মিতা/); step('9 joruri card');

  const rep = await p.evaluate(() => report());
  for (const w of ['B+', 'ডায়াবেটিস', 'নাপা <b>', '১৩০/৮৫', '৭.৮', '১০০%']) assert.ok(rep.includes(w), w + ' nei:\n' + rep);
  step('10 daktarer report');

  await p.click('nav button:nth-child(5)'); await p.fill('#name', 'মিতা'); await p.click('#again'); assert.equal((await load()).again, false);
  await p.click('#again'); assert.equal((await load()).again, true); await fits(); await shot('settings'); step('2 abar bolar switch');
  await p.evaluate(() => goBack());

  await tab(2); await p.click('#all .row'); assert.equal(await p.inputValue('#stock'), '2.5'); await p.click('#del'); await p.click('#del');
  assert.equal((await load()).items.length, 0); await tab(1); step('delete');
}

async function android() {
  const { _android } = require('playwright'), PKG = 'bd.monekoro';
  const sh = c => execFileSync('adb', ['shell', c], { encoding: 'utf8' });
  const clock = async t => { sh(`date ${t}`); await wait(12000); }; // MMDDhhmmYYYY.ss
  const notes = () => sh('dumpsys notification --noredact').split(/NotificationRecord\(/).filter(x => { const l = x.split('\n')[0]; return l.includes(`pkg=${PKG}`) && l.includes('channel=reminders'); });
  const top = () => sh('dumpsys activity activities | grep -m1 -E "topResumedActivity|mResumedActivity"');
  fs.mkdirSync('shots', { recursive: true });
  sh('settings put global hide_error_dialogs 1'); sh('settings put global auto_time 0'); sh('settings put system time_12_24 12'); sh('date 011009002027.00');
  sh(`pm grant ${PKG} android.permission.POST_NOTIFICATIONS`); sh(`dumpsys deviceidle whitelist +${PKG}`);
  sh(`am start -W -n ${PKG}/.MainActivity`);
  const [dev] = await _android.devices(); assert.ok(dev, 'device nei'); console.log('device', dev.model(), dev.webViews().map(w => w.pkg()));
  console.log(sh('cat /proc/net/unix | grep -a devtools || true'));
  const p = await (await dev.webView({ pkg: PKG }, { timeout: 60000 })).page(), errs = [];
  p.setDefaultTimeout(15000); p.on('pageerror', e => errs.push(e.message));
  const snap = n => { fs.writeFileSync(`shots/${n}.png`, execFileSync('adb', ['exec-out', 'screencap', '-p'], { maxBuffer: 5e7 })); };
  console.log('WebView', await p.evaluate(() => navigator.userAgent));
  console.log(await p.evaluate(() => [location.href, document.readyState, document.body.innerText.slice(0, 80)]));
  await flow(p, async n => { await wait(2500); snap(n); });

  // Voice: volume kom hole janay, chap dile asolei kono shobdo chole kina
  const vol = n => sh(`cmd media_session volume --stream 4 --set ${n}`), L = () => p.evaluate(() => JSON.parse(App.load()));
  vol(1); await p.evaluate(() => { show('today'); }); assert.match(await p.locator('#warn').innerText(), /ভলিউম/); await wait(1500); snap('volume');
  await p.click('#warn button'); await wait(1500); let l = await L(); assert.ok(l.vol >= .7, 'volume bareni ' + l.vol);
  console.log('ok  volume', l.vol, '| voice namano:', l.voice);
  await p.click('nav button:nth-child(5)'); await p.click('#hear'); const seen = new Set(); let playing = false;
  for (let i = 0; i < 25 && !playing; i++) { await wait(1000); seen.add(await p.locator('#said').innerText()); playing = sh('dumpsys audio').split('\n').some(x => /state:started/.test(x) && /USAGE_ALARM/.test(x)); }
  snap('hear'); console.log('ok  porikkha:', [...seen]); assert.ok(playing, 'kono shobdo cholche na'); await p.evaluate(() => goBack());

  // Internet bondho, voice namano nei, nam notun (age theke cache kora nei): tobuo chup thaka jabe na
  const said = () => execFileSync('adb', ['logcat', '-d', '-s', 'monekoro:I'], { encoding: 'utf8' }).split('\n').filter(x => / I monekoro/.test(x)).map(x => x.slice(6, 14) + x.split('monekoro')[1]);
  console.log('ok  internet soho:', said()); assert.ok(said().some(x => /beep true/.test(x)), 'beep nei');
  sh(`am stopservice ${PKG}/.SpeakService || true`); sh('cmd connectivity airplane-mode enable'); await wait(3000); sh('logcat -c');
  await p.evaluate(() => App.setName('রহিমা ' + Date.now() % 9973)); await p.click('nav button:nth-child(5)'); await p.click('#hear'); let sound = 0;
  for (let i = 0; i < 40; i++) { await wait(500); if (sh('dumpsys audio').split('\n').some(x => /state:started/.test(x) && /USAGE_ALARM/.test(x))) sound++; }
  snap('offline'); console.log('ok  internet chara:', await p.locator('#said').innerText(), said(), 'shobdo dekha geche', sound, 'bar');
  assert.ok(said().some(x => /alarm|shobdo=true/.test(x)), 'internet chara chup'); assert.ok(sound > 3, 'player chole ni');
  sh(`am stopservice ${PKG}/.SpeakService || true`); sh('cmd connectivity airplane-mode disable'); await p.evaluate(() => { App.setName('মিতা'); goBack(); });

  // Asol alarm: 9:30 er oshudh, app background e
  await p.evaluate(j => App.save(JSON.stringify({ id: 'z', title: 'লোসারটান', med: true, repeat: 'daily', days: [], every: 2, start: '2027-01-10', before: false, times: ['09:30'], until: '', food: 'before', photo: j, stock: 3, dose: 1 })), JPG);
  sh('input keyevent 3');
  await clock('011009292027.55'); let n = notes();
  assert.equal(n.length, 1, 'alarm er notification ' + n.length + ' ta:\n' + n.map(x => x.slice(0, 300)).join('\n')); assert.match(n[0], /লোসারটান, খাওয়ার আগে/); assert.match(n[0], /আর ৩টা আছে/); console.log('ok  asol alarm + stock warning');
  for (const [i, hm] of ['0940', '0951', '1002'].entries()) {
    await clock(`0110${hm}2027.30`); n = notes(); assert.match(n[0], /আবার মনে করিয়ে দিচ্ছি/, 'abar bole ni ' + hm);
    const s = sh(`run-as ${PKG} cat shared_prefs/data.xml`), t = /name="tries">([^<]*)</.exec(s)[1].replace(/&quot;/g, '"');
    console.log(`ok  abar bola ${i + 1}`, t); assert.equal(Object.values(JSON.parse(t))[0], i < 2 ? i + 2 : undefined);
  }
  sh('cmd statusbar expand-notifications'); await wait(2500); snap('notification');
  let ui = '';
  for (let i = 0; i < 3 && !/খেয়েছি/.test(ui); i++) { sh('uiautomator dump /sdcard/u.xml'); ui = sh('cat /sdcard/u.xml'); if (!/খেয়েছি/.test(ui)) { const e = /content-desc="Expand"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"/.exec(ui); if (e) sh(`input tap ${(+e[1] + +e[3]) / 2} ${(+e[2] + +e[4]) / 2}`); await wait(1500); } }
  const b = /text="খেয়েছি"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"/.exec(ui); assert.ok(b, 'খেয়েছি botam nei');
  sh(`input tap ${(+b[1] + +b[3]) / 2} ${(+b[2] + +b[4]) / 2}`); await wait(2500);
  assert.equal(notes().length, 0); sh('cmd statusbar collapse'); sh(`am start -W -n ${PKG}/.MainActivity`); await wait(1500);
  const d = await p.evaluate(() => JSON.parse(App.load()));
  assert.equal(d.items[0].stock, 2); assert.equal(d.today[0].done, true); await p.evaluate(() => show('today')); snap('done'); console.log('ok  notification er খেয়েছি botam');

  const shutter = async () => { // asol camera diye chobi tule form e ashe kina
    for (let i = 0; i < 8 && !await p.evaluate(() => !!cur.photo); i++) {
      sh('uiautomator dump /sdcard/u.xml'); const u = sh('cat /sdcard/u.xml');
      const b = /(?:content-desc|text)="(?:Done|OK|NEXT|Next|While using the app|Shutter|Take photo)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"/.exec(u);
      if (b) sh(`input tap ${(+b[1] + +b[3]) / 2} ${(+b[2] + +b[4]) / 2}`); await wait(2500);
    }
    const ph = await p.evaluate(() => cur.photo); snap('camera-photo');
    assert.match(ph, /^data:image\/jpeg;base64,/, 'camera theke chobi ashe ni'); console.log('ok  asol camera theke chobi', ph.length);
  };
  for (const [name, call, want] of [['call', () => App.dial('01700000000'), /dialer|contacts/i], ['share', () => App.share(report()), /chooser|resolver|intentresolver/i], ['camera', () => { openForm(); App.photo(); }, /camera/i]]) {
    await p.evaluate(call); await wait(5000); const t = top(); snap(name); assert.match(t, want); console.log('ok  ' + name, t.trim());
    if (name === 'camera') await shutter();
    sh(`am start -W -n ${PKG}/.MainActivity`); await wait(2000); // singleTask: uporer ta bondho kore app samne ane
  }
  await p.evaluate(() => App.voice()); await wait(3000); snap('voice'); console.log('..  voice:', top().trim());
  assert.deepEqual(errs, []);
  assert.ok(!/FATAL EXCEPTION/.test(execFileSync('adb', ['logcat', '-d', '-s', 'AndroidRuntime:E'], { encoding: 'utf8' })), 'app crash');
  console.log('SOB THIK'); await dev.close();
}
module.exports = { flow, JPG };
if (require.main === module) {
  process.exitCode = 1; // majhpothe chupchap theme gele jeno pass na dekhay
  const limit = new Promise((_, no) => setTimeout(() => no(Error('8 minute eo shesh hoyni')), 480000));
  Promise.race([android(), limit]).then(() => process.exit(0), e => { console.error(e); try { fs.writeFileSync('shots/fail.png', execFileSync('adb', ['exec-out', 'screencap', '-p'], { maxBuffer: 5e7 })); } catch { } process.exit(1); });
}
